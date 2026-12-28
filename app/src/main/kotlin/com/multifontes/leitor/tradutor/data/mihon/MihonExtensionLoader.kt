// Descoberta e carregamento de extensões Mihon/Komikku INSTALADAS.
//
// Segue o ExtensionLoader do Mihon (Apache 2.0), simplificado para
// este app: só extensões partilhadas (APKs instaladas no sistema),
// sem extensões privadas (.ext) e sem verificação de loja
// (signing key do repo). A confiança é a do usuário: só carrega
// pacotes que ele ATIVOU na tela de Extensões (com o diálogo de
// confiança), e só APKs assinadas.
//
// Descoberta: getInstalledPackages com GET_CONFIGURATIONS (para o
// reqFeatures "tachiyomi.extension") + GET_META_DATA +
// GET_SIGNING_CERTIFICATES. No Android 11+ isto só devolve os
// pacotes visíveis — por isso o manifest pede QUERY_ALL_PACKAGES
// (ver o comentário lá): sem ela, extensões instaladas podem não
// aparecer. O prefixo de pacote (eu.kanade.tachiyomi.extension.*)
// é só fallback quando o reqFeatures não está declarado.
//
// Carregamento por pacote (um falhar nunca quebra os outros):
// meta-data tachiyomi.extension.class (classes separadas por ";",
// "." inicial = pacote) ou tachiyomi.extension.factory,
// instanciação por DexClassLoader child-first (ver
// ChildFirstClassLoader), Source ou SourceFactory.
//
// Só lib 1.6 (tachiyomix.extensionLib) — igual ao Mihon atual.
// Extensões adultas (nsfw=1 ou contentWarning=2) não carregam.
// Extensões com contentWarning=1 (MIXED, ex.: o próprio MangaDex)
// carregam, e as obras adultas são filtradas por obra no adaptador.
package com.multifontes.leitor.tradutor.data.mihon

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.pm.PackageInfoCompat
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.SourceFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest

/** Uma extensão Mihon/Komikku instalada (só descoberta, sem carregar). */
data class MihonPackageInfo(
    val packageName: String,
    val name: String,
    val versionName: String,
    val versionCode: Long,
    /** Idioma da extensão ("all" quando tem vários). */
    val lang: String,
    /** 0 = safe, 1 = mixed, 2 = nsfw (tachiyomix.contentWarning). */
    val contentWarning: Int,
    /** Meta-data tachiyomi.extension.nsfw (1 = só adulta). */
    val nsfw: Int,
)

/** Resultado do carregamento de um pacote (fontes ou motivo). */
data class MihonLoadResult(
    val packageName: String,
    val name: String,
    val versionName: String,
    val versionCode: Long,
    val lang: String,
    val sources: List<Source>,
    /** null quando carregou; motivo curto quando não carregou. */
    val error: String?,
    val contentWarning: Int,
)

object MihonExtensionLoader {

    private const val TAG = "MihonLoader"

    private const val EXTENSION_FEATURE = "tachiyomi.extension"
    private const val EXTENSION_PACKAGE_PREFIX = "eu.kanade.tachiyomi.extension."
    private const val METADATA_SOURCE_CLASS = "tachiyomi.extension.class"
    private const val METADATA_SOURCE_FACTORY = "tachiyomi.extension.factory"
    private const val METADATA_NAME = "tachiyomix.name"
    private const val METADATA_EXTENSION_LIB = "tachiyomix.extensionLib"
    private const val METADATA_CONTENT_WARNING = "tachiyomix.contentWarning"
    private const val METADATA_NSFW = "tachiyomi.extension.nsfw"

    /** Única versão da lib suportada — igual ao Mihon atual. */
    const val SUPPORTED_LIB_VERSION = 1.6f

    @Suppress("DEPRECATION")
    private fun packageFlags(): Int {
        var flags = PackageManager.GET_CONFIGURATIONS or
            PackageManager.GET_META_DATA
        flags = flags or if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        return flags
    }

    /**
     * Pacotes de extensão instalados (descoberta barata, sem
     * carregar código). Nunca lança: sem extensões visíveis, lista
     * vazia.
     */
    fun discoverInstalled(context: Context): List<MihonPackageInfo> {
        val packages = runCatching {
            context.packageManager.getInstalledPackages(packageFlags())
        }.getOrDefault(emptyList())
        return packages.mapNotNull { pkg ->
            runCatching { toPackageInfo(pkg) }.getOrNull()
        }.sortedBy { it.name.lowercase() }
    }

    /** true quando o pacote parece uma extensão Mihon/Komikku. */
    private fun isExtensionPackage(pkg: PackageInfo): Boolean {
        val byFeature = pkg.reqFeatures.orEmpty().any { it.name == EXTENSION_FEATURE }
        if (byFeature) return true
        // Fallback: prefixo de pacote + meta-data da fonte.
        val packageName = pkg.packageName ?: return false
        if (!packageName.startsWith(EXTENSION_PACKAGE_PREFIX)) return false
        val meta = pkg.applicationInfo?.metaData ?: return false
        return meta.containsKey(METADATA_SOURCE_CLASS) ||
            meta.containsKey(METADATA_SOURCE_FACTORY)
    }

    private fun toPackageInfo(pkg: PackageInfo): MihonPackageInfo? {
        if (!isExtensionPackage(pkg)) return null
        val packageName = pkg.packageName ?: return null
        val meta = pkg.applicationInfo?.metaData
        val name = meta?.getString(METADATA_NAME)?.takeIf { it.isNotBlank() }
            ?: packageName
        return MihonPackageInfo(
            packageName = packageName,
            name = name,
            versionName = pkg.versionName.orEmpty(),
            versionCode = PackageInfoCompat.getLongVersionCode(pkg),
            lang = "",
            contentWarning = meta?.getInt(METADATA_CONTENT_WARNING, 0) ?: 0,
            nsfw = meta?.getInt(METADATA_NSFW, 0) ?: 0,
        )
    }

    /**
     * Carrega as fontes dos pacotes ativados. Cada pacote é isolado
     * num try/catch próprio: um pacote mau devolve error e os outros
     * carregam na mesma. Corre em Dispatchers.IO (ler o dex é I/O).
     */
    suspend fun loadEnabled(
        context: Context,
        enabledPackages: Set<String>,
    ): List<MihonLoadResult> = withContext(Dispatchers.IO) {
        MihonRuntime.ensureInit(context)
        val discovered = discoverInstalled(context)
        discovered.filter { it.packageName in enabledPackages }
            .map { info -> loadOne(context, info) }
    }

    private fun loadOne(context: Context, info: MihonPackageInfo): MihonLoadResult {
        val base = MihonLoadResult(
            packageName = info.packageName,
            name = info.name,
            versionName = info.versionName,
            versionCode = info.versionCode,
            lang = info.lang,
            sources = emptyList(),
            error = null,
            contentWarning = info.contentWarning,
        )
        try {
            if (info.nsfw == 1 || info.contentWarning == 2) {
                return base.copy(error = "Extensão adulta — bloqueada")
            }
            val pkgInfo = runCatching {
                context.packageManager.getPackageInfo(info.packageName, packageFlags())
            }.getOrNull()
                ?: return base.copy(error = "Pacote não encontrado")
            val appInfo = pkgInfo.applicationInfo
                ?: return base.copy(error = "Sem application info")
            val meta = appInfo.metaData
                ?: return base.copy(error = "Sem meta-data da extensão")
            // 1.0.4: a lib vem como float32 no meta-data. 1.6f convertido
            // a Double é 1.600000023841858, e a comparação exata com 1.6
            // (Double) falhava para TODAS as extensões instaladas.
            // Compara como Float, com tolerância — aceita 1.6.x e
            // recusa 1.5/1.7. O erro mostra "1.6", não o artefacto.
            val libVersion = meta.getFloat(METADATA_EXTENSION_LIB, 0f)
                .takeUnless { it == 0f }
            if (libVersion == null ||
                kotlin.math.abs(libVersion - SUPPORTED_LIB_VERSION) >= 0.01f
            ) {
                return base.copy(
                    error = "Lib ${libVersion ?: "?"} não suportada (só 1.6)",
                )
            }
            val signatures = signaturesOf(pkgInfo)
            if (signatures.isEmpty()) {
                return base.copy(error = "APK sem assinatura")
            }
            val sourceDir = appInfo.sourceDir
                ?: return base.copy(error = "Sem sourceDir do APK")
            val classLoader = ChildFirstClassLoader(sourceDir, context.classLoader)
            val sources = instantiateSources(pkgInfo.packageName, meta, classLoader)
            if (sources.isEmpty()) {
                return base.copy(error = "Nenhuma fonte na extensão")
            }
            val langs = sources.mapNotNull {
                (it as? eu.kanade.tachiyomi.source.CatalogueSource)?.lang
            }.toSet()
            val lang = when (langs.size) {
                0 -> ""
                1 -> langs.first()
                else -> "all"
            }
            return base.copy(sources = sources, lang = lang)
        } catch (e: Throwable) {
            Log.e(TAG, "Falha ao carregar ${info.packageName}", e)
            return base.copy(error = shortError(e))
        }
    }

    private fun instantiateSources(
        pkgName: String,
        meta: android.os.Bundle,
        classLoader: ClassLoader,
    ): List<Source> {
        val classNames = meta.getString(METADATA_SOURCE_CLASS)
            ?.split(";")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.map { if (it.startsWith(".")) pkgName + it else it }
            .orEmpty()
        if (classNames.isNotEmpty()) {
            return classNames.flatMap { fqcn ->
                instantiateOne(fqcn, classLoader)
            }
        }
        val factoryName = meta.getString(METADATA_SOURCE_FACTORY)
            ?.trim()?.takeIf { it.isNotEmpty() }
            ?: throw IllegalStateException("Sem tachiyomi.extension.class")
        val fqcn = if (factoryName.startsWith(".")) pkgName + factoryName else factoryName
        return instantiateOne(fqcn, classLoader)
    }

    private fun instantiateOne(fqcn: String, classLoader: ClassLoader): List<Source> {
        val obj = Class.forName(fqcn, false, classLoader)
            .getDeclaredConstructor().newInstance()
        return when (obj) {
            is Source -> listOf(obj)
            is SourceFactory -> obj.createSources()
            else -> throw IllegalStateException("Classe desconhecida: $fqcn")
        }
    }

    /** SHA-256 dos certificados (como o Mihon); vazio sem assinatura. */
    private fun signaturesOf(pkg: PackageInfo): List<String> {
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = pkg.signingInfo ?: return emptyList()
            if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
        } else {
            @Suppress("DEPRECATION")
            pkg.signatures
        } ?: return emptyList()
        val digest = MessageDigest.getInstance("SHA-256")
        return signatures.map { signature ->
            digest.digest(signature.toByteArray())
                .joinToString("") { byte -> "%02x".format(byte) }
        }
    }

    /** Mensagem curta da causa raiz, para mostrar na tela. */
    private fun shortError(e: Throwable): String {
        var root = e
        while (root.cause != null && root.cause !== root) root = root.cause!!
        val name = root::class.simpleName.orEmpty()
        val message = root.message.orEmpty()
        return listOf(name, message).filter { it.isNotBlank() }.joinToString(": ")
            .ifBlank { "Falha ao carregar" }.take(160)
    }
}

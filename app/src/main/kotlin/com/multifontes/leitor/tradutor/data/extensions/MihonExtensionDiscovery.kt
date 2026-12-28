// Descoberta de extensões Mihon/Komikku INSTALADAS no aparelho.
//
// As extensões Mihon/Komikku são APKs normais com package
// "eu.kanade.tachiyomi.extension.*" (o mesmo prefixo no Komikku,
// que é fork do Mihon). A descoberta aqui é só LISTAR o que está
// instalado: nome, pacote e versão — o CARREGAMENTO das fontes é
// do MihonExtensionLoader (1.0.2).
//
// O critério é o mesmo do Mihon: o reqFeatures
// "tachiyomi.extension" (GET_CONFIGURATIONS), com o prefixo de
// pacote + meta-data como fallback.
//
// LIMITAÇÃO HONESTA: no Android 11+, getInstalledPackages só
// devolve os pacotes visíveis para o app. Sem a permissão
// QUERY_ALL_PACKAGES (pedida na 1.0.2 — ver AndroidManifest.xml),
// a lista pode vir incompleta mesmo com extensões instaladas. Um
// pacote instalado através do app fica registado pelo pkg do índice
// e aparece aqui quando o sistema o torna visível.
package com.multifontes.leitor.tradutor.data.extensions

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** Uma extensão Mihon/Komikku instalada (só listada, não executada). */
data class MihonInstalledExtension(
    val packageName: String,
    val label: String,
    val versionName: String,
    val versionCode: Long,
)

object MihonExtensionDiscovery {

    /** Prefixo de pacote das extensões Mihon/Komikku. */
    const val EXTENSION_PACKAGE_PREFIX = "eu.kanade.tachiyomi.extension."

    /** Feature que as extensões declaram no manifest. */
    const val EXTENSION_FEATURE = "tachiyomi.extension"

    /**
     * Pacotes instalados com o prefixo de extensão Mihon/Komikku.
     * Lista vazia quando não há nenhuma visível — nunca lança.
     */
    fun discoverInstalled(context: Context): List<MihonInstalledExtension> {
        val packages = runCatching {
            @Suppress("DEPRECATION")
            context.packageManager.getInstalledPackages(
                PackageManager.GET_CONFIGURATIONS or PackageManager.GET_META_DATA,
            )
        }.getOrDefault(emptyList())
        val found = mutableListOf<MihonInstalledExtension>()
        for (pkg in packages) {
            val packageName = pkg.packageName ?: continue
            if (!isExtensionPackage(pkg)) continue
            val appInfo = pkg.applicationInfo ?: continue
            val label = runCatching {
                context.packageManager.getApplicationLabel(appInfo).toString()
            }.getOrDefault(packageName)
            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pkg.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pkg.versionCode.toLong()
            }
            found += MihonInstalledExtension(
                packageName = packageName,
                label = label,
                versionName = pkg.versionName.orEmpty(),
                versionCode = versionCode,
            )
        }
        return found.sortedBy { it.label.lowercase() }
    }

    /** true quando o pacote parece uma extensão Mihon/Komikku. */
    private fun isExtensionPackage(pkg: android.content.pm.PackageInfo): Boolean {
        if (pkg.reqFeatures.orEmpty().any { it.name == EXTENSION_FEATURE }) return true
        val packageName = pkg.packageName ?: return false
        if (!packageName.startsWith(EXTENSION_PACKAGE_PREFIX)) return false
        val meta = pkg.applicationInfo?.metaData ?: return false
        return meta.containsKey("tachiyomi.extension.class") ||
            meta.containsKey("tachiyomi.extension.factory")
    }
}

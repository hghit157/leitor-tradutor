// Instalar uma extensão Mihon/Komikku a partir do repositório:
//
// 1. Baixa o APK da URL resolvida do índice para o cache do app
//    (pasta "mihon-extensions").
// 2. Abre o instalador do sistema com um Uri content:// via
//    FileProvider — um Uri file:// não passa no instalador a
//    partir do Android 7. O FileProvider está declarado no
//    AndroidManifest (authorities "${applicationId}.fileprovider")
//    com res/xml/file_paths.xml (cache-path "mihon-extensions").
//
// O usuário confirma a instalação no sistema; o host nunca instala
// nada sozinho. O APK fica no cache para o caso de ser preciso
// tentar de novo — não é apagado automaticamente.
package com.multifontes.leitor.tradutor.data.extensions

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.multifontes.leitor.tradutor.data.api.ApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File

object MihonRepoInstaller {

    /** Pasta do cache onde ficam os APKs baixados do repositório. */
    fun downloadDir(context: Context): File =
        File(context.cacheDir, "mihon-extensions").apply { mkdirs() }

    /**
     * Baixa o APK para o cache e devolve o ficheiro. Lança Exception
     * em HTTP de erro ou falha de rede — a UI mostra o erro.
     */
    suspend fun downloadApk(context: Context, apkUrl: String, pkg: String): File =
        withContext(Dispatchers.IO) {
            val safeName = pkg.ifBlank { "extension" }
                .replace("[^A-Za-z0-9._-]".toRegex(), "_")
            val destFile = File(downloadDir(context), "$safeName.apk")
            val request = Request.Builder()
                .url(apkUrl)
                .header("User-Agent", ApiClient.USER_AGENT)
                .build()
            ApiClient.client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw Exception("HTTP ${response.code} em $apkUrl")
                }
                val body = response.body ?: throw Exception("Resposta vazia em $apkUrl")
                destFile.outputStream().use { out ->
                    body.byteStream().use { input -> input.copyTo(out) }
                }
            }
            destFile
        }

    /**
     * Intent do instalador do sistema para um APK já baixado para o
     * cache. O Uri é content:// via FileProvider (ver o topo).
     */
    fun installIntent(context: Context, apkFile: File): Intent {
        val authority = "${context.packageName}.fileprovider"
        val apkUri: Uri = FileProvider.getUriForFile(context, authority, apkFile)
        return ExtensionIntents.installApkIntent(apkUri)
    }
}

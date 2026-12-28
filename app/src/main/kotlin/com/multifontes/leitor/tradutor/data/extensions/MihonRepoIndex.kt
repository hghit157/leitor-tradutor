// Índice de repositório Mihon/Komikku (index.min.json) — ler e
// instalar extensões do repo, SEM executar o código delas.
//
// O usuário colou o repo do keiyoushi
// (https://github.com/keiyoushi/extensions/raw/repo/index.pb):
// a URL de exibição do GitHub não serve para buscar o ficheiro —
// o índice real é o index.min.json em
// raw.githubusercontent.com/keiyoushi/extensions/repo/index.min.json.
// A normalização (ver normalizeIndexUrls) converte github.com/.../raw
// e /blob para raw.githubusercontent.com e troca index.pb por
// index.min.json (o .pb é protobuf e não é lido nesta v1).
//
// Formato do index.min.json (repo Mihon — array JSON, um objeto por
// extensão): name, pkg (ex. "eu.kanade.tachiyomi.extension.en.mangadex"),
// apk (caminho relativo, ex. "apk/...apk"), lang, code (versionCode),
// version, nsfw (0/1), sources[] (id, name, lang, baseUrl).
// O apk resolve-se contra a pasta do índice (ver apkUrl).
//
// O QUE ISTO NÃO FAZ: executar extensões Mihon/Komikku. O formato
// Mihon mete o código da fonte dentro do APK (classe fonte carregada
// por DexClassLoader, API Tachiyomi/Mihon com OkHttp/RxJava/Jsoup) —
// carregar isso exigiria um runtime com a ABI do Tachiyomi
// (Source/HttpSource, RxJava, Jsoup) e executar código de terceiros
// sem sandbox, o que não existe neste app. Aqui só se LISTA o
// índice e se INSTALA o APK (o instalador do sistema confirma).
// As fontes Mihon instaladas aparecem na tela como "instalada,
// execução não suportada" — ver MihonExtensionDiscovery.
package com.multifontes.leitor.tradutor.data.extensions

import com.multifontes.leitor.tradutor.data.api.ApiClient
import kotlinx.serialization.Serializable

/** Uma extensão listada no index.min.json de um repo Mihon/Komikku. */
@Serializable
data class MihonRepoEntry(
    val name: String = "",
    val pkg: String = "",
    val apk: String = "",
    val lang: String = "",
    val code: Int = 0,
    val version: String = "",
    val nsfw: Int = 0,
    val sources: List<MihonRepoSource> = emptyList(),
    /**
     * URL completa do APK, resolvida pelo fetcher contra a pasta do
     * índice (não vem no JSON — default vazio quando não resolvida).
     */
    val apkUrl: String = "",
)

/** Uma fonte dentro de uma extensão do repo (só informativa nesta v1). */
@Serializable
data class MihonRepoSource(
    val id: Long = 0L,
    val name: String = "",
    val lang: String = "",
    val baseUrl: String = "",
)

object MihonRepoIndex {

    /**
     * URLs candidatas do índice para a URL colada pelo usuário, por
     * ordem de tentativa. Converte github.com/.../raw e /blob para
     * raw.githubusercontent.com e index.pb para index.min.json.
     */
    fun normalizeIndexUrls(rawUrl: String): List<String> {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) return emptyList()
        val normalized = normalizeGithubUrl(trimmed)
        val candidates = mutableListOf<String>()
        when {
            normalized.endsWith("index.min.json") -> {
                candidates += normalized
            }
            normalized.endsWith("index.pb") -> {
                candidates += normalized.substringBeforeLast('/') + "/index.min.json"
                candidates += normalized
            }
            normalized.endsWith(".json") -> {
                candidates += normalized
            }
            normalized.endsWith(".pb") -> {
                candidates += normalized.substringBeforeLast('/') + "/index.min.json"
                candidates += normalized
            }
            else -> {
                // URL de pasta ou raiz do repo: o índice vive na pasta.
                candidates += "$normalized/index.min.json"
                // Raiz do repo sem pasta: tenta a pasta "repo" (caso keiyoushi).
                if (!normalized.endsWith("/repo")) {
                    candidates += "$normalized/repo/index.min.json"
                }
            }
        }
        return candidates.distinct()
    }

    /**
     * github.com/{owner}/{repo}/raw/{branch}/{path} e
     * github.com/{owner}/{repo}/blob/{branch}/{path} ->
     * raw.githubusercontent.com/{owner}/{repo}/{branch}/{path}.
     * URLs raw.githubusercontent.com passam como estão.
     */
    fun normalizeGithubUrl(url: String): String {
        val withoutScheme = url.removePrefix("https://").removePrefix("http://")
        val parts = withoutScheme.split('/')
        if (parts.size >= 5 && parts[0] == "github.com" &&
            (parts[3] == "raw" || parts[3] == "blob")
        ) {
            val owner = parts[1]
            val repo = parts[2]
            val branch = parts[4]
            val path = parts.drop(5).joinToString("/")
            return "https://raw.githubusercontent.com/$owner/$repo/$branch/$path"
        }
        return url
    }

    /**
     * Busca o índice do repo e devolve as extensões (sem nsfw).
     * Tenta cada URL candidata por ordem; a primeira que devolver
     * JSON válido e não vazio ganha. Lança a última exceção quando
     * nenhuma funcionar — a UI mostra o erro sem quebrar a tela.
     */
    suspend fun fetchRepoIndex(repoUrl: String): List<MihonRepoEntry> {
        val candidates = normalizeIndexUrls(repoUrl)
        if (candidates.isEmpty()) throw IllegalArgumentException("URL de repositório vazia")
        var lastError: Exception? = null
        for (candidate in candidates) {
            try {
                val body = ApiClient.getJson(candidate)
                val entries = ApiClient.json
                    .decodeFromString<List<MihonRepoEntry>>(body)
                    .filter { it.nsfw != 1 && it.pkg.isNotBlank() && it.name.isNotBlank() }
                if (entries.isEmpty()) continue
                val base = candidate.substringBeforeLast('/')
                return entries.map { entry ->
                    entry.copy(apkUrl = resolveApkUrl(entry.apk, base))
                }
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("Índice do repositório vazio")
    }

    /**
     * URL do APK: absoluta quando já vem com http(s); senão resolve
     * contra a pasta do índice (o apk é relativo à raiz do repo).
     */
    fun resolveApkUrl(apk: String, indexDirUrl: String): String {
        val clean = apk.trim()
        if (clean.isEmpty()) return ""
        if (clean.startsWith("http://") || clean.startsWith("https://")) return clean
        return "${indexDirUrl.trimEnd('/')}/${clean.trimStart('/')}"
    }
}

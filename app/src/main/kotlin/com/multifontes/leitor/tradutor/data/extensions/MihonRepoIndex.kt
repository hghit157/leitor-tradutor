// Índice de repositório Mihon/Komikku (index.min.json / index.json) —
// ler e instalar extensões do repo. A EXECUÇÃO das fontes é do
// runtime Mihon (1.0.2, ver MihonExtensionLoader).
//
// O usuário colou o repo do keiyoushi
// (https://github.com/keiyoushi/extensions/raw/repo/index.pb):
// a URL de exibição do GitHub não serve para buscar o ficheiro —
// o índice real está em
// raw.githubusercontent.com/keiyoushi/extensions/repo/index.json
// (o index.min.json NÃO existe neste repo — a 1.0.1 só tentava
// esse e o repo vinha sempre vazio; a 1.0.2 tenta os dois).
//
// Formatos aceites:
// - index.min.json (repo Mihon antigo — array JSON, um objeto por
//   extensão): name, pkg, apk (caminho relativo), lang, code
//   (versionCode), version, nsfw (0/1), sources[] (id, name, lang,
//   baseUrl). O apk resolve-se contra a pasta do índice.
// - index.json (keiyoushi — objeto): { extensionList:
//   { extensions: [{ name, packageName, resources: { apkUrl },
//   extensionLib, versionCode (string), versionName,
//   contentWarning ("CONTENT_WARNING_SAFE|MIXED|NSFW"), sources:
//   [{ id (string), name, language, homeUrl }] }] } }. O apkUrl já
//   vem absoluto.
//
// O QUE ISTO NÃO FAZ: executar extensões Mihon/Komikku. Aqui só se
// LISTA o índice e se INSTALA o APK (o instalador do sistema
// confirma). As fontes Mihon instaladas são carregadas pelo
// runtime — ver MihonExtensionLoader.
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

/** Formato index.json do keiyoushi (ver o comentário no topo). */
@Serializable
private data class KeiyoushiIndex(
    val extensionList: KeiyoushiExtensionList? = null,
)

@Serializable
private data class KeiyoushiExtensionList(
    val extensions: List<KeiyoushiEntry> = emptyList(),
)

@Serializable
private data class KeiyoushiEntry(
    val name: String = "",
    val packageName: String = "",
    val resources: KeiyoushiResources? = null,
    val extensionLib: String = "",
    val versionCode: String = "",
    val versionName: String = "",
    val contentWarning: String = "",
    val sources: List<KeiyoushiSource> = emptyList(),
)

@Serializable
private data class KeiyoushiResources(
    val apkUrl: String = "",
)

@Serializable
private data class KeiyoushiSource(
    val id: String = "",
    val name: String = "",
    val language: String = "",
    val homeUrl: String = "",
)

object MihonRepoIndex {

    /**
     * URLs candidatas do índice para a URL colada pelo usuário, por
     * ordem de tentativa. Converte github.com/.../raw e /blob para
     * raw.githubusercontent.com e index.pb para index.min.json /
     * index.json. O .pb NUNCA é buscado: é protobuf binário, não
     * JSON — a 1.0.1 tentou lê-lo como JSON ("Expected start of the
     * array '[', but had '\"'...") e o repo vinha vazio. Se um repo
     * só tiver .pb, o índice não é suportado (a UI mostra o erro).
     */
    fun normalizeIndexUrls(rawUrl: String): List<String> {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) return emptyList()
        val normalized = normalizeGithubUrl(trimmed)
        val candidates = mutableListOf<String>()
        when {
            normalized.endsWith("index.min.json") -> {
                candidates += normalized
                candidates += normalized.replace("index.min.json", "index.json")
            }
            normalized.endsWith("index.json") -> {
                candidates += normalized
            }
            normalized.endsWith("index.pb") -> {
                val dir = normalized.substringBeforeLast('/')
                candidates += "$dir/index.min.json"
                candidates += "$dir/index.json"
            }
            normalized.endsWith(".json") -> {
                candidates += normalized
            }
            normalized.endsWith(".pb") -> {
                val dir = normalized.substringBeforeLast('/')
                candidates += "$dir/index.min.json"
                candidates += "$dir/index.json"
            }
            else -> {
                // URL de pasta ou raiz do repo: o índice vive na pasta.
                candidates += "$normalized/index.min.json"
                candidates += "$normalized/index.json"
                // Raiz do repo sem pasta: tenta a pasta "repo" (caso keiyoushi).
                if (!normalized.endsWith("/repo")) {
                    candidates += "$normalized/repo/index.min.json"
                    candidates += "$normalized/repo/index.json"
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
     * Busca o índice do repo e devolve as extensões (1.0.5: sem
     * filtro de nsfw, por decisão do usuário — 28/12/2026, 21:09).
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
                val entries = parseIndex(body)
                    .filter { it.pkg.isNotBlank() && it.name.isNotBlank() }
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
     * Parse do índice nos dois formatos: array simples (index.min.json
     * antigo) ou objeto keiyoushi (index.json). Lança quando nenhum
     * dos dois parsear.
     */
    fun parseIndex(body: String): List<MihonRepoEntry> {
        runCatching {
            return ApiClient.json.decodeFromString<List<MihonRepoEntry>>(body)
        }
        val keiyoushi = runCatching {
            ApiClient.json.decodeFromString<KeiyoushiIndex>(body)
        }.getOrNull()
        val extensions = keiyoushi?.extensionList?.extensions
        if (!extensions.isNullOrEmpty()) {
            return extensions.map { it.toEntry() }
        }
        throw IllegalStateException("Formato de índice desconhecido")
    }

    /** Entrada keiyoushi -> entrada do app (apkUrl já vem absoluto). */
    private fun KeiyoushiEntry.toEntry(): MihonRepoEntry {
        val sources = sources.map {
            MihonRepoSource(
                id = it.id.toLongOrNull() ?: 0L,
                name = it.name,
                lang = it.language,
                baseUrl = it.homeUrl,
            )
        }
        val lang = when (sources.size) {
            0 -> ""
            1 -> sources.first().lang
            else -> "all"
        }
        return MihonRepoEntry(
            name = name,
            pkg = packageName,
            apk = resources?.apkUrl.orEmpty(),
            lang = lang,
            code = versionCode.toIntOrNull() ?: 0,
            version = versionName,
            nsfw = if (contentWarning == "CONTENT_WARNING_NSFW") 1 else 0,
            sources = sources,
            apkUrl = resources?.apkUrl.orEmpty(),
        )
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

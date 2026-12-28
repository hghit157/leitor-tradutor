// MangaDex — https://api.mangadex.org
// Fonte embutida ÚNICA do Otaku Translate 1.0.0 (capítulos em inglês,
// mais à frente que as traduções PT-BR — é o que a tradução no aparelho
// vai traduzir). API pública, sem login, documentada em
// https://api.mangadex.org/docs/ (endpoints copiados da documentação
// pública; NÃO validados ao vivo a partir desta VM — o MangaDex devolve
// Cloudflare 403 para certos IPs, como as outras APIs; o código tem de
// funcionar no telemóvel do usuário, no IP dele).
//
//   Base: https://api.mangadex.org
//   Popular: GET /manga?limit=20&offset={page*20}&includes[]=cover_art
//            &contentRating[]=safe&contentRating[]=suggestive
//            &order[followedCount]=desc
//   Últimos: igual, com order[latestUploadedChapter]=desc
//   Busca:   igual ao popular, com &title={query}
//   Detalhe: GET /manga/{id}?includes[]=cover_art
//   Capítulos: GET /manga/{id}/feed?translatedLanguage[]=en
//            &order[chapter]=asc&limit=500&includes[]=scanlation_group
//   Páginas: GET /at-home/server/{chapterId} -> baseUrl + "/data/" +
//            hash + "/" + filename
//   Capa: https://uploads.mangadex.org/covers/{mangaId}/{fileName}
//
// Sem +18: a API já filtra (só safe/suggestive) e isAdult fica sempre
// false. Erro de HTTP nunca é engolido: o ApiClient lança Exception com
// o código e a URL, e a UI mostra "tentar de novo".
package com.multifontes.leitor.tradutor.data.api

import com.multifontes.leitor.tradutor.model.Chapter
import com.multifontes.leitor.tradutor.model.SourceId
import com.multifontes.leitor.tradutor.model.Work
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import java.net.URLEncoder

@Serializable
private data class MangaListResponse(
    // Lista de JsonElement (e NÃO List<MangaDto>): a API devolve
    // null em campos que o esquema marca como anuláveis
    // (ex.: attributes.status = null) e o kotlinx.serialization
    // falha o parse da LISTA TODA por causa de UM item mau —
    // foi o bug da busca/Populares vazios na 1.0.0. Cada item é
    // decodificado à parte (ver decodeMangaList) e os maus são
    // descartados em vez de matarem a lista.
    val data: List<JsonElement> = emptyList(),
)

@Serializable
private data class MangaDetailResponse(
    val data: MangaDto,
)

@Serializable
private data class MangaDto(
    val id: String,
    val attributes: MangaAttributes,
    val relationships: List<MangaRelationship> = emptyList(),
) {
    /** Nome do ficheiro da capa (relationship cover_art), ou null. */
    fun coverFileName(): String? =
        relationships.firstOrNull { it.type == "cover_art" }?.attributes?.fileName
}

@Serializable
private data class MangaAttributes(
    // Tudo anulável com default: a API devolve null em title,
    // description e status (o esquema marca-os como anuláveis) e
    // null explícito num campo não-anulável falha o parse todo.
    val title: Map<String, String>? = null,
    val description: Map<String, String>? = null,
    val tags: List<MangaTag> = emptyList(),
    val status: String? = null,
)

@Serializable
private data class MangaTag(
    val attributes: TagAttributes = TagAttributes(),
)

@Serializable
private data class TagAttributes(
    // O nome da tag também pode vir null na API.
    val name: Map<String, String>? = null,
)

@Serializable
private data class MangaRelationship(
    val type: String,
    val attributes: RelationshipAttributes? = null,
)

@Serializable
private data class RelationshipAttributes(
    val fileName: String? = null,
)

@Serializable
private data class ChapterFeedResponse(
    // JsonElement por item, pelo mesmo motivo do MangaListResponse:
    // um capítulo mau não pode matar o feed todo.
    val data: List<JsonElement> = emptyList(),
)

@Serializable
private data class FeedChapterDto(
    val id: String,
    val attributes: FeedChapterAttributes,
)

@Serializable
private data class FeedChapterAttributes(
    val chapter: String? = null,
    val title: String? = null,
    val publishAt: String? = null,
)

@Serializable
private data class AtHomeResponse(
    val baseUrl: String,
    val chapter: AtHomeChapter,
)

@Serializable
private data class AtHomeChapter(
    val hash: String,
    val data: List<String> = emptyList(),
)

class MangaDexApi : MangaSource {

    private val apiUrl = "https://api.mangadex.org"
    private val siteUrl = "https://mangadex.org"
    private val coverBaseUrl = "https://uploads.mangadex.org/covers"

    override suspend fun popular(page: Int): List<Work> {
        val body = ApiClient.getJson(listUrl(page, orderFollowedCount = true))
        return decodeMangaList(body).map { it.toWork() }
    }

    override suspend fun latest(page: Int): List<Work> {
        val body = ApiClient.getJson(listUrl(page, orderFollowedCount = false))
        return decodeMangaList(body).map { it.toWork() }
    }

    override suspend fun search(query: String, page: Int): List<Work> {
        if (query.isBlank()) return latest(page)
        val encoded = URLEncoder.encode(query, "UTF-8")
        val body = ApiClient.getJson(
            listUrl(page, orderFollowedCount = true) + "&title=$encoded",
        )
        return decodeMangaList(body).map { it.toWork() }
    }

    override suspend fun details(work: Work): Pair<Work, List<Chapter>> {
        val encodedId = URLEncoder.encode(work.id, "UTF-8")
        val mangaBody = ApiClient.getJson(
            "$apiUrl/manga/$encodedId?includes[]=cover_art",
        )
        val manga = ApiClient.json.decodeFromString<MangaDetailResponse>(mangaBody).data
        val feedBody = ApiClient.getJson(
            "$apiUrl/manga/$encodedId/feed?translatedLanguage[]=en" +
                "&order[chapter]=asc&limit=500&includes[]=scanlation_group",
        )
        val feed = decodeFeed(feedBody)
        // O feed devolve uma entrada por grupo de scanlation: o mesmo
        // número de capítulo pode aparecer várias vezes. Fica só a
        // primeira ocorrência de cada número (o grupo é irrelevante
        // para o leitor — o texto é o mesmo em inglês).
        val seenNumbers = HashSet<Float>()
        val chapters = feed.mapNotNull { dto ->
            val number = dto.attributes.chapter?.toFloatOrNull() ?: 0f
            if (!seenNumbers.add(number)) return@mapNotNull null
            Chapter(
                id = dto.id,
                workId = work.id,
                source = SourceId.MANGADEX,
                number = number,
                name = dto.attributes.title?.ifBlank { null }
                    ?: "Capítulo $number",
                dateMillis = ApiClient.parseIsoOffsetDateTime(dto.attributes.publishAt),
            )
        }.sortedBy { it.number }
        val fullWork = work.copy(
            title = manga.preferredTitle(),
            coverUrl = manga.coverFileName()?.let { fileName ->
                "$coverBaseUrl/${manga.id}/$fileName"
            } ?: work.coverUrl,
            description = manga.preferredDescription(),
            genres = manga.attributes.tags.mapNotNull { tag ->
                tag.attributes.name?.preferred()
            },
            status = manga.attributes.status.orEmpty(),
            totalChapters = chapters.size,
            extraInfo = "",
        )
        return fullWork to chapters
    }

    override suspend fun pages(chapter: Chapter): List<String> {
        val encodedId = URLEncoder.encode(chapter.id, "UTF-8")
        val body = ApiClient.getJson("$apiUrl/at-home/server/$encodedId")
        val atHome = ApiClient.json.decodeFromString<AtHomeResponse>(body)
        val base = atHome.baseUrl.trimEnd('/')
        return atHome.chapter.data.map { fileName ->
            "$base/data/${atHome.chapter.hash}/$fileName"
        }
    }

    /** URL de lista (popular ou últimos), com paginação de 20. */
    private fun listUrl(page: Int, orderFollowedCount: Boolean): String {
        val offset = (page.coerceAtLeast(0)) * PAGE_SIZE
        val order = if (orderFollowedCount) {
            "order[followedCount]=desc"
        } else {
            "order[latestUploadedChapter]=desc"
        }
        return "$apiUrl/manga?limit=$PAGE_SIZE&offset=$offset" +
            "&includes[]=cover_art" +
            "&contentRating[]=safe&contentRating[]=suggestive" +
            "&$order"
    }

    /** Título em inglês, ou o primeiro disponível quando não há "en". */
    private fun MangaDto.preferredTitle(): String =
        attributes.title?.preferred() ?: id

    /** Sinopse em inglês, ou a primeira disponível; "" quando não há. */
    private fun MangaDto.preferredDescription(): String =
        attributes.description?.preferred().orEmpty()

    /** "en" primeiro; senão o primeiro valor do mapa; null se vazio. */
    private fun Map<String, String>.preferred(): String? =
        this["en"]?.ifBlank { null } ?: values.firstOrNull { it.isNotBlank() }

    /** Decodifica a lista do MangaDex item a item: um item mau é
     * descartado, não mata a lista toda (ver MangaListResponse). */
    private fun decodeMangaList(body: String): List<MangaDto> {
        val response = ApiClient.json.decodeFromString<MangaListResponse>(body)
        return response.data.mapNotNull { element ->
            // Serializer explícito (e não reified): o reified não
            // pode ser usado dentro do lambda do runCatching.
            runCatching {
                ApiClient.json.decodeFromJsonElement(MangaDto.serializer(), element)
            }.getOrNull()
        }
    }

    /** Decodifica o feed item a item, pelo mesmo motivo. */
    private fun decodeFeed(body: String): List<FeedChapterDto> {
        val response = ApiClient.json.decodeFromString<ChapterFeedResponse>(body)
        return response.data.mapNotNull { element ->
            runCatching {
                ApiClient.json.decodeFromJsonElement(FeedChapterDto.serializer(), element)
            }.getOrNull()
        }
    }

    private fun MangaDto.toWork() = Work(
        id = id,
        source = SourceId.MANGADEX,
        title = preferredTitle(),
        coverUrl = coverFileName()?.let { fileName ->
            "$coverBaseUrl/$id/$fileName"
        },
        description = preferredDescription(),
        genres = attributes.tags.mapNotNull { tag ->
            tag.attributes.name?.preferred()
        },
        status = attributes.status.orEmpty(),
        detailUrl = "$siteUrl/title/$id",
        extraInfo = "",
        isAdult = false,
    )

    companion object {
        /** Tamanho de página das listas do MangaDex. */
        const val PAGE_SIZE = 20
    }
}

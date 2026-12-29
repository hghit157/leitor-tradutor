// Adaptador Source (Tachiyomi) -> MangaSource (app).
//
// Uma instância por FONTE de uma extensão Mihon/Komikku (um pacote
// pode trazer várias fontes — ex.: uma por idioma).
// O id da fonte no app é "mihon:<pacote>:<id da fonte>" e compõe o
// Work.id como "<id da fonte>::<url remota>", igual às extensões
// v1 — o repositório resolve tudo pelo prefixo, sem mudar o banco.
//
// REGRAS (1.0.5: sem filtro de conteúdo adulto, por decisão do
// usuário — 28/12/2026, 21:09):
// - Uma fonte que falha não derruba as outras: nas listas, o erro
//   propaga-se para o repositório, que isola por fonte (ver
//   LibraryRepository.aggregateManga); em details()/pages() a falha
//   lança Exception com mensagem clara.
// - Só a 1ª página é pedida nas listas (popular/latest/search
//   ignoram paginação para já — o app não pagina estas listas).
package com.multifontes.leitor.tradutor.data.mihon

import com.multifontes.leitor.tradutor.data.api.MangaSource
import com.multifontes.leitor.tradutor.model.Chapter
import com.multifontes.leitor.tradutor.model.SourceId
import com.multifontes.leitor.tradutor.model.Work
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.online.HttpSource

class MihonMangaSource(
    val packageName: String,
    val source: Source,
) : MangaSource {

    companion object {
        /** Prefixo do id de fonte Mihon no Work.id composto. */
        const val ID_PREFIX = "mihon:"

        /** Id de fonte a partir do pacote e do id Tachiyomi. */
        fun extensionIdFor(packageName: String, sourceId: Long): String =
            "$ID_PREFIX$packageName:$sourceId"

        /** As listas do app pedem sempre a 1ª página. */
        private const val FIRST_PAGE = 1
    }

    /** Id desta fonte no app ("mihon:<pacote>:<id>"). */
    val extensionId: String = extensionIdFor(packageName, source.id)

    /** Nome a mostrar no selo da obra (ex.: "Manga Flix (pt)"). */
    val displayName: String = run {
        val lang = (source as? CatalogueSource)?.lang.orEmpty()
        if (lang.isBlank()) source.name else "${source.name} ($lang)"
    }

    private val baseUrl: String? = (source as? HttpSource)?.baseUrl

    override suspend fun popular(page: Int): List<Work> =
        source.getPopularManga(FIRST_PAGE).mangas.mapNotNull { it.toWork() }

    override suspend fun latest(page: Int): List<Work> {
        if (!source.supportsLatest) return emptyList()
        return source.getLatestUpdates(FIRST_PAGE).mangas.mapNotNull { it.toWork() }
    }

    override suspend fun search(query: String, page: Int): List<Work> {
        if (query.isBlank()) return latest(page)
        return source.getSearchManga(FIRST_PAGE, query, safeFilterList())
            .mangas.mapNotNull { it.toWork() }
    }

    override suspend fun details(work: Work): Pair<Work, List<Chapter>> {
        val remoteId = com.multifontes.leitor.tradutor.data.extensions
            .GenericApiSource.remoteWorkId(work)
        val manga = SManga.create().apply {
            url = remoteId
            title = work.title
        }
        val update = runCatching {
            source.getMangaUpdate(
                manga = manga,
                chapters = emptyList(),
                fetchDetails = true,
                fetchChapters = true,
            )
        }.getOrElse { error ->
            throw Exception("Fonte $displayName: falha ao carregar detalhes ($error)")
        }
        val full = runCatching { update.manga() }.getOrElse { error ->
            throw Exception("Fonte $displayName: falha ao carregar detalhes ($error)")
        }
        val chapters = runCatching { update.chapters() }.getOrElse { error ->
            throw Exception("Fonte $displayName: falha ao carregar capítulos ($error)")
        }.mapNotNull { it.toChapter(work.id) }
            .sortedBy { it.number }
        val fullWork = full.toWork()?.copy(
            id = work.id,
            title = full.title.ifBlank { work.title },
            totalChapters = chapters.size,
        ) ?: work.copy(totalChapters = chapters.size)
        return fullWork to chapters
    }

    override suspend fun pages(chapter: Chapter): List<String> {
        val schapter = SChapter.create().apply {
            url = chapter.id
            name = chapter.name
            chapter_number = chapter.number
        }
        // 1.0.8 — capítulo bloqueado: a fonte lança "Locked chapter,
        // unlock in WebView." e exige desbloqueio numa WebView. Em
        // vez de embrulhar o erro numa Exception genérica (que
        // escondia o tipo), lança-se LockedChapterException com a URL
        // do capítulo, para o leitor abrir a tela de desbloqueio.
        val pages = runCatching { source.getPageList(schapter) }.getOrElse { error ->
            if (isLockedChapterError(error)) {
                throw LockedChapterException(chapterUrlFor(schapter))
            }
            throw Exception("Fonte $displayName: falha ao carregar páginas ($error)")
        }
        val urls = mutableListOf<String>()
        for (page in pages) {
            val url = page.imageUrl
                ?: (source as? HttpSource)?.let { http ->
                    runCatching { http.getImageUrl(page) }.getOrNull()
                }
            if (!url.isNullOrBlank()) urls += url
        }
        return urls
    }

    /**
     * Headers para carregar as imagens das páginas no leitor
     * (Referer da fonte + User-Agent). O leitor usa-os no Coil; sem
     * eles, os sites que exigem Referer devolvem 403.
     */
    override fun pageHeaders(chapter: Chapter): Map<String, String> {
        val http = source as? HttpSource ?: return emptyMap()
        return runCatching { http.headers.toMultimap() }.getOrDefault(emptyMap())
            .mapNotNull { (name, values) ->
                val value = values.firstOrNull().orEmpty()
                if (value.isBlank()) null else name to value
            }.toMap()
    }

    /** Filtros por omissão da fonte; uma fonte má não quebra a busca. */
    private fun safeFilterList(): FilterList =
        runCatching { source.getFilterList() }.getOrDefault(FilterList())

    /** SManga -> Work do app. 1.0.5: sem filtro de conteúdo adulto. */
    private fun SManga.toWork(): Work? {
        val cover = thumbnail_url?.let { resolveUrl(it) }
        val detailUrl = runCatching {
            (source as? HttpSource)?.getMangaUrl(this)
        }.getOrNull() ?: resolveUrl(url)
        return Work(
            id = com.multifontes.leitor.tradutor.data.extensions
                .GenericApiSource.encodeWorkId(extensionId, url),
            source = SourceId.EXTENSION,
            title = title,
            coverUrl = cover,
            description = description.orEmpty(),
            genres = genres,
            status = statusText(status),
            detailUrl = detailUrl,
            extraInfo = displayName,
            totalChapters = 0,
            rating = rating?.let { it.score / 10f },
            isAdult = false,
        )
    }

    /** SChapter -> Chapter do app; null quando não tem url. */
    private fun SChapter.toChapter(workId: String): Chapter? {
        if (url.isBlank()) return null
        val parsed = number?.trim()?.toFloatOrNull()
        val numeric = when {
            chapter_number.isFinite() && chapter_number != 0f -> chapter_number
            parsed != null && parsed.isFinite() -> parsed
            else -> 0f
        }
        return Chapter(
            id = url,
            workId = workId,
            source = SourceId.EXTENSION,
            number = numeric,
            name = name.ifBlank { "Capítulo $numeric" },
            dateMillis = date_upload,
        )
    }

    /** URL absoluta do capítulo (1.0.8): a da fonte, ou a relativa resolvida contra o baseUrl. */
    private fun chapterUrlFor(schapter: SChapter): String {
        val http = source as? HttpSource
        val absolute = http?.let {
            runCatching { it.getChapterUrl(schapter) }.getOrNull()
        }
        if (!absolute.isNullOrBlank()) return absolute
        return resolveUrl(schapter.url)
    }

    /** URL relativa -> absoluta contra o baseUrl da fonte. */
    private fun resolveUrl(raw: String): String {
        val clean = raw.trim()
        if (clean.startsWith("http://") || clean.startsWith("https://")) return clean
        val base = baseUrl?.trimEnd('/') ?: return clean
        return base + "/" + clean.trimStart('/')
    }

    private fun statusText(status: Int): String = when (status) {
        SManga.ONGOING -> "Em andamento"
        SManga.COMPLETED -> "Concluído"
        SManga.LICENSED -> "Licenciado"
        SManga.PUBLISHING_FINISHED -> "Publicação terminada"
        SManga.CANCELLED -> "Cancelado"
        SManga.ON_HIATUS -> "Em hiato"
        SManga.DROPPED -> "Cancelado pela fonte"
        SManga.UPCOMING -> "Em breve"
        else -> "Desconhecido"
    }
}

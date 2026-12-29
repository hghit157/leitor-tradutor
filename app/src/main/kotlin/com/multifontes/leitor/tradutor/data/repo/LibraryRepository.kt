// Repositório da biblioteca local + acesso às fontes (só mangá).
// Otaku Translate 1.0.5: SEM fonte embutida — o MangaDex foi
// removido por decisão do usuário (28/12/2026, 21:09); as fontes
// chegam só por extensões (v1 ou Mihon/Komikku). SEM filtro de
// conteúdo adulto, também por decisão dele (21:09): todas as
// extensões carregam e nenhuma obra é descartada por ser +18.
// É a única porta de entrada da UI para o catálogo.
package com.multifontes.leitor.tradutor.data.repo

import com.multifontes.leitor.tradutor.data.api.MangaSource
import com.multifontes.leitor.tradutor.data.extensions.ExtensionRegistry
import com.multifontes.leitor.tradutor.db.FavoriteEntity
import com.multifontes.leitor.tradutor.db.HistoryEntity
import com.multifontes.leitor.tradutor.db.LibraryDao
import com.multifontes.leitor.tradutor.db.ProgressEntity
import com.multifontes.leitor.tradutor.model.Chapter
import com.multifontes.leitor.tradutor.model.SourceId
import com.multifontes.leitor.tradutor.model.Work
import kotlinx.coroutines.flow.Flow

class LibraryRepository(private val dao: LibraryDao) {

    companion object {
        /** Chave de uma obra no banco: "${source.name}:${work.id}". */
        fun workKey(work: Work): String = "${work.source.name}:${work.id}"
    }

    // ---------- Favoritos ----------

    /** Favoritos (mangá), do mais recente ao mais antigo. */
    fun favoritesFlow(): Flow<List<FavoriteEntity>> = dao.favorites()

    /**
     * Alterna o favorito: insere se a obra não está favoritada e devolve true,
     * ou remove se já está e devolve false.
     */
    suspend fun toggleFavorite(work: Work): Boolean {
        val key = workKey(work)
        return if (dao.isFavorite(key)) {
            dao.deleteFavorite(key)
            false
        } else {
            dao.insertFavorite(
                FavoriteEntity(
                    workKey = key,
                    title = work.title,
                    coverUrl = work.coverUrl,
                    source = work.source.name,
                    isAnime = false,
                    addedAt = System.currentTimeMillis(),
                    totalChapters = work.totalChapters
                )
            )
            true
        }
    }

    /** true quando a obra já está nos favoritos. */
    suspend fun isFavorite(workKey: String): Boolean = dao.isFavorite(workKey)

    /** Remove uma obra dos favoritos (sem alternar). */
    suspend fun removeFavorite(workKey: String) {
        dao.deleteFavorite(workKey)
    }

    // ---------- Progresso e histórico ----------

    /** Progresso de uma obra (último capítulo lido), ou null se nunca foi lida. */
    suspend fun getProgress(workKey: String): ProgressEntity? = dao.getProgress(workKey)

    /** Grava o último capítulo lido de uma obra. */
    suspend fun updateProgress(workKey: String, chapter: Float) {
        dao.upsertProgress(
            ProgressEntity(
                workKey = workKey,
                lastRead = chapter,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    /** Regista um capítulo aberto no histórico de leitura. */
    suspend fun recordHistory(workKey: String, chapterNumber: Float, chapterTitle: String) {
        dao.upsertHistory(
            HistoryEntity(
                workKey = workKey,
                chapterNumber = chapterNumber,
                chapterTitle = chapterTitle,
                openedAt = System.currentTimeMillis()
            )
        )
    }

    /** Histórico de leitura, da obra aberta mais recentemente à mais antiga. */
    fun historyFlow(): Flow<List<HistoryEntity>> = dao.history()

    // ---------- Catálogo de mangá/manhwa (só extensões, 1.0.5) ----------

    /** Populares das fontes de mangá ativas (extensões). */
    suspend fun popularManga(page: Int): List<Work> =
        aggregateManga { source -> source.popular(page) }

    /** Últimos lançamentos das fontes de mangá ativas. */
    suspend fun latestManga(page: Int): List<Work> =
        aggregateManga { source -> source.latest(page) }

    /** Busca nas fontes de mangá ativas (extensões). */
    suspend fun searchManga(query: String, page: Int): List<Work> =
        aggregateManga { source -> source.search(query, page) }

    /**
     * Busca global: o mesmo que [searchManga] — agrega TODAS as fontes
     * de mangá ativas, incluindo extensões. Ponto de entrada nomeado
     * para a UI.
     */
    suspend fun searchAllManga(query: String, page: Int): List<Work> =
        searchManga(query, page)

    /**
     * Agrega uma chamada de lista por TODAS as fontes de mangá
     * ativas (só extensões desde a 1.0.5). Cada fonte tem try/catch
     * próprio — uma extensão má não mata a busca das outras.
     * Deduplica por workKey. Sem filtro de conteúdo adulto (1.0.5,
     * decisão do usuário).
     */
    private suspend fun aggregateManga(
        call: suspend (MangaSource) -> List<Work>,
    ): List<Work> {
        val works = mutableListOf<Work>()
        for (source in ExtensionRegistry.activeMangaSources()) {
            val result = runCatching { call(source) }.getOrDefault(emptyList())
            works += result
        }
        val seen = HashSet<String>()
        return works.filter { work -> seen.add(workKey(work)) }
    }

    // ---------- Detalhes e páginas ----------

    /**
     * Obra completa + lista de capítulos (ordenada por número).
     * O id NÃO se normaliza: o id de extensão
     * ("<extensão>::<remoto>") não se toca.
     */
    suspend fun mangaDetails(work: Work): Pair<Work, List<Chapter>> {
        val source = when (work.source) {
            // Fontes removidas (MangaDex na 1.0.5; MANGAFLIX/MANHASTRO/
            // ANIMEFIRE na 1.0.0): um favorito antigo destas fontes já
            // não resolve.
            SourceId.MANGADEX, SourceId.MANGAFLIX, SourceId.MANHASTRO, SourceId.ANIMEFIRE ->
                throw IllegalArgumentException("Fonte ${work.source} removida")
            // Extensão v1: resolve pela fonte ativa; sem ela (desinstalada
            // ou desativada) o erro é claro — a UI mostra "tentar de novo".
            SourceId.EXTENSION -> ExtensionRegistry.sourceForWork(work)
                ?: throw IllegalArgumentException("Extensão da obra não instalada ou desativada")
        }
        return source.details(work)
    }

    /** URLs das imagens das páginas de um capítulo, na ordem de leitura. */
    suspend fun chapterPages(chapter: Chapter): List<String> {
        val source = when (chapter.source) {
            SourceId.MANGADEX, SourceId.MANGAFLIX, SourceId.MANHASTRO, SourceId.ANIMEFIRE ->
                throw IllegalArgumentException("Fonte ${chapter.source} removida")
            SourceId.EXTENSION -> ExtensionRegistry.sourceForChapter(chapter)
                ?: throw IllegalArgumentException("Extensão do capítulo não instalada ou desativada")
        }
        return source.pages(chapter)
    }

    /** true quando a obra é adulta (+18). 1.0.5: sem filtro — só informativa. */
    fun isAdult(work: Work): Boolean = work.isAdult
}

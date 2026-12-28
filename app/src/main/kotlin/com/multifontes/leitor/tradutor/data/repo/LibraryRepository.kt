// Repositório da biblioteca local + acesso às fontes (só mangá).
// Otaku Translate 1.0.0: fonte embutida única é o MangaDex (inglês);
// as outras fontes chegam por extensões v1. É a única porta de entrada
// da UI para o catálogo: todo método de lista/busca descarta obras
// adultas, e os detalhes de uma obra adulta lançam
// IllegalStateException — nada de +18 no app, sem exceções.
package com.multifontes.leitor.tradutor.data.repo

import com.multifontes.leitor.tradutor.data.api.MangaSource
import com.multifontes.leitor.tradutor.data.api.Sources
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
     * ou remove se já está e devolve false. Obra adulta nunca entra:
     * lança IllegalStateException.
     */
    suspend fun toggleFavorite(work: Work): Boolean {
        if (work.isAdult) throw IllegalStateException("Conteúdo adulto bloqueado")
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

    // ---------- Catálogo de mangá/manhwa (MangaDex + extensões) ----------

    /** Populares das fontes de mangá ativas (embutidas + extensões), sem obras adultas. */
    suspend fun popularManga(page: Int): List<Work> =
        aggregateManga { source -> source.popular(page) }

    /** Últimos lançamentos das fontes de mangá ativas, sem obras adultas. */
    suspend fun latestManga(page: Int): List<Work> =
        aggregateManga { source -> source.latest(page) }

    /** Busca nas fontes de mangá ativas (embutidas + extensões), sem obras adultas. */
    suspend fun searchManga(query: String, page: Int): List<Work> =
        aggregateManga { source -> source.search(query, page) }

    /**
     * Busca global: o mesmo que [searchManga] — agrega TODAS as fontes
     * de mangá ativas, incluindo extensões. O erro da fonte embutida
     * sobe para a UI (ver [aggregateManga]); só as extensões têm
     * try/catch por fonte. Ponto de entrada nomeado para a UI.
     */
    suspend fun searchAllManga(query: String, page: Int): List<Work> =
        searchManga(query, page)

    /**
     * Agrega uma chamada de lista por TODAS as fontes de mangá
     * ativas (embutidas primeiro, extensões depois).
     * A fonte EMBUTIDA (MangaDex) NÃO tem o erro engolido: se ela
     * falhar, a exceção sobe e a UI mostra o erro real com
     * "tentar de novo" — nunca uma lista vazia a fingir que não
     * há resultados (foi o bug da busca/Populares vazios na 1.0.0:
     * o parse falhava, o try/catch engolia e a tela dizia
     * "Nada encontrado"). Só as EXTENSÕES mantêm o try/catch por
     * fonte — uma extensão má não mata a busca das outras.
     * Deduplica por workKey e descarta obras adultas.
     */
    private suspend fun aggregateManga(
        call: suspend (MangaSource) -> List<Work>,
    ): List<Work> {
        val works = mutableListOf<Work>()
        for (source in ExtensionRegistry.activeMangaSources()) {
            val result = if (source in Sources.mangaSources) {
                // Embutida: o erro sobe para a UI.
                call(source)
            } else {
                runCatching { call(source) }.getOrDefault(emptyList())
            }
            works += result
        }
        val seen = HashSet<String>()
        return works
            .filter { !it.isAdult }
            .filter { work -> seen.add(workKey(work)) }
    }

    // ---------- Detalhes e páginas ----------

    /**
     * Obra completa + lista de capítulos (ordenada por número).
     * Lança IllegalStateException quando a obra é adulta — nem os
     * detalhes abrem. O id NÃO se normaliza: o MangaDex usa o id da
     * API tal como vem da lista, e o id de extensão
     * ("<extensão>::<remoto>") também não se toca.
     */
    suspend fun mangaDetails(work: Work): Pair<Work, List<Chapter>> {
        if (work.isAdult) throw IllegalStateException("Conteúdo adulto bloqueado")
        val source = when (work.source) {
            SourceId.MANGADEX -> Sources.mangaDex
            // Fontes legadas (MANGAFLIX/MANHASTRO/ANIMEFIRE): sem fonte
            // na v1 — um favorito antigo destas fontes já não resolve.
            SourceId.MANGAFLIX, SourceId.MANHASTRO, SourceId.ANIMEFIRE ->
                throw IllegalArgumentException("Fonte ${work.source} removida na 1.0.0")
            // Extensão v1: resolve pela fonte ativa; sem ela (desinstalada
            // ou desativada) o erro é claro — a UI mostra "tentar de novo".
            SourceId.EXTENSION -> ExtensionRegistry.sourceForWork(work)
                ?: throw IllegalArgumentException("Extensão da obra não instalada ou desativada")
        }
        val result = source.details(work)
        if (result.first.isAdult) throw IllegalStateException("Conteúdo adulto bloqueado")
        return result
    }

    /** URLs das imagens das páginas de um capítulo, na ordem de leitura. */
    suspend fun chapterPages(chapter: Chapter): List<String> {
        val source = when (chapter.source) {
            SourceId.MANGADEX -> Sources.mangaDex
            SourceId.MANGAFLIX, SourceId.MANHASTRO, SourceId.ANIMEFIRE ->
                throw IllegalArgumentException("Fonte ${chapter.source} removida na 1.0.0")
            SourceId.EXTENSION -> ExtensionRegistry.sourceForChapter(chapter)
                ?: throw IllegalArgumentException("Extensão do capítulo não instalada ou desativada")
        }
        return source.pages(chapter)
    }

    /** true quando a obra é adulta (+18) e tem de ficar fora do app. */
    fun isAdult(work: Work): Boolean = work.isAdult
}

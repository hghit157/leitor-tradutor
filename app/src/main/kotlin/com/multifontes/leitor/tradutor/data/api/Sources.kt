// Contratos das fontes, usados pela UI (Home/Search/Details/Reader).
// Otaku Translate 1.0.0: só uma fonte embutida, o MangaDex (inglês).
// As outras fontes chegam por extensões v1 (ver ExtensionRegistry).
package com.multifontes.leitor.tradutor.data.api

import com.multifontes.leitor.tradutor.model.Chapter
import com.multifontes.leitor.tradutor.model.Work

/** Fonte de mangá/manhwa (MangaDex embutido, ou uma extensão v1). */
interface MangaSource {
    /** Populares (page ignorado quando a API não pagina — devolve a lista toda). */
    suspend fun popular(page: Int): List<Work>

    /** Últimos lançamentos. */
    suspend fun latest(page: Int): List<Work>

    /** Busca por texto; sem texto, cai para os últimos lançamentos. */
    suspend fun search(query: String, page: Int): List<Work>

    /** Obra completa + lista de capítulos (ordenada por número). */
    suspend fun details(work: Work): Pair<Work, List<Chapter>>

    /** URLs das imagens das páginas de um capítulo, na ordem de leitura. */
    suspend fun pages(chapter: Chapter): List<String>

    /**
     * Texto de um capítulo de novel, ou null quando a fonte não tem
     * capítulos de texto ou o capítulo é de imagens. Por omissão null —
     * nenhuma fonte da v1 implementa. A UI deve chamar isto antes de
     * `pages()`: se devolver texto, abre o leitor de texto; senão,
     * `pages()`.
     */
    suspend fun textContent(chapter: Chapter): String? = null
}

/** As fontes do app, já instanciadas. Só o MangaDex embutido — nada de anime, nada +18. */
object Sources {
    val mangaDex: MangaSource = MangaDexApi()

    /** Fontes de mangá/manhwa embutidas (para a busca em "Todas"). */
    val mangaSources: List<MangaSource> = listOf(mangaDex)
}

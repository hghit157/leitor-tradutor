// Contratos das fontes, usados pela UI (Home/Search/Details/Reader).
// Otaku Translate 1.0.5: SEM fonte embutida — o MangaDex foi
// removido por decisão do usuário (28/12/2026, 21:09). Todas as
// fontes chegam por extensões (v1 ou Mihon/Komikku instaladas);
// sem extensão ativa, o catálogo fica vazio (ver ExtensionRegistry).
package com.multifontes.leitor.tradutor.data.api

import com.multifontes.leitor.tradutor.model.Chapter
import com.multifontes.leitor.tradutor.model.Work

/** Fonte de mangá/manhwa (uma extensão v1 ou Mihon). */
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

    /**
     * Headers HTTP para carregar as imagens das páginas de um
     * capítulo no leitor (ex.: o Referer da fonte). Por omissão
     * vazio — só as fontes Mihon o preenchem (o headers da fonte).
     * O leitor usa-os no Coil; sem eles, os sites que exigem
     * Referer devolvem 403 nas imagens.
     */
    fun pageHeaders(chapter: Chapter): Map<String, String> = emptyMap()
}

/** As fontes do app, já instanciadas. 1.0.5: nenhuma embutida. */
object Sources {
    /** Fontes de mangá/manhwa embutidas — vazia desde a 1.0.5. */
    val mangaSources: List<MangaSource> = emptyList()
}

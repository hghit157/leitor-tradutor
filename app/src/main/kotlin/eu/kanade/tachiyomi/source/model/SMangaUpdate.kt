// Implementação HOST da API Tachiyomi (extensions-lib 1.6/1.7).
// Ver o comentário no topo de SManga.kt para o contrato.
//
// O construtor primário (3 lambdas suspend) TEM de existir com esta
// forma exata: o KeiSource verifica-o por reflexão (AppSupport) e
// usa-o quando o host o tem. Os getters legados `getManga` /
// `getChapters` (nomes JVM via @JvmName) correm os lambdas com
// runBlocking, como no Mihon — extensões antigas que os chamam
// continuam a funcionar.
package eu.kanade.tachiyomi.source.model

import kotlinx.coroutines.runBlocking

@Suppress("Unused")
class SMangaUpdate(
    val manga: suspend () -> SManga,
    val chapters: suspend () -> List<SChapter>,
    /**
     * Manga related to this one, fetched only when the app asks. `null` when the source doesn't provide related
     * manga.
     *
     * @since tachiyomix 1.7
     */
    val related: (suspend () -> List<SManga>)? = null,
) {
    constructor(
        manga: SManga,
        chapters: List<SChapter>,
        related: List<SManga>? = null,
    ) : this({ manga }, { chapters }, related?.let { list -> suspend { list } })

    constructor(
        manga: SManga,
        chapters: suspend () -> List<SChapter>,
        related: (suspend () -> List<SManga>)? = null,
    ) : this({ manga }, chapters, related)

    /** The only constructor apps without tachiyomix 1.7 have. */
    constructor(manga: SManga, chapters: List<SChapter>) : this({ manga }, { chapters })

    @Deprecated("Use the suspend API instead", level = DeprecationLevel.HIDDEN)
    @JvmName("getManga")
    fun getMangaLegacy(): SManga = runBlocking { manga() }

    @Deprecated("Use the suspend API instead", level = DeprecationLevel.HIDDEN)
    @JvmName("getChapters")
    fun getChaptersLegacy(): List<SChapter> = runBlocking { chapters() }
}

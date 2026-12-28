// Implementação HOST da API Tachiyomi (extensions-lib 1.6/1.7).
// Ver o comentário no topo de SManga.kt para o contrato.
//
// Diferença para o stub: o `index` aqui funciona de verdade — o
// KeiSource (no dex da extensão) constrói Pages com o construtor
// (index, url, imageUrl, uri) e lê `.index` na conversão de volta.
package eu.kanade.tachiyomi.source.model

import android.net.Uri

@Suppress("Unused")
class Page(
    val url: String = "",
    var imageUrl: String? = null,
    /**
     * Key of the music playing on this page, not a url that expires. Consecutive pages with the same key are one
     * track, `null` is silence.
     *
     * @see SChapter.hasMusic
     * @since tachiyomix 1.7
     */
    var musicKey: String? = null,
) {
    @Deprecated("Not used by the app")
    var index: Int = 0
        private set

    @Deprecated("Not used by sources")
    var uri: Uri? = null

    @Suppress("DEPRECATION")
    @Deprecated("The app doesn't utilize the index and uri fields", ReplaceWith("Page(url, imageUrl)"))
    constructor(
        index: Int,
        url: String = "",
        imageUrl: String? = null,
        uri: Uri? = null,
    ) : this(url, imageUrl) {
        this.index = index
        this.uri = uri
    }
}

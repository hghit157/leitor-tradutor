// Implementação HOST da API Tachiyomi (extensions-lib 1.6/1.7).
// Ver o comentário no topo de SManga.kt para o contrato.
//
// Pontos que o dex da extensão exige desta classe (verificado no
// KeiSource.kt real, keiyoushi/extensions-source):
// - `headers` TEM de ser `by lazy`: o init do KeiSource substitui
//   por reflexão o campo `headers$delegate` desta classe para o
//   headers deixar de ser lazy. Sem o `by lazy`, o campo não
//   existe e a fonte rebenta ao instanciar (NoSuchFieldException).
//   Por isso `headers` é `open` (uma extensão pode sobrepor) e lazy.
// - `network` vem do MihonRuntime (singleton do host), por getter —
//   sem campo nem inicialização no construtor, para não haver
//   problema de ordem de arranque: o loader garante o init antes
//   de instanciar qualquer fonte.
// - `id` NÃO é declarado aqui: a interface Source exige-o e cada
//   fonte declara o seu (o stub punha um `throw` que nunca podia
//   correr — aqui pura e simplesmente não há default).
// - `client` por omissão é o cliente partilhado do NetworkHelper;
//   o KeiSource sobrepõe-no com o seu próprio (final override).
// - `imageRequestFor` / `musicRequestFor` são extras DO HOST
//   (não estão no stub): o adaptador precisa de chamar os métodos
//   protected `imageRequest`/`musicRequest` de fora, e estes
//   wrappers públicos fazem-no com dispatch virtual — ou seja,
//   respeitam o override da fonte.
package eu.kanade.tachiyomi.source.online

import com.multifontes.leitor.tradutor.data.mihon.MihonRuntime
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import okhttp3.Headers
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * A simple implementation for sources from a website.
 */
@Suppress("UNUSED", "UnusedReceiverParameter")
abstract class HttpSource : CatalogueSource {

    /**
     * Network service.
     */
    protected val network: NetworkHelper get() = MihonRuntime.requireNetworkHelper()

    /**
     * Base url of the website without the trailing slash, like: http://mysite.com
     */
    abstract val baseUrl: String

    /**
     * Returns the base (home) URL of the website as a string.
     *
     * @return The website’s home page URL. Defaults to [baseUrl].
     */
    open fun getHomeUrl(): String = baseUrl

    /**
     * Headers used for requests.
     *
     * Tem de ser `by lazy` — ver o comentário no topo do ficheiro.
     */
    open val headers: Headers by lazy { headersBuilder().build() }

    /**
     * Default network client for doing requests.
     */
    open val client: OkHttpClient by lazy { network.client }

    /**
     * Headers builder for requests. Implementations can override this method for custom headers.
     */
    protected open fun headersBuilder(): Headers.Builder =
        Headers.Builder().set("User-Agent", network.defaultUserAgent)

    /**
     * Visible name of the source.
     */
    override fun toString(): String = name

    /**
     * Returns the image url for the provided [page]. The function is only called if [Page.imageUrl] is null.
     *
     * @since tachiyomix 1.6
     * @param page the page whose source image has to be fetched.
     */
    open suspend fun getImageUrl(page: Page): String =
        throw UnsupportedOperationException("getImageUrl not implemented")

    /**
     * Returns the request for getting the source image. Override only if it's needed to override
     * the url, send different headers or request method like POST.
     *
     * @param page the chapter whose page list has to be fetched
     */
    protected open fun imageRequest(page: Page): Request =
        Request.Builder().url(page.imageUrl!!).headers(headers).build()

    /**
     * Returns the request for the music of [Page.musicKey].
     *
     * @since tachiyomix 1.7
     */
    protected open suspend fun musicRequest(page: Page): Request =
        throw UnsupportedOperationException("musicRequest not implemented")

    /**
     * Returns the url of the provided manga
     *
     * @since tachiyomix 1.4
     * @param manga the manga
     * @return url of the manga
     */
    abstract fun getMangaUrl(manga: SManga): String

    /**
     * Returns the url of the provided chapter
     *
     * @since tachiyomix 1.4
     * @param chapter the chapter
     * @return url of the chapter
     */
    abstract fun getChapterUrl(chapter: SChapter): String

    /**
     * Wrapper público (só do host) para [imageRequest]: o adaptador
     * precisa do pedido com os headers certos da fonte para carregar
     * as imagens no leitor.
     */
    fun imageRequestFor(page: Page): Request = imageRequest(page)

    /**
     * Wrapper público (só do host) para [musicRequest].
     */
    suspend fun musicRequestFor(page: Page): Request = musicRequest(page)
}

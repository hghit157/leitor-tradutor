// Implementação HOST da API Tachiyomi (extensions-lib 1.6/1.7).
// Ver o comentário no topo de SManga.kt para o contrato.
//
// O cliente OkHttp 5.4.0 (a versão exata contra a qual o keiyoushi
// compila as extensões) TEM de trazer estes 3 interceptores de
// aplicação — o KeiSource verifica-os pelo simple name no primeiro
// acesso a `client` e rebenta com IllegalStateException se faltar
// um: UncaughtExceptionInterceptor, UserAgentInterceptor,
// CloudflareInterceptor. E NÃO pode trazer IgnoreGzipInterceptor
// nem BrotliInterceptor nos network interceptors (o KeiSource
// também verifica isso). O CloudflareInterceptor aqui é só
// pass-through: sem resolver desafios WebView, um site com
// challenge Cloudflare devolve 403 — limitação documentada.
package eu.kanade.tachiyomi.network

import android.content.Context
import eu.kanade.tachiyomi.network.interceptor.CloudflareInterceptor
import eu.kanade.tachiyomi.network.interceptor.UncaughtExceptionInterceptor
import eu.kanade.tachiyomi.network.interceptor.UserAgentInterceptor
import okhttp3.Cache
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

@Suppress("Unused")
class NetworkHelper(context: Context?) {

    /** User-Agent de navegador usado por omissão nas fontes. */
    val defaultUserAgent: String =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private val cookieJar = InMemoryCookieJar()

    private val cache: Cache? = runCatching {
        val dir = context?.cacheDir
            ?: throw IllegalStateException("sem context para a cache")
        Cache(File(dir, "mihon_http_cache"), CACHE_SIZE_BYTES)
    }.getOrNull()

    val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .cookieJar(cookieJar)
            .cache(cache)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(UncaughtExceptionInterceptor())
            .addInterceptor(UserAgentInterceptor(defaultUserAgent))
            .addInterceptor(CloudflareInterceptor())
            .build()
    }

    /**
     * Injeta cookies no jar das fontes (1.0.8): os cookies que a
     * WebView de desbloqueio guardou (ver WebViewCookieSync) passam
     * a ir nos pedidos OkHttp da fonte — é o que faz o desbloqueio
     * valer fora da WebView. O jar é o mesmo do `client` (e do
     * cliente que o KeiSource deriva dele).
     */
    fun addCookies(url: HttpUrl, cookies: List<Cookie>) {
        cookieJar.saveFromResponse(url, cookies)
    }

    companion object {
        private const val CACHE_SIZE_BYTES = 32L * 1024L * 1024L
    }

    /**
     * CookieJar só em memória: chega para sessões e para os cookies
     * que as fontes precisam durante o uso. Não persiste entre
     * arranques — uma fonte que precise de login persistente volta a
     * pedir (limitação documentada no STATUS.md).
     */
    private class InMemoryCookieJar : CookieJar {
        private val store = HashMap<String, MutableList<Cookie>>()

        @Synchronized
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val kept = cookies.filter { it.expiresAt > System.currentTimeMillis() }
            if (kept.isEmpty()) return
            val list = store.getOrPut(url.host) { mutableListOf() }
            for (cookie in kept) {
                list.removeAll { it.name == cookie.name && it.path == cookie.path }
                list += cookie
            }
        }

        @Synchronized
        override fun loadForRequest(url: HttpUrl): List<Cookie> {
            val now = System.currentTimeMillis()
            val list = store[url.host] ?: return emptyList()
            list.removeAll { it.expiresAt <= now }
            return list.filter { it.matches(url) }.toList()
        }
    }
}

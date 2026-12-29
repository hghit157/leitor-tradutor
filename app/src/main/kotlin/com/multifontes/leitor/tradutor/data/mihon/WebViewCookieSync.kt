// Ponte entre a WebView de desbloqueio e o cliente das fontes
// Mihon (1.0.8).
//
// O `CookieManager` da WebView e o `CookieJar` do OkHttp são dois
// mundos separados: a WebView guarda os cookies da sessão (login,
// verificação, captcha resolvido) no seu próprio armazém e o
// cliente OkHttp das fontes nunca os vê. Sem esta ponte, desbloquear
// no WebView não servia de nada — a fonte voltava a falhar com
// "Locked chapter" no pedido seguinte. O `MihonRuntime` partilha o
// `NetworkHelper` (e o seu jar) com todas as fontes; o cliente do
// KeiSource deriva do `network.client`, por isso herda o jar —
// injetar aqui chega à fonte.
//
// O jar é só em memória (ver NetworkHelper): os cookies do
// desbloqueio perdem-se ao fechar o app — limitação já documentada.
// A própria WebView mantém os seus cookies persistidos, por isso,
// ao voltar ao capítulo, o desbloqueio pode já estar feito lá —
// mas o OkHttp continua a precisar desta sincronização.
package com.multifontes.leitor.tradutor.data.mihon

import android.webkit.CookieManager
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

object WebViewCookieSync {

    /**
     * Lê os cookies que a WebView guardou para [url] e injeta-os no
     * CookieJar das fontes Mihon. Devolve quantos cookies foram
     * injetados (0 quando não há cookies, a URL é inválida ou o
     * runtime ainda não arrancou). Nunca lança.
     */
    fun sync(url: String): Int {
        val httpUrl = url.toHttpUrlOrNull() ?: return 0
        val manager = runCatching { CookieManager.getInstance() }.getOrNull()
            ?: return 0
        runCatching { manager.flush() }
        val header = runCatching { manager.getCookie(url) }.getOrNull().orEmpty()
        if (header.isBlank()) return 0
        val cookies = header.split(";").mapNotNull { raw ->
            val cookie = raw.trim()
            if (cookie.isEmpty()) null else Cookie.parse(httpUrl, cookie)
        }
        if (cookies.isEmpty()) return 0
        return runCatching {
            MihonRuntime.requireNetworkHelper().addCookies(httpUrl, cookies)
            cookies.size
        }.getOrDefault(0)
    }
}

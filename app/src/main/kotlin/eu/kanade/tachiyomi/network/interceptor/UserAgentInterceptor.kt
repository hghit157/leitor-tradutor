// Interceptor de aplicação do cliente partilhado das fontes Mihon.
//
// O nome simples desta classe TEM de ser exatamente
// "UserAgentInterceptor": o KeiSource verifica a presença de um
// interceptor com este nome no cliente base e rebenta se faltar.
// Mete o User-Agent de navegador quando o pedido ainda não traz um.
package eu.kanade.tachiyomi.network.interceptor

import okhttp3.Interceptor
import okhttp3.Response

class UserAgentInterceptor(private val userAgent: String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        if (request.header("User-Agent") != null) return chain.proceed(request)
        return chain.proceed(
            request.newBuilder().header("User-Agent", userAgent).build(),
        )
    }
}

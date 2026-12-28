// Interceptor de aplicação do cliente partilhado das fontes Mihon.
//
// O nome simples desta classe TEM de ser exatamente
// "CloudflareInterceptor": o KeiSource verifica a presença de um
// interceptor com este nome no cliente base e rebenta se faltar.
//
// LIMITAÇÃO HONESTA: este é só pass-through. O CloudflareInterceptor
// real do Mihon deteta o desafio do Cloudflare e pede ao usuário
// para o resolver numa WebView, guardando os cookies da sessão. Sem
// isso, um site protegido por challenge devolve 403 e a fonte falha
// — a UI mostra o erro da fonte, sem fingir que é outra coisa.
// Resolver desafios WebView fica para uma versão futura.
package eu.kanade.tachiyomi.network.interceptor

import okhttp3.Interceptor
import okhttp3.Response

class CloudflareInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        return chain.proceed(chain.request())
    }
}

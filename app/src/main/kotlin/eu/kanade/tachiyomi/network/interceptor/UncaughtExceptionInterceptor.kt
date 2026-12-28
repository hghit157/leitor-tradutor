// Interceptor de aplicação do cliente partilhado das fontes Mihon.
//
// O nome simples desta classe TEM de ser exatamente
// "UncaughtExceptionInterceptor": o KeiSource verifica a presença
// de um interceptor com este nome no cliente base e rebenta se
// faltar. Só regista a exceção e volta a lançá-la.
package eu.kanade.tachiyomi.network.interceptor

import android.util.Log
import okhttp3.Interceptor
import okhttp3.Response

class UncaughtExceptionInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        return try {
            chain.proceed(chain.request())
        } catch (e: Exception) {
            Log.e("MihonNetwork", "Pedido falhou: ${chain.request().url}", e)
            throw e
        }
    }
}

// Arranque do runtime Mihon/Komikku (uma só vez por processo).
//
// O dex das extensões lê 3 coisas do host por Injekt
// (uy.kohesive.injekt, fork null2264 — a mesma versão contra a
// qual o keiyoushi compila as extensões):
// - Application: `keiyoushi.utils.applicationContext` — o
//   KeiSource usa-o para o cache de filtros (cacheDir/source_<id>)
//   e as fontes usam-no para as SharedPreferences (source_<id>).
// - Json (kotlinx.serialization, ignoreUnknownKeys=true,
//   explicitNulls=false): `keiyoushi.utils.jsonInstance`.
// - NetworkHelper: o `network` do HttpSource (o cliente base de
//   onde o KeiSource deriva o cliente da fonte).
//
// O loader chama [ensureInit] antes de instanciar qualquer fonte;
// o [requireNetworkHelper] falha depressa com mensagem clara se
// alguém construir um HttpSource sem o runtime iniciado.
package com.multifontes.leitor.tradutor.data.mihon

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.serialization.json.Json
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.addSingleton

object MihonRuntime {

    @Volatile
    private var initialized = false

    /** Contexto da aplicação (para o loader e o HttpSource). */
    lateinit var appContext: Context
        private set

    /** Cliente partilhado das fontes (ver NetworkHelper). */
    lateinit var networkHelper: NetworkHelper
        private set

    /** Versão do host, lida do PackageManager no init. */
    var versionCode: Int = 8
        private set

    /** Versão do host, lida do PackageManager no init. */
    var versionName: String = "1.0.7"
        private set

    /** Idempotente e seguro a chamar de qualquer thread. */
    fun ensureInit(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val app = context.applicationContext
            appContext = app
            readVersion(app)
            networkHelper = NetworkHelper(app)
            Injekt.addSingleton<Application>(app as Application)
            Injekt.addSingleton<Json>(
                Json { ignoreUnknownKeys = true; explicitNulls = false },
            )
            Injekt.addSingleton<NetworkHelper>(networkHelper)
            initialized = true
        }
    }

    /** NetworkHelper do host; falha com mensagem clara sem init. */
    fun requireNetworkHelper(): NetworkHelper {
        if (!initialized) {
            throw IllegalStateException("MihonRuntime não inicializado")
        }
        return networkHelper
    }

    private fun readVersion(context: Context) {
        runCatching {
            val info = if (android.os.Build.VERSION.SDK_INT >=
                android.os.Build.VERSION_CODES.TIRAMISU
            ) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            versionCode = if (android.os.Build.VERSION.SDK_INT >=
                android.os.Build.VERSION_CODES.P
            ) {
                info.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                info.versionCode
            }
            versionName = info.versionName ?: versionName
        }
    }
}

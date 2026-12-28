// Cookies do desafio Cloudflare do MangaDex (Otaku Translate 1.0.3).
//
// O problema: na rede do usuário (Vivo LTE) o api.mangadex.org
// devolve a página HTML do desafio do Cloudflare em vez de JSON
// (prints de 28/12/2026 às 17:55 — a 1.0.1 passou a mostrar o erro
// de verdade: "Unexpected JSON token at offset 0 ... '<'"). Daqui
// a API responde JSON normal — é bloqueio por IP/rede dele, não
// erro no app.
//
// A mitigação é a do Mihon/Komikku: resolver o desafio numa WebView
// (tela Mais > Resolver Cloudflare) e guardar o cookie
// `cf_clearance` que o Cloudflare lá deixa. O ApiClient passa a
// enviar esse cookie nos pedidos ao mangadex.org, e o getJson
// deteta HTML em vez de JSON e lança um erro acionável em vez do
// erro de parse cru.
//
// Sem proxy inventado: não há rota alternativa oficial para a API
// do MangaDex — o único endereço é api.mangadex.org. Se o desafio
// não resolver, o que resta é trocar de rede (Wi-Fi/dados).
//
// O cookie vive em memória ([CloudflareCookies]) para o ApiClient
// (sem Context) o ler, e persistido em DataStore ([CloudflareStore])
// para sobreviver ao fecho do app. A MainActivity carrega-o no
// arranque. O cookie expira (o Cloudflare dá-lhe horas/dias) —
// quando expirar, o desafio volta e é preciso resolver outra vez.
package com.multifontes.leitor.tradutor.data.cloudflare

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Exceção quando a API devolve a página do desafio Cloudflare em vez de JSON. */
class CloudflareBlockedException(message: String) : Exception(message)

/** Cookie guardado, em memória, para o ApiClient o enviar sem precisar de Context. */
object CloudflareCookies {

    /** Cabeçalho Cookie completo ("cf_clearance=...; ..."), ou null sem cookie guardado. */
    @Volatile
    var cookieHeader: String? = null

    /** true quando o corpo é HTML (página) em vez de JSON. */
    fun isHtml(body: String): Boolean {
        val trimmed = body.trimStart()
        return trimmed.startsWith("<!doctype", ignoreCase = true) ||
            trimmed.startsWith("<html", ignoreCase = true)
    }

    /** true quando o HTML parece a página de desafio do Cloudflare. */
    fun isCloudflareHtml(body: String): Boolean {
        if (!isHtml(body)) return false
        val lower = body.lowercase()
        return "cloudflare" in lower ||
            "cf-challenge" in lower ||
            "attention required" in lower ||
            "just a moment" in lower ||
            "verify you are human" in lower ||
            "cf_clearance" in lower
    }

    /** O valor do cf_clearance dentro de um cabeçalho Cookie, ou null sem ele. */
    fun extractCfClearance(cookieHeader: String?): String? {
        if (cookieHeader.isNullOrBlank()) return null
        for (part in cookieHeader.split(';')) {
            val trimmed = part.trim()
            if (trimmed.startsWith("cf_clearance=")) {
                return trimmed.removePrefix("cf_clearance=").takeIf { it.isNotBlank() }
            }
        }
        return null
    }
}

private val Context.cloudflareDataStore: DataStore<Preferences> by preferencesDataStore(name = "cloudflare")

private val KEY_COOKIE_HEADER = stringPreferencesKey("cookie_header")

/** Persistência do cookie cf_clearance (DataStore "cloudflare"). */
class CloudflareStore(context: Context) {

    private val appContext = context.applicationContext
    private val dataStore = appContext.cloudflareDataStore

    /** Último valor lido do DataStore, guardado em memória (leitura síncrona). */
    private val current = MutableStateFlow<String?>(null)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    init {
        scope.launch { dataStore.data.map { it[KEY_COOKIE_HEADER] }.collect { value -> current.value = value } }
    }

    /** Cookie guardado, ou null quando nunca se resolveu o desafio. */
    fun currentCookie(): String? = current.value

    /**
     * Lê o cookie guardado direto do DataStore (suspenso) — é o que
     * a MainActivity usa no arranque, porque o [currentCookie] ainda
     * não foi alimentado pelo coletor nessa altura.
     */
    suspend fun load(): String? = dataStore.data.map { it[KEY_COOKIE_HEADER] }.first()

    /** Guarda o cabeçalho Cookie completo (tem de conter o cf_clearance). */
    suspend fun save(cookieHeader: String) {
        dataStore.edit { prefs -> prefs[KEY_COOKIE_HEADER] = cookieHeader }
    }

    /** Apaga o cookie guardado (força resolver o desafio outra vez). */
    suspend fun clear() {
        dataStore.edit { prefs -> prefs.remove(KEY_COOKIE_HEADER) }
    }
}

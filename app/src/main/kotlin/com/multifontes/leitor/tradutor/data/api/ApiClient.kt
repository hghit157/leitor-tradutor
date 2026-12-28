// Cliente HTTP partilhado pela fonte embutida (MangaDex) e pelas
// extensões v1 + utilidades de data.
// As APIs respondem JSON direto, sem login.
//
// ATENÇÃO — Cloudflare: na rede do usuário (Vivo LTE) o
// api.mangadex.org devolve a página HTML do desafio do Cloudflare
// em vez de JSON (prints de 28/12/2026 às 17:55). Daqui a API
// responde JSON normal — é bloqueio por IP/rede dele. O getJson
// deteta o HTML e lança CloudflareBlockedException com a instrução
// (Mais > Resolver Cloudflare); o cookie cf_clearance resolvido na
// WebView é enviado nos pedidos ao mangadex.org (ver
// data/cloudflare/CloudflareStore.kt). Erro de HTTP nunca é
// engolido: cada chamada lança Exception com o código e a URL, e a
// UI mostra "tentar de novo" — nunca falha em silêncio.
package com.multifontes.leitor.tradutor.data.api

import com.multifontes.leitor.tradutor.data.cloudflare.CloudflareBlockedException
import com.multifontes.leitor.tradutor.data.cloudflare.CloudflareCookies
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

object ApiClient {

    val json = Json { ignoreUnknownKeys = true }

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36"

    /** Tentativas por GET (1 inicial + 1 repetição de erro transitório). */
    private const val MAX_ATTEMPTS = 2

    /** Espera entre a tentativa e a repetição (ms). */
    private const val RETRY_DELAY_MS = 1000L

    /** Códigos HTTP que valem uma repetição. */
    private val TRANSIENT_HTTP_CODES = listOf(429, 500, 502, 503, 504)

    /**
     * GET simples; lança Exception em HTTP de erro (a UI mostra "tentar de novo").
     * Se o servidor devolver HTML em vez de JSON, lança
     * CloudflareBlockedException (quando cheira a Cloudflare) ou
     * IllegalStateException — nunca deixa o HTML chegar ao parse
     * JSON e virar o erro cru "Unexpected JSON token at offset 0"
     * que o usuário viu na 1.0.1.
     */
    suspend fun getJson(url: String): String {
        val body = getText(
            url = url,
            extraHeaders = mapOf("Accept" to "application/json"),
        )
        if (CloudflareCookies.isHtml(body)) {
            if (CloudflareCookies.isCloudflareHtml(body)) {
                throw CloudflareBlockedException(
                    "O MangaDex bloqueou o acesso nesta rede (Cloudflare). " +
                        "Vai em Mais > Resolver Cloudflare, resolve o desafio " +
                        "e tenta de novo. Se não resultar, tenta outra rede " +
                        "(Wi-Fi ou dados móveis).",
                )
            }
            // 1.0.4: o HTML que o usuário viu na 1.0.3 (print 28/12 às
            // 19:36) caiu NESTE ramo — a deteção de Cloudflare não o
            // reconheceu, e a mensagem não trazia nenhuma instrução.
            // Qualquer HTML em vez de JSON na API é bloqueio de rede:
            // a instrução do resolvedor vai também aqui.
            throw IllegalStateException(
                "O servidor devolveu uma página HTML em vez de JSON em $url. " +
                    "Vai em Mais > Resolver Cloudflare, resolve o desafio " +
                    "e tenta de novo. Se não resultar, tenta outra rede " +
                    "(Wi-Fi ou dados móveis).",
            )
        }
        return body
    }

    /**
     * GET com cabeçalhos extra (Referer/Origin quando a fonte exige).
     * Lança Exception em HTTP de erro — nunca devolve corpo vazio disfarçado.
     * Erro transitório (429 rate limit, 5xx ou falha de rede) tem UMA
     * repetição após 1 s — a rede do telemóvel falha às vezes e não
     * vale mostrar erro por um soluço. 403 do Cloudflare e 4xx não
     * repetem: repetir não ia resolver nada.
     */
    suspend fun getText(url: String, extraHeaders: Map<String, String> = emptyMap()): String =
        withContext(Dispatchers.IO) {
            var attempt = 0
            var result: String? = null
            while (result == null) {
                try {
                    result = executeGet(url, extraHeaders)
                } catch (e: Exception) {
                    attempt++
                    if (attempt >= MAX_ATTEMPTS || !isTransientError(e)) throw e
                    delay(RETRY_DELAY_MS)
                }
            }
            result
        }

    /** Uma tentativa de GET; lança Exception em HTTP de erro. */
    private fun executeGet(url: String, extraHeaders: Map<String, String>): String {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
        // Cookie cf_clearance resolvido na WebView (1.0.3): só vai
        // para o mangadex.org — nunca para outros hosts.
        if ("mangadex.org" in url) {
            CloudflareCookies.cookieHeader
                ?.takeIf { it.isNotBlank() }
                ?.let { builder.header("Cookie", it) }
        }
        for ((name, value) in extraHeaders) {
            builder.header(name, value)
        }
        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) throw Exception("HTTP ${response.code} em $url")
            return response.body?.string().orEmpty()
        }
    }

    /** true para 429/5xx e falhas de rede (IOException) — vale repetir. */
    private fun isTransientError(e: Exception): Boolean {
        if (e is java.io.IOException) return true
        val message = e.message.orEmpty()
        return TRANSIENT_HTTP_CODES.any { code -> message.startsWith("HTTP $code ") }
    }

    /** "2026-05-25T08:30:53.861-03:00" -> millis; 0 se vazio/inválido. */
    fun parseIsoOffsetDateTime(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        )
        for (pattern in patterns) {
            try {
                val parsed = SimpleDateFormat(pattern, Locale.ENGLISH).parse(raw)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // Tenta o próximo formato.
            }
        }
        // Último recurso: só a parte "yyyy-MM-dd'T'HH:mm:ss" (hora do site, -03:00).
        return parseWpDate(raw.take(19))
    }

    /** "2025-12-24T00:00:00.000Z" -> millis (UTC); 0 se vazio/inválido. */
    fun parseIsoDate(iso: String?): Long {
        if (iso.isNullOrBlank()) return 0L
        return try {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ENGLISH).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.parse(iso)?.time ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    /** "2025-12-28 13:21:24" -> millis (lido como UTC); 0 se vazio/inválido. */
    fun parseDateTime(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        return try {
            SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ENGLISH).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }.parse(raw)?.time ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    /** "2026-02-06T00:00:00" (hora do site, -03:00) -> millis; 0 se vazio/inválido. */
    fun parseWpDate(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        return try {
            SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.ENGLISH).apply {
                timeZone = TimeZone.getTimeZone("America/Sao_Paulo")
            }.parse(raw)?.time ?: 0L
        } catch (_: Exception) {
            0L
        }
    }
}

// Tela "Resolver Cloudflare" (Otaku Translate 1.0.3): WebView do
// estilo Mihon/Komikku para resolver o desafio do Cloudflare do
// MangaDex e guardar o cookie cf_clearance.
//
// Quando o desafio aparece ("Verify you are human" / "Just a
// moment"), o usuário resolve-o tocando na caixa; o cookie fica no
// CookieManager da WebView e esta tela guarda-o no DataStore e em
// memória — o ApiClient passa a enviá-lo nos pedidos ao
// mangadex.org. Sem cookie, a API continua a devolver a página do
// desafio em vez de JSON.
//
// Limites honestos: o cookie expira (horas/dias) e o desafio pode
// voltar; se o desafio for um captcha que a WebView não resolve, só
// resta trocar de rede. Nada disto é um proxy — o pedido continua
// a ir direto ao api.mangadex.org.
package com.multifontes.leitor.tradutor.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.multifontes.leitor.tradutor.data.api.ApiClient
import com.multifontes.leitor.tradutor.data.cloudflare.CloudflareCookies
import com.multifontes.leitor.tradutor.data.cloudflare.CloudflareStore
import kotlinx.coroutines.launch

@Composable
fun CloudflareScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("A carregar o MangaDex…") }
    var solved by remember { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember { mutableStateOf("https://mangadex.org") }

    fun checkCookies() {
        val cookie = runCatching {
            CookieManager.getInstance().getCookie("https://mangadex.org")
        }.getOrNull()
        val token = CloudflareCookies.extractCfClearance(cookie)
        if (token != null && !cookie.isNullOrBlank()) {
            CloudflareCookies.cookieHeader = cookie
            scope.launch {
                runCatching { CloudflareStore(context).save(cookie) }
                solved = true
                status = "Resolvido! O cookie foi guardado. Volta e tenta de novo " +
                    "a busca ou os Populares."
            }
        } else {
            status = "Ainda sem o cookie. Se aparecer um desafio, resolve-o " +
                "na página; senão toca em \"Abrir a API\"."
        }
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 16.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
            }
            Text(
                text = "Resolver Cloudflare",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        Text(
            text = "O MangaDex bloqueou o acesso nesta rede e devolve a " +
                "página do desafio em vez dos mangás. Resolve o desafio " +
                "em baixo e o app guarda o acesso.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        Text(
            text = status,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (solved) FontWeight.Bold else FontWeight.Normal,
            color = if (solved) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )
        AndroidView(
            factory = { ctx ->
                WebView(ctx).apply {
                    @SuppressLint("SetJavaScriptEnabled")
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.userAgentString = ApiClient.USER_AGENT
                    CookieManager.getInstance().setAcceptCookie(true)
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String) {
                            checkCookies()
                        }
                    }
                    loadUrl(currentUrl)
                    webView = this
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
        ) {
            OutlinedButton(onClick = { checkCookies() }) {
                Text(text = "Verificar")
            }
            Spacer(modifier = Modifier.width(8.dp))
            OutlinedButton(
                onClick = {
                    currentUrl = "https://api.mangadex.org/manga?limit=1"
                    webView?.loadUrl(currentUrl)
                    status = "A abrir a API do MangaDex…"
                },
            ) {
                Text(text = "Abrir a API")
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = onBack,
                enabled = solved,
                modifier = Modifier.weight(1f),
            ) {
                Text(text = "Concluir")
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
    }
}

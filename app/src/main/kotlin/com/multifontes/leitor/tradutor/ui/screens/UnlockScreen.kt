// Tela de desbloqueio de capítulo em WebView (1.0.8).
//
// Algumas fontes Mihon (ex.: Comikey) bloqueiam capítulos e lançam
// "Locked chapter, unlock in WebView." — o desbloqueio (login,
// verificação, captcha) só acontece na página do capítulo, dentro
// de um navegador. Esta tela abre essa página numa WebView do app,
// como o WebViewActivity do Mihon.
//
// Os cookies da sessão ficam no CookieManager da WebView e o
// cliente OkHttp das fontes não os lê sozinho — por isso, a cada
// página carregada (e ao tocar em "Já desbloqueei"), os cookies são
// sincronizados para o CookieJar das fontes (WebViewCookieSync).
// Só depois disso é que o app tenta carregar o capítulo de novo —
// tocar em "Já desbloqueei" recarrega sozinho, sem voltar à tela
// de erro nem tocar em "Tentar de novo".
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
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.multifontes.leitor.tradutor.data.mihon.WebViewCookieSync

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun UnlockScreen(
    chapterUrl: String,
    onUnlocked: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var cookiesSynced by remember { mutableIntStateOf(0) }
    var pageTitle by remember { mutableStateOf("") }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Default.ArrowBack,
                    contentDescription = "Voltar",
                )
            }
            Icon(
                imageVector = Icons.Default.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Capítulo bloqueado",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
        }

        Text(
            text = "A fonte bloqueou este capítulo. Desbloqueia na página " +
                "abaixo (login ou verificação) e depois toca em " +
                "\"Já desbloqueei\" — o capítulo carrega sozinho.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )

        AndroidView(
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    CookieManager.getInstance().setAcceptCookie(true)
                    CookieManager.getInstance()
                        .setAcceptThirdPartyCookies(this, true)
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String) {
                            super.onPageFinished(view, url)
                            pageTitle = view.title.orEmpty()
                            cookiesSynced = WebViewCookieSync.sync(url)
                        }
                    }
                    loadUrl(chapterUrl)
                }
            },
            modifier = Modifier.weight(1f),
        )

        if (pageTitle.isNotBlank()) {
            Text(
                text = pageTitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                maxLines = 1,
            )
        }
        if (cookiesSynced > 0) {
            Text(
                text = "Sessão guardada ($cookiesSynced cookies) — toca em " +
                    "\"Já desbloqueei\".",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(onClick = onBack) {
                Text(text = "Voltar")
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = {
                    WebViewCookieSync.sync(chapterUrl)
                    onUnlocked()
                },
                modifier = Modifier.weight(1f),
            ) {
                Text(text = "Já desbloqueei — carregar capítulo")
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
    }
}

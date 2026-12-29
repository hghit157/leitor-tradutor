// Capítulo bloqueado numa fonte Mihon (1.0.8).
//
// Ex.: o Comikey lança `IllegalStateException: Locked chapter,
// unlock in WebView.` no `getPageList()` quando o capítulo exige
// desbloqueio (login/verificação no site). Não é erro de rede nem
// de tradução: a fonte quer que o usuário desbloqueie o capítulo
// numa WebView — o app abre [chapterUrl] na tela UnlockScreen e,
// depois do desbloqueio, tenta carregar o capítulo de novo.
//
// A exceção carrega a URL do capítulo porque o `pages()` do
// adaptador é quem a conhece (via `HttpSource.getChapterUrl`);
// o ViewModel só tem de a ler, sem reconstruir nada.
package com.multifontes.leitor.tradutor.data.mihon

class LockedChapterException(val chapterUrl: String) :
    Exception("Locked chapter, unlock in WebView.")

/**
 * true quando a exceção (ou uma causa dela) é um capítulo
 * bloqueado: a própria exceção tipada, ou a mensagem que as
 * fontes lançam ("Locked chapter, unlock in WebView.").
 */
fun isLockedChapterError(e: Throwable): Boolean {
    var current: Throwable? = e
    while (current != null) {
        if (current is LockedChapterException) return true
        if (current.message.orEmpty().contains("locked chapter", ignoreCase = true)) {
            return true
        }
        current = current.cause
    }
    return false
}

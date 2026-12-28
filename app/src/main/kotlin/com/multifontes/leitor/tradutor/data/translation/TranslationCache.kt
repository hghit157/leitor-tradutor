// Cache em memória das traduções de página (Otaku Translate 1.0.0).
//
// Uma página traduzida não se traduz duas vezes: voltar a uma página
// já vista (ou rodar o aparelho) lê daqui em vez de gastar OCR +
// tradução outra vez. Chave "chapterId:pageIndex" — o capítulo é o
// id do capítulo do MangaDex (ou da extensão) e o índice é a posição
// da página na lista de `chapterPages()`.
//
// LRU com máx. 20 páginas: ao passar do limite, a página menos usada
// sai. Só memória — ao fechar o app o cache some (a tradução é barata
// de refazer e o texto traduzido não se guarda em disco nesta v1).
package com.multifontes.leitor.tradutor.data.translation

/** Cache LRU em memória de [TranslationResult] por página. */
class TranslationCache(
    private val maxPages: Int = DEFAULT_MAX_PAGES,
) {

    private val lock = Any()

    private val cache = object : LinkedHashMap<String, TranslationResult>(
        DEFAULT_MAX_PAGES,
        0.75f,
        true,
    ) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, TranslationResult>,
        ): Boolean = size > maxPages
    }

    /** Chave de uma página: "chapterId:pageIndex". */
    fun key(chapterId: String, pageIndex: Int): String = "$chapterId:$pageIndex"

    /** Resultado guardado para a página, ou null. */
    fun get(chapterId: String, pageIndex: Int): TranslationResult? {
        val cacheKey = key(chapterId, pageIndex)
        synchronized(lock) {
            return cache[cacheKey]
        }
    }

    /** Guarda o resultado da tradução de uma página. */
    fun put(chapterId: String, pageIndex: Int, result: TranslationResult) {
        val cacheKey = key(chapterId, pageIndex)
        synchronized(lock) {
            cache[cacheKey] = result
        }
    }

    /** Remove a tradução guardada de uma página (ex.: tocar de novo em "Traduzir página"). */
    fun remove(chapterId: String, pageIndex: Int) {
        val cacheKey = key(chapterId, pageIndex)
        synchronized(lock) {
            cache.remove(cacheKey)
        }
    }

    /** Limpa todo o cache (ex.: ao trocar de capítulo). */
    fun clear() {
        synchronized(lock) {
            cache.clear()
        }
    }

    /** Nº de páginas guardadas neste momento. */
    fun size(): Int {
        synchronized(lock) {
            return cache.size
        }
    }

    companion object {
        /** Máx. de páginas guardadas (LRU). */
        const val DEFAULT_MAX_PAGES = 20
    }
}

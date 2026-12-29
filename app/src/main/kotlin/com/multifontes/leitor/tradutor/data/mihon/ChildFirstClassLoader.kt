// ClassLoader child-first para as extensões Mihon/Komikku.
//
// Igual ao DelegateLastClassLoader do Mihon (e ao
// ChildFirstPathClassLoader do Kototoro): as classes da extensão
// ganham às do host, EXCETO os pacotes da whitelist, que são sempre
// delegados ao pai — é assim que a extensão vê a API Tachiyomi do
// host (eu.kanade.tachiyomi.*), o OkHttp 5.4.0, o Jsoup, o
// kotlinx.serialization/coroutines e o Injekt, em vez das cópias
// que podiam vir dentro do dex dela.
//
// Sem isto, o `findClass` do filho carregava as classes da API que
// a extensão trouxesse e o cast para Source do host falhava.
package com.multifontes.leitor.tradutor.data.mihon

import dalvik.system.PathClassLoader

class ChildFirstClassLoader(
    dexPath: String,
    parent: ClassLoader,
) : PathClassLoader(dexPath, parent) {

    // synchronized(this) em vez de getClassLoadingLock(name): o
    // método existe no runtime Android, mas o android.jar do
    // compile-check não o declara. O carregamento de classes é
    // raro (uma vez por classe), por isso o lock global chega.
    override fun loadClass(name: String, resolve: Boolean): Class<*> {
        synchronized(this) {
            var clazz = findLoadedClass(name)
            if (clazz == null) {
                val parentFirst = PARENT_FIRST_PACKAGES.any { name.startsWith(it) }
                if (!parentFirst) {
                    clazz = runCatching { findClass(name) }.getOrNull()
                }
                if (clazz == null) {
                    clazz = super.loadClass(name, resolve)
                }
            }
            if (resolve) resolveClass(clazz)
            return clazz
        }
    }

    companion object {
        /**
         * Pacotes sempre delegados ao pai (o host). A lista segue a
         // do Kototoro, mais o que o keiyoushi precisa: o zstd
         * (com.squareup.zstd.okio, usado pelo cache de filtros do
         * KeiSource) e o brotli (org.brotli, usado pelo
         * okhttp-brotli).
         *
         * Delegar o pacote NÃO basta: a classe tem de existir no
         * APK do host. O registo das libs que o host fornece às
         * extensões está em STATUS.md (secção 1.0.6) — se uma fonte
         * falhar com NoClassDefFoundError, é lá que se vê o que
         * falta juntar a app/build.gradle.kts.
         */
        val PARENT_FIRST_PACKAGES: List<String> = listOf(
            "java.",
            "javax.",
            "jdk.",
            "sun.",
            "com.sun.",
            "kotlin.",
            "kotlinx.",
            "android.",
            "androidx.",
            "com.google.android.",
            "org.json.",
            "org.jsoup.",
            "okhttp3.",
            "okio.",
            "rx.",
            "io.reactivex.",
            "eu.kanade.tachiyomi.",
            "uy.kohesive.injekt.",
            "com.squareup.zstd.",
            "org.brotli.",
            "com.google.gson.",
        )
    }
}

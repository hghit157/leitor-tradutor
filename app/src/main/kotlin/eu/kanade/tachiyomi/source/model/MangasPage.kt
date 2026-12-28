// Implementação HOST da API Tachiyomi (extensions-lib 1.6/1.7).
// Ver o comentário no topo de SManga.kt para o contrato.
package eu.kanade.tachiyomi.source.model

@Suppress("Unused")
class MangasPage(val mangas: List<SManga>, val hasNextPage: Boolean)

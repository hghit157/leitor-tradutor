// Implementação HOST da API Tachiyomi (extensions-lib 1.6/1.7).
// Ver o comentário no topo de SManga.kt para o contrato.
// Cópia fiel do stub.
package eu.kanade.tachiyomi.source

/**
 * A factory for creating sources at runtime.
 */
@Suppress("Unused")
interface SourceFactory {
    /**
     * Create a new copy of the sources
     * @return The created sources
     */
    fun createSources(): List<Source>
}

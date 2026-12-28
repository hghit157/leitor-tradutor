// Implementação HOST da API Tachiyomi (extensions-lib 1.6/1.7).
// Ver o comentário no topo de SManga.kt para o contrato.
// Cópia fiel do stub: classe pura, sem dependência do host.
package eu.kanade.tachiyomi.source.model

@Suppress("Unused", "JavaDefaultMethodsNotOverriddenByDelegation")
data class FilterList(val list: List<Filter<*>>) : List<Filter<*>> by list {

    constructor(vararg fs: Filter<*>) : this(if (fs.isNotEmpty()) fs.asList() else emptyList())
}

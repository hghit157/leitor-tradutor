// Normalização dos ids de obra entre o backup .tachibk e as APIs.
//
// LEGADO na 1.0.0: a importação de backup foi removida e nenhuma fonte
// atual usa isto (legado: o MangaDex usava o id da API tal como vem da lista; a
// extensão usa "<extensão>::<remoto>"). Mantido só para favoritos
// antigos guardados com o caminho do site — a normalização acontece só
// no momento da chamada à API, para não duplicar favoritos nem precisar
// de migração de banco. Formatos confirmados no código do teste:
//   MangaFlix:  /br/manga/<hex 24>   -> <hex>
//   Manhastro:  /manga/<num>         -> <num>
//   AnimeFire:  o id opaco já é o id da API (não se toca).
package com.multifontes.leitor.tradutor.data.api

import com.multifontes.leitor.tradutor.model.SourceId
import com.multifontes.leitor.tradutor.model.Work

object WorkIdNormalizer {

    /**
     * Id da API a partir do id guardado (id nu ou caminho/URL do site).
     * Quando o formato não é reconhecido, devolve o valor como está —
     * nunca inventa um id.
     */
    fun normalizeId(source: SourceId, rawId: String): String {
        val raw = rawId.trim()
        if (raw.isEmpty()) return raw
        val path = pathOf(raw)
        if (path.isEmpty()) return raw
        return when (source) {
            // MangaDex: o id já é o id da API (UUID), não se toca.
            SourceId.MANGADEX -> raw
            // /br/manga/<hex> — o último segmento já é o id da API.
            SourceId.MANGAFLIX -> lastSegment(path)
            // /manga/<num> — só vale quando o segmento é numérico.
            SourceId.MANHASTRO -> lastSegment(path).takeIf { it.all(Char::isDigit) } ?: raw
            // AnimeFire: o id opaco já é o id da API.
            SourceId.ANIMEFIRE -> raw
            // Extensão v1: o id já é "<extensão>::<remoto>", não se toca.
            SourceId.EXTENSION -> raw
        }
    }

    /** Work com o id normalizado para a API; detailUrl e o resto intactos. */
    fun normalizeWork(work: Work): Work {
        val normalized = normalizeId(work.source, work.id)
        return if (normalized == work.id) work else work.copy(id = normalized)
    }

    /** URL completa -> caminho (sem query/fragmento nem "/" final); caminho nu passa como está. */
    private fun pathOf(raw: String): String {
        var path = raw
        val schemeIdx = path.indexOf("://")
        if (schemeIdx >= 0) {
            val afterHost = path.substring(schemeIdx + 3).substringAfter("/", "")
            if (afterHost.isEmpty()) return ""
            path = "/$afterHost"
        }
        return path.substringBefore("?").substringBefore("#").trimEnd('/')
    }

    private fun lastSegment(path: String): String =
        path.substringAfterLast("/")
}

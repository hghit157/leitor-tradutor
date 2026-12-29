// Modelos da camada de dados do "Otaku Translate" 1.0.0.
// Contratos partilhados pelas telas, pelo repositório e pela biblioteca.
// Fontes: MANGADEX é legado (removido na 1.0.5, mantido para
// favoritos antigos) — mais EXTENSION (v1), para as fontes
// de extensão. MANGAFLIX/MANHASTRO/ANIMEFIRE ficam no enum só para não
// partir chaves antigas guardadas no banco ("FONTE:id"); não são usados.
// Nada de conteúdo +18.
package com.multifontes.leitor.tradutor.model

/** Fonte de uma obra. O nome é a chave guardada no banco ("FONTE:id"). */
enum class SourceId {
    MANGADEX,
    MANGAFLIX,
    MANHASTRO,
    ANIMEFIRE,
    /**
     * Fonte de extensão v1: o id da obra é composto
     * "<id da extensão>::<id remoto>" — ver GenericApiSource.
     */
    EXTENSION;

    companion object {
        /** Converte o nome guardado; cai para MANGADEX se for inválido. */
        fun fromName(name: String): SourceId =
            runCatching { valueOf(name) }.getOrDefault(MANGADEX)
    }
}

/** Obra (mangá, manhwa ou anime) listada ou detalhada. */
data class Work(
    val id: String,
    val source: SourceId,
    val title: String,
    val coverUrl: String?,
    val description: String,
    val genres: List<String>,
    val status: String,
    val detailUrl: String,
    val extraInfo: String,
    /** Total de capítulos conhecido (0 = desconhecido). Vem do backup na importação ou da lista buscada. */
    val totalChapters: Int = 0,
    /** Nota da obra quando a fonte a devolve (ex. AnimeFire); null quando não há. */
    val rating: Float? = null,
    /**
     * Obra adulta (+18). 1.0.5: sem filtro — o campo fica só
     * como informação; nenhuma fonte o preenche de momento.
     * já filtra na API (só safe/suggestive) e fica sempre false. O
     * repositório filtra tudo o que tem isto a true — nada de +18 no
     * app, sem exceções.
     */
    val isAdult: Boolean = false,
)

/** Capítulo de mangá/manhwa. */
data class Chapter(
    val id: String,
    val workId: String,
    val source: SourceId,
    val number: Float,
    val name: String,
    val dateMillis: Long,
)

/**
 * Capítulo de novel (só texto, sem imagens). O texto vinha de
 * `ManhastroApi.textContent()` (fonte legada, removida na 1.0.0); o
 * `Chapter` continua igual para todos os capítulos. Mantido para a UI
 * que o referencia; nenhuma fonte atual da v1 o produz.
 */
data class TextChapter(
    val chapter: Chapter,
    val content: String,
)

/** Episódio de anime. Mantido para a UI (player legado); nenhuma fonte da v1 o produz. */
data class Episode(
    val id: String,
    val workId: String,
    val number: Float,
    val name: String,
    val dateMillis: Long,
    val pageUrl: String,
    /** URL da página do player (embed) quando a fonte a devolve; null nas fontes sem embed. */
    val embedUrl: String? = null,
    /** Id opaco do episódio para a API de playback (AnimeFire: GET /episode/{playbackRef}); null nas fontes sem playback por API. */
    val playbackRef: String? = null,
)

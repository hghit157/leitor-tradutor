// Entidades Room da biblioteca local do "Otaku Translate" 1.0.0.
// Favoritos, progresso e histórico — só o que a UI da v1 usa.
// Sem downloads offline nesta v1 (a entidade DownloadedChapter foi
// removida com o DownloadManager).
package com.multifontes.leitor.tradutor.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Obra marcada como favorita.
 * A chave primária é o workKey: "${source.name}:${work.id}"
 * (ex.: "MANGADEX:6513a5c4...").
 */
@Entity(tableName = "favorites")
data class FavoriteEntity(
    @PrimaryKey val workKey: String,
    val title: String,
    val coverUrl: String?,
    /** Nome da fonte (SourceId.name): "MANGADEX" ou "EXTENSION". */
    val source: String,
    /** true quando a obra é anime — sempre false na v1 (sem anime). */
    val isAnime: Boolean,
    /** Momento em que a obra foi favoritada, em milissegundos desde a época Unix. */
    val addedAt: Long,
    /** Total de capítulos conhecido (0 = desconhecido). */
    val totalChapters: Int = 0
)

/** Posição de leitura de uma obra: último capítulo lido. */
@Entity(tableName = "progress")
data class ProgressEntity(
    @PrimaryKey val workKey: String,
    /** Número do último capítulo lido (0 = nunca lido). */
    val lastRead: Float = 0f,
    /** Última atualização, em milissegundos desde a época Unix. */
    val updatedAt: Long
)

/** Último capítulo aberto de uma obra, para o histórico de leitura. */
@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey val workKey: String,
    val chapterNumber: Float,
    val chapterTitle: String,
    /** Momento em que o capítulo foi aberto, em milissegundos desde a época Unix. */
    val openedAt: Long
)

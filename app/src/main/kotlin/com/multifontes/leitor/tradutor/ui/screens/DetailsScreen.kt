// Detalhes da obra no Otaku Translate: capa, título, sinopse,
// géneros, estado, botão de favoritar e lista de capítulos em
// inglês, por número, com botão "Ler". Sem tracker, sem download,
// sem anime.
package com.multifontes.leitor.tradutor.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil.compose.AsyncImage
import com.multifontes.leitor.tradutor.data.repo.LibraryRepository
import com.multifontes.leitor.tradutor.model.Chapter
import com.multifontes.leitor.tradutor.model.Work
import com.multifontes.leitor.tradutor.ui.components.EmptyState
import com.multifontes.leitor.tradutor.ui.components.ErrorState
import com.multifontes.leitor.tradutor.ui.components.LoadingState
import com.multifontes.leitor.tradutor.ui.components.formatChapterNumber
import com.multifontes.leitor.tradutor.ui.components.sourceLabel
import com.multifontes.leitor.tradutor.ui.viewmodel.DetailsState
import com.multifontes.leitor.tradutor.ui.viewmodel.DetailsViewModel

@Composable
fun DetailsScreen(
    workKey: String,
    repository: LibraryRepository,
    onBack: () -> Unit,
    onChapterClick: (String, Chapter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val factory = viewModelFactory {
        initializer { DetailsViewModel(repository) }
    }
    val viewModel: DetailsViewModel = viewModel(factory = factory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()

    LaunchedEffect(workKey) {
        viewModel.load(workKey)
    }

    val currentState = state
    when (currentState) {
        is DetailsState.Loading -> LoadingState(modifier = modifier)
        is DetailsState.Error -> ErrorState(
            message = "Não foi possível carregar os detalhes: ${currentState.message}",
            onRetry = { viewModel.load(workKey) },
            modifier = modifier.padding(16.dp),
        )
        is DetailsState.Blocked -> Column(
            modifier = modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = "Conteúdo bloqueado.",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Esta obra não está disponível neste app.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.padding(top = 16.dp),
            ) {
                Text(text = "Voltar")
            }
        }
        is DetailsState.Manga -> {
            val openChapter: (Chapter) -> Unit = { chapter ->
                onChapterClick(workKey, chapter)
            }
            DetailsContent(
                work = currentState.work,
                chapters = currentState.chapters,
                isFavorite = isFavorite,
                progress = progress,
                onToggleFavorite = { viewModel.toggleFavorite() },
                onNextUnread = {
                    val next = viewModel.nextUnreadChapter()
                    if (next != null) openChapter(next)
                },
                onChapterClick = openChapter,
                onBack = onBack,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun DetailsContent(
    work: Work,
    chapters: List<Chapter>,
    isFavorite: Boolean,
    progress: Float?,
    onToggleFavorite: () -> Unit,
    onNextUnread: () -> Unit,
    onChapterClick: (Chapter) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        item(key = "header") {
            Row(verticalAlignment = Alignment.Top) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = "Voltar",
                    )
                }
                AsyncImage(
                    model = work.coverUrl,
                    contentDescription = work.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(120.dp)
                        .height(170.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
                Column(modifier = Modifier.padding(start = 16.dp)) {
                    Text(
                        text = work.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = sourceLabel(work.source),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    if (work.status.isNotBlank()) {
                        Text(
                            text = work.status,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    Text(
                        text = "${chapters.size} capítulos",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    val lastRead = progress ?: 0f
                    if (lastRead > 0f) {
                        Text(
                            text = "Último lido: ${formatChapterNumber(lastRead)}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
        item(key = "actions") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Button(
                    onClick = onToggleFavorite,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = null,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(text = if (isFavorite) "Favoritado" else "Favoritar")
                }
                OutlinedButton(
                    onClick = onNextUnread,
                    enabled = chapters.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(text = "Continuar a ler")
                }
            }
        }
        if (work.description.isNotBlank()) {
            item(key = "synopsis") {
                Text(
                    text = work.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        if (work.genres.isNotEmpty()) {
            item(key = "genres") {
                Text(
                    text = work.genres.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        item(key = "chapters-title") {
            Text(
                text = "Capítulos",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        if (chapters.isEmpty()) {
            item(key = "chapters-empty") {
                EmptyState(message = "Nenhum capítulo encontrado.")
            }
        } else {
            // Mais recentes primeiro; o título do capítulo vem da
            // fonte em inglês (MangaDex) — é o texto a traduzir.
            items(chapters.sortedByDescending { it.number }, key = { it.id }) { chapter ->
                ChapterRow(
                    chapter = chapter,
                    isRead = (progress ?: 0f) >= chapter.number,
                    onClick = { onChapterClick(chapter) },
                )
            }
        }
    }
}

@Composable
private fun ChapterRow(
    chapter: Chapter,
    isRead: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (chapter.name.isNotBlank()) {
                    "${formatChapterNumber(chapter.number)} — ${chapter.name}"
                } else {
                    "Capítulo ${formatChapterNumber(chapter.number).removePrefix("Cap. ")}"
                },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (isRead) FontWeight.Normal else FontWeight.SemiBold,
                color = if (isRead) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        OutlinedButton(onClick = onClick) {
            Text(text = "Ler")
        }
    }
}

// Histórico do Otaku Translate: capítulos abertos, do mais recente
// ao mais antigo, com obra, capítulo e data. Tocar abre os detalhes;
// o botão "Ler" resolve o id do capítulo pelo número e reabre-o
// direto no leitor (sem correspondência, abre os detalhes).
package com.multifontes.leitor.tradutor.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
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
import com.multifontes.leitor.tradutor.ui.components.EmptyState
import com.multifontes.leitor.tradutor.ui.components.LoadingState
import com.multifontes.leitor.tradutor.ui.components.formatChapterNumber
import com.multifontes.leitor.tradutor.ui.components.sourceLabel
import com.multifontes.leitor.tradutor.ui.viewmodel.HistoryItem
import com.multifontes.leitor.tradutor.ui.viewmodel.HistoryViewModel
import com.multifontes.leitor.tradutor.ui.viewmodel.parseWorkKey
import com.multifontes.leitor.tradutor.ui.viewmodel.placeholderWork
import kotlinx.coroutines.launch

@Composable
fun HistoryScreen(
    repository: LibraryRepository,
    onWorkClick: (String) -> Unit,
    onChapterClick: (String, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val factory = viewModelFactory {
        initializer { HistoryViewModel(repository) }
    }
    val viewModel: HistoryViewModel = viewModel(factory = factory)
    val items by viewModel.items.collectAsStateWithLifecycle()
    val loading by viewModel.loading.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    Column(modifier = modifier.fillMaxSize()) {
        Text(
            text = "Histórico",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp),
        )
        if (loading) {
            LoadingState()
        } else if (items.isEmpty()) {
            EmptyState(message = "Ainda não leste nada.\nAbre um capítulo e ele aparece aqui.")
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(items, key = { it.workKey }) { item ->
                    HistoryCard(
                        item = item,
                        onWorkClick = { onWorkClick(item.workKey) },
                        onReadClick = {
                            scope.launch {
                                val chapterId = runCatching {
                                    val (source, id) = parseWorkKey(item.workKey)
                                    val (_, chapters) = repository.mangaDetails(
                                        placeholderWork(source, id),
                                    )
                                    chapters.firstOrNull { it.number == item.chapterNumber }?.id
                                }.getOrNull()
                                if (chapterId != null) {
                                    onChapterClick(item.workKey, chapterId)
                                } else {
                                    onWorkClick(item.workKey)
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryCard(
    item: HistoryItem,
    onWorkClick: () -> Unit,
    onReadClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onWorkClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AsyncImage(
            model = item.coverUrl,
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .width(56.dp)
                .height(78.dp)
                .clip(RoundedCornerShape(8.dp)),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = if (item.chapterTitle.isNotBlank()) {
                    "${formatChapterNumber(item.chapterNumber)} — ${item.chapterTitle}"
                } else {
                    formatChapterNumber(item.chapterNumber)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${sourceLabel(item.source)} · ${item.dateText}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedButton(onClick = onReadClick) {
            Text(text = "Ler")
        }
    }
}

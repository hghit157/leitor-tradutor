// Atualizações do Otaku Translate: últimos lançamentos das fontes
// de mangá ativas (lista do repositório), cartão com capa, título e
// informação da obra. Sem "N novos" nesta v1.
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.multifontes.leitor.tradutor.model.Work
import com.multifontes.leitor.tradutor.ui.components.EmptyState
import com.multifontes.leitor.tradutor.ui.components.ErrorState
import com.multifontes.leitor.tradutor.ui.components.LoadingState
import com.multifontes.leitor.tradutor.ui.components.sourceLabel
import com.multifontes.leitor.tradutor.ui.viewmodel.ListState
import com.multifontes.leitor.tradutor.ui.viewmodel.UpdatesViewModel

@Composable
fun UpdatesScreen(
    repository: LibraryRepository,
    onWorkClick: (Work) -> Unit,
    modifier: Modifier = Modifier,
) {
    val factory = viewModelFactory {
        initializer { UpdatesViewModel(repository) }
    }
    val viewModel: UpdatesViewModel = viewModel(factory = factory)
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(modifier = modifier.fillMaxSize()) {
        Text(
            text = "Atualizações",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp),
        )
        val currentState = state
        when (currentState) {
            is ListState.Loading -> LoadingState()
            is ListState.Error -> ErrorState(
                message = "Não foi possível carregar as atualizações: ${currentState.message}",
                onRetry = { viewModel.load() },
                modifier = Modifier.padding(16.dp),
            )
            is ListState.Data -> {
                if (currentState.items.isEmpty()) {
                    EmptyState(message = "Nenhum lançamento recente.")
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(currentState.items, key = { LibraryRepository.workKey(it) }) { work ->
                            UpdateCard(work = work, onClick = { onWorkClick(work) })
                        }
                    }
                }
            }
        }
    }
}

/** Cartão de lançamento: capa + título + selo da fonte + info da obra. */
@Composable
private fun UpdateCard(
    work: Work,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AsyncImage(
            model = work.coverUrl,
            contentDescription = work.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .width(64.dp)
                .height(90.dp)
                .clip(RoundedCornerShape(8.dp)),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = work.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val info = work.extraInfo.trim()
            if (info.isNotEmpty()) {
                Text(
                    text = info,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = sourceLabel(work.source),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

// Explorar do Otaku Translate: busca por texto em todas as fontes
// de mangá ativas + populares, com selo da fonte no cartão.
//
// 1.0.5: só extensões — sem fonte embutida. Sem extensão ativa,
// os populares e a busca vêm vazios e a tela mostra o estado vazio
// a pedir para instalar uma extensão (ver noActiveSources).
package com.multifontes.leitor.tradutor.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.multifontes.leitor.tradutor.data.extensions.ExtensionRegistry
import com.multifontes.leitor.tradutor.data.repo.LibraryRepository
import com.multifontes.leitor.tradutor.model.Work
import com.multifontes.leitor.tradutor.ui.components.EmptyState
import com.multifontes.leitor.tradutor.ui.components.ErrorState
import com.multifontes.leitor.tradutor.ui.components.LoadingState
import com.multifontes.leitor.tradutor.ui.components.SectionTitle
import com.multifontes.leitor.tradutor.ui.components.WorkCard
import com.multifontes.leitor.tradutor.ui.viewmodel.ExploreViewModel
import com.multifontes.leitor.tradutor.ui.viewmodel.ListState

@Composable
fun ExploreScreen(
    repository: LibraryRepository,
    onWorkClick: (Work) -> Unit,
    modifier: Modifier = Modifier,
) {
    val factory = viewModelFactory {
        initializer { ExploreViewModel(repository) }
    }
    val viewModel: ExploreViewModel = viewModel(factory = factory)
    val query by viewModel.query.collectAsStateWithLifecycle()
    val popular by viewModel.popular.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()

    Column(modifier = modifier.fillMaxSize()) {
        Text(
            text = "Explorar",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp),
        )
        OutlinedTextField(
            value = query,
            onValueChange = { viewModel.setQuery(it) },
            label = { Text(text = "Buscar mangá…") },
            leadingIcon = {
                Icon(imageVector = Icons.Default.Search, contentDescription = null)
            },
            trailingIcon = {
                if (query.isNotBlank()) {
                    IconButton(onClick = { viewModel.setQuery("") }) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Limpar busca")
                    }
                }
            },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        )
        if (query.isBlank()) {
            SectionTitle(
                text = "Populares",
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
            )
            val currentPopular = popular
            when (currentPopular) {
                is ListState.Loading -> LoadingState()
                is ListState.Error -> ErrorState(
                    message = "Não foi possível carregar os populares: ${currentPopular.message}",
                    onRetry = { viewModel.loadPopular() },
                    modifier = Modifier.padding(16.dp),
                )
                is ListState.Data -> {
                    if (currentPopular.items.isEmpty()) {
                        EmptyState(message = noSourcesMessage())
                    } else {
                        WorkGrid(
                            works = currentPopular.items,
                            onWorkClick = onWorkClick,
                        )
                    }
                }
            }
        } else {
            val currentResults = results
            when (currentResults) {
                is ListState.Loading -> LoadingState()
                is ListState.Error -> ErrorState(
                    message = "A busca falhou: ${currentResults.message}",
                    onRetry = { viewModel.search(query) },
                    modifier = Modifier.padding(16.dp),
                )
                is ListState.Data -> {
                    if (currentResults.items.isEmpty()) {
                        EmptyState(
                            message = if (ExtensionRegistry.activeMangaSources().isEmpty()) {
                                noSourcesMessage()
                            } else {
                                "Nada encontrado para \"$query\"."
                            },
                        )
                    } else {
                        WorkGrid(
                            works = currentResults.items,
                            onWorkClick = onWorkClick,
                        )
                    }
                }
            }
        }
    }
}

/** Mensagem do estado vazio: sem fontes ou sem resultados. */
private fun noSourcesMessage(): String =
    if (ExtensionRegistry.activeMangaSources().isEmpty()) {
        "Nenhuma fonte ativa — instala uma extensão em Mais > Extensões."
    } else {
        "Nada popular por aqui."
    }

@Composable
private fun WorkGrid(
    works: List<Work>,
    onWorkClick: (Work) -> Unit,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 140.dp),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(works, key = { LibraryRepository.workKey(it) }) { work ->
            WorkCard(
                work = work,
                onClick = { onWorkClick(work) },
                showSourceSeal = true,
            )
        }
    }
}

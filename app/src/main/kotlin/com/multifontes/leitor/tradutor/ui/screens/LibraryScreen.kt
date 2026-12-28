// Biblioteca do Otaku Translate: grade de capas dos favoritos
// (só mangá — a v1 não tem anime), com o último capítulo lido.
// Sem "N novos" nem "Atualizar tudo" nesta v1.
package com.multifontes.leitor.tradutor.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil.compose.AsyncImage
import com.multifontes.leitor.tradutor.data.repo.LibraryRepository
import com.multifontes.leitor.tradutor.db.FavoriteEntity
import com.multifontes.leitor.tradutor.ui.components.formatChapterNumber
import com.multifontes.leitor.tradutor.ui.viewmodel.LibraryViewModel

@Composable
fun LibraryScreen(
    repository: LibraryRepository,
    onWorkClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val factory = viewModelFactory {
        initializer { LibraryViewModel(repository) }
    }
    val viewModel: LibraryViewModel = viewModel(factory = factory)
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val progressByWork by viewModel.progressByWork.collectAsStateWithLifecycle()

    // A v1 só lê mangá: favoritos antigos de anime (da cópia do
    // teste) ficam fora da grade — os detalhes deles nem abririam.
    val mangaFavorites = favorites.filter { !it.isAnime }

    Column(modifier = modifier.fillMaxSize()) {
        Text(
            text = "Biblioteca",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 16.dp, top = 16.dp),
        )
        Text(
            text = "${mangaFavorites.size} obras",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, bottom = 12.dp),
        )
        if (mangaFavorites.isEmpty()) {
            Text(
                text = "Ainda não tens obras na biblioteca.\n\n" +
                    "Vai a Explorar, abre uma obra e toca em " +
                    "\"Favoritar\" — ela aparece aqui.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(mangaFavorites, key = { it.workKey }) { favorite ->
                    LibraryCard(
                        favorite = favorite,
                        progress = progressByWork[favorite.workKey],
                        onClick = { onWorkClick(favorite.workKey) },
                    )
                }
            }
        }
    }
}

@Composable
private fun LibraryCard(
    favorite: FavoriteEntity,
    progress: Float?,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Box {
            AsyncImage(
                model = favorite.coverUrl,
                contentDescription = favorite.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
                    .clip(RoundedCornerShape(12.dp)),
            )
        }
        Text(
            text = favorite.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp),
        )
        val lastRead = progress ?: 0f
        if (lastRead > 0f) {
            Text(
                text = formatChapterNumber(lastRead),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val total = favorite.totalChapters
            if (total > 0) {
                LinearProgressIndicator(
                    progress = { (lastRead / total).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                )
            }
        }
    }
}

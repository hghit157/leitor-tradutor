// "Mais" do Otaku Translate: menu — Extensões, Ajustes e Sobre.
package com.multifontes.leitor.tradutor.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun MoreScreen(
    onExtensionsClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onCloudflareClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showAbout by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxSize()) {
        Text(
            text = "Mais",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 8.dp),
        )
        MoreRow(
            icon = Icons.Default.Extension,
            label = "Extensões",
            subtitle = "Fontes extra de mangá",
            onClick = onExtensionsClick,
        )
        MoreRow(
            icon = Icons.Default.Settings,
            label = "Ajustes",
            subtitle = "Tema, leitor e tradução",
            onClick = onSettingsClick,
        )
        MoreRow(
            icon = Icons.Default.Security,
            label = "Resolver Cloudflare",
            subtitle = "Quando o MangaDex bloqueia nesta rede",
            onClick = onCloudflareClick,
        )
        MoreRow(
            icon = Icons.Default.Info,
            label = "Sobre",
            subtitle = "Otaku Translate 1.0.3",
            onClick = { showAbout = true },
        )
    }

    if (showAbout) {
        AlertDialog(
            onDismissRequest = { showAbout = false },
            title = { Text(text = "Otaku Translate 1.0.3") },
            text = {
                Text(
                    text = "Leitor de mangá com tradução no aparelho: " +
                        "capítulos em inglês, traduzidos para português " +
                        "sem sair do telemóvel.\n\n" +
                        "Fonte principal: MangaDex (capítulos em inglês, " +
                        "mais à frente que as traduções em português).\n\n" +
                        "Sem anime, sem conteúdo adulto.",
                )
            },
            confirmButton = {
                TextButton(onClick = { showAbout = false }) {
                    Text(text = "Fechar")
                }
            },
        )
    }
}

@Composable
private fun MoreRow(
    icon: ImageVector,
    label: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Column(modifier = Modifier.weight(1f).padding(start = 16.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

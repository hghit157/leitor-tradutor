// Ajustes do Otaku Translate 1.0.0: tema, destaque, leitor e
// tradução no aparelho (modelo en->pt). Sem WebDAV, sem OPDS, sem
// backup — nada disso existe na v1.
package com.multifontes.leitor.tradutor.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.multifontes.leitor.tradutor.data.settings.SettingsStore
import com.multifontes.leitor.tradutor.ui.settings.Accent
import com.multifontes.leitor.tradutor.ui.settings.AppLanguage
import com.multifontes.leitor.tradutor.ui.settings.ReadingDirection
import com.multifontes.leitor.tradutor.ui.settings.ReadingLayout
import com.multifontes.leitor.tradutor.ui.settings.ThemeMode
import com.multifontes.leitor.tradutor.ui.settings.accentEnum
import com.multifontes.leitor.tradutor.ui.settings.languageEnum
import com.multifontes.leitor.tradutor.ui.settings.readingDirectionEnum
import com.multifontes.leitor.tradutor.ui.settings.readingLayoutEnum
import com.multifontes.leitor.tradutor.ui.settings.themeModeEnum
import com.multifontes.leitor.tradutor.ui.viewmodel.SettingsViewModel

@Composable
fun SettingsScreen(
    settingsStore: SettingsStore,
    onExtensionsClick: () -> Unit = {},
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val factory = viewModelFactory {
        initializer { SettingsViewModel(context.applicationContext, settingsStore) }
    }
    val viewModel: SettingsViewModel = viewModel(factory = factory)
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val translationReady by viewModel.translationReady.collectAsStateWithLifecycle()
    val downloadingModel by viewModel.downloadingModel.collectAsStateWithLifecycle()
    val translationProgress by viewModel.translationProgress.collectAsStateWithLifecycle()
    val translationError by viewModel.translationError.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item(key = "header") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 8.dp),
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Default.ArrowBack,
                        contentDescription = "Voltar",
                    )
                }
                Text(
                    text = "Ajustes",
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        }
        item(key = "theme-title") {
            SettingsSectionTitle(text = "Tema")
        }
        item(key = "theme-mode") {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                for (mode in ThemeMode.entries) {
                    val label = when (mode) {
                        ThemeMode.SYSTEM -> "Sistema"
                        ThemeMode.DARK -> "Escuro"
                        ThemeMode.LIGHT -> "Claro"
                    }
                    SettingsRadioRow(
                        label = label,
                        selected = settings.themeModeEnum == mode,
                        onClick = { viewModel.setThemeMode(mode) },
                    )
                }
            }
        }
        item(key = "pure-black") {
            SettingsSwitchRow(
                label = "Preto absoluto",
                checked = settings.pureBlack,
                onCheckedChange = { viewModel.setPureBlack(it) },
            )
        }
        item(key = "accent-title") {
            SettingsSectionTitle(text = "Cor de destaque")
        }
        item(key = "accent") {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                for (accent in Accent.entries) {
                    val label = when (accent) {
                        Accent.TEAL -> "Teal"
                        Accent.VIOLET -> "Violeta"
                        Accent.PINK -> "Rosa"
                        Accent.AMBER -> "Âmbar"
                    }
                    SettingsRadioRow(
                        label = label,
                        selected = settings.accentEnum == accent,
                        onClick = { viewModel.setAccent(accent) },
                    )
                }
            }
        }
        item(key = "language-title") {
            SettingsSectionTitle(text = "Idioma do app")
        }
        item(key = "language") {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                for (language in AppLanguage.entries) {
                    val label = when (language) {
                        AppLanguage.PT -> "Português"
                        AppLanguage.EN -> "English"
                    }
                    SettingsRadioRow(
                        label = label,
                        selected = settings.languageEnum == language,
                        onClick = { viewModel.setLanguage(language) },
                    )
                }
            }
        }
        item(key = "reader-title") {
            SettingsSectionTitle(text = "Leitor")
        }
        item(key = "reader-layout") {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                for (layout in ReadingLayout.entries) {
                    val label = when (layout) {
                        ReadingLayout.VERTICAL -> "Vertical (rolagem contínua)"
                        ReadingLayout.PAGED -> "Paginado (uma página de cada vez)"
                    }
                    SettingsRadioRow(
                        label = label,
                        selected = settings.readingLayoutEnum == layout,
                        onClick = { viewModel.setReadingLayout(layout) },
                    )
                }
                SettingsRadioRow(
                    label = "Da esquerda para a direita",
                    selected = settings.readingDirectionEnum == ReadingDirection.LTR,
                    onClick = { viewModel.setReadingDirection(ReadingDirection.LTR) },
                )
                SettingsRadioRow(
                    label = "Da direita para a esquerda",
                    selected = settings.readingDirectionEnum == ReadingDirection.RTL,
                    onClick = { viewModel.setReadingDirection(ReadingDirection.RTL) },
                )
            }
        }
        item(key = "keep-screen-on") {
            SettingsSwitchRow(
                label = "Manter a tela ligada ao ler",
                checked = settings.keepScreenOn,
                onCheckedChange = { viewModel.setKeepScreenOn(it) },
            )
        }
        item(key = "translation-title") {
            SettingsSectionTitle(text = "Tradução")
        }
        item(key = "translation") {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                val ready = translationReady
                Text(
                    text = when {
                        ready == true -> "Modelo inglês → português pronto no aparelho."
                        ready == false -> "Modelo inglês → português ainda não baixado."
                        else -> "A verificar o modelo de tradução…"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (downloadingModel) {
                    LinearProgressIndicator(
                        progress = { translationProgress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    )
                    Text(
                        text = "A baixar modelo de tradução…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                val error = translationError
                if (error != null) {
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                Button(
                    onClick = { viewModel.downloadTranslationModel() },
                    enabled = ready != true && !downloadingModel,
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    Text(text = "Baixar modelo de tradução")
                }
            }
        }
        item(key = "extensions") {
            SettingsSectionTitle(text = "Fontes")
            Text(
                text = "Extensões",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onExtensionsClick)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            )
        }
        item(key = "about") {
            SettingsSectionTitle(text = "Sobre")
            Text(
                text = "Otaku Translate 1.0.0\nTradução no aparelho (inglês → português).\nFonte principal: MangaDex.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun SettingsSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
    )
}

@Composable
private fun SettingsRadioRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

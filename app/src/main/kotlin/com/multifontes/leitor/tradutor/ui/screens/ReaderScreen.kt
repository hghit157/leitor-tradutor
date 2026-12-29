// Leitor do Otaku Translate 1.0.0: páginas com zoom por toque
// duplo, modo vertical contínuo ou paginado (dos Ajustes, com modo
// por obra), direção de leitura, prev/next capítulo dentro do
// leitor, progresso guardado no repositório e tradução IA no
// aparelho com overlay tocável.
//
// Tradução (1.0.7 — automática): ao abrir a página, o
// ReaderViewModel traduz sozinho — deteta o idioma (inglês,
// japonês, etc.) e traduz para PT-BR, sem precisar de tocar no
// botão "Traduzir página" do menu ⋮ (o botão continua lá e o
// toggle "Tradução" liga/desliga a camada). O resultado fica no
// cache em memória ("chapterId:pageIndex") e a tela desenha cada
// caixa como overlay — caixa branca com texto preto traduzido;
// tocar numa caixa mostra o original. Sem modelo baixado, baixa
// sozinho na primeira vez ("A baixar modelo de tradução…").
// O estado da tradução é POR PÁGINA: o banner "Página traduzida"
// só aparece na página que foi mesmo traduzida (na 1.0.6 era do
// capítulo todo e mentia nas páginas seguintes). Sem texto
// detetado: "Sem texto detetado nesta página". Página já em
// português: "Esta página já está em português". Sem inpainting:
// fonte estilizada e onomatopeia vão falhar — limitação conhecida
// da v1.
//
// As páginas usam AsyncImage simples (Coil 2) com o User-Agent de
// navegador do ApiClient, exatamente como no Otaku Life — sem
// `Referer` (a 1.4.3 do teste provou que o `Referer` não era o
// problema). Se uma página falhar, o erro mostra o host da URL e
// tocar tenta de novo. O zoom é o do Otaku Life: toque duplo
// alterna 1x ↔ 2x (sem pinch, sem pan quando ampliado).
//
// Novels em texto: capítulo com texto abre o leitor de texto
// (fonte, sépia, noturno) em vez do leitor de imagens.
// Tema pela capa: a barra superior usa a cor de destaque extraída
// da capa da obra.
package com.multifontes.leitor.tradutor.ui.screens

import android.content.Context
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.multifontes.leitor.tradutor.data.api.ApiClient
import com.multifontes.leitor.tradutor.data.api.MangaSource
import com.multifontes.leitor.tradutor.data.extensions.ExtensionRegistry
import com.multifontes.leitor.tradutor.data.repo.LibraryRepository
import com.multifontes.leitor.tradutor.data.settings.SettingsStore
import com.multifontes.leitor.tradutor.data.translation.TextBox
import com.multifontes.leitor.tradutor.data.translation.TranslationResult
import com.multifontes.leitor.tradutor.data.webtoon.ReaderMode
import com.multifontes.leitor.tradutor.data.webtoon.ReaderModeStore
import com.multifontes.leitor.tradutor.model.Chapter
import com.multifontes.leitor.tradutor.model.SourceId
import com.multifontes.leitor.tradutor.model.TextChapter
import com.multifontes.leitor.tradutor.ui.components.ErrorState
import com.multifontes.leitor.tradutor.ui.components.LoadingState
import com.multifontes.leitor.tradutor.ui.components.formatChapterNumber
import com.multifontes.leitor.tradutor.ui.settings.ReadingDirection
import com.multifontes.leitor.tradutor.ui.settings.ReadingLayout
import com.multifontes.leitor.tradutor.ui.settings.readingDirectionEnum
import com.multifontes.leitor.tradutor.ui.settings.readingLayoutEnum
import com.multifontes.leitor.tradutor.ui.theme.accentOnColor
import com.multifontes.leitor.tradutor.ui.theme.rememberCoverAccent
import com.multifontes.leitor.tradutor.ui.viewmodel.ReaderState
import com.multifontes.leitor.tradutor.ui.viewmodel.ReaderViewModel
import com.multifontes.leitor.tradutor.ui.viewmodel.TranslationUiState
import com.multifontes.leitor.tradutor.ui.viewmodel.parseWorkKey
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

@Composable
fun ReaderScreen(
    workKey: String,
    chapterId: String,
    repository: LibraryRepository,
    settingsStore: SettingsStore,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val appContext = LocalContext.current.applicationContext
    val factory = viewModelFactory {
        initializer { ReaderViewModel(repository, settingsStore, appContext) }
    }
    val viewModel: ReaderViewModel = viewModel(factory = factory)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    // Manter a tela ligada, se ativado nos Ajustes.
    val view = LocalView.current
    DisposableEffect(settings.keepScreenOn) {
        val window = (view.context as? android.app.Activity)?.window
        if (settings.keepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    LaunchedEffect(workKey, chapterId) {
        viewModel.load(workKey, chapterId)
    }

    // Novels em texto: se a fonte devolver texto para este capítulo,
    // o leitor de texto substitui o leitor de imagens.
    val readyChapter = (state as? ReaderState.Ready)?.chapter
    var textChapter by remember(workKey, chapterId) { mutableStateOf<TextChapter?>(null) }
    LaunchedEffect(readyChapter?.id) {
        val currentChapter = readyChapter ?: return@LaunchedEffect
        textChapter = null
        val text = runCatching {
            mangaSourceFor(workKey)?.textContent(currentChapter)
        }.getOrNull()
        if (text != null) {
            textChapter = TextChapter(currentChapter, text)
        }
    }

    val currentState = state
    when (currentState) {
        is ReaderState.Loading -> LoadingState(modifier = modifier)
        // 1.0.8 — capítulo bloqueado na fonte: abre o WebView de
        // desbloqueio em vez do erro; ao desbloquear, o capítulo
        // carrega sozinho (retryAfterUnlock).
        is ReaderState.Locked -> UnlockScreen(
            chapterUrl = currentState.chapterUrl,
            onUnlocked = { viewModel.retryAfterUnlock(workKey, chapterId) },
            onBack = onBack,
            modifier = modifier,
        )
        is ReaderState.Error -> ErrorState(
            message = "Não foi possível carregar o capítulo: ${currentState.message}",
            onRetry = { viewModel.load(workKey, chapterId, resetUnlockAttempt = true) },
            modifier = modifier.padding(16.dp),
        )
        is ReaderState.Ready -> {
            val text = textChapter
            if (text != null) {
                TextReader(
                    textChapter = text,
                    workTitle = currentState.work.title,
                    chapters = currentState.chapters,
                    coverUrl = currentState.work.coverUrl,
                    onChapterChange = { viewModel.openChapter(it) },
                    onBack = onBack,
                    modifier = modifier,
                )
            } else {
                ReaderContent(
                    workKey = workKey,
                    workTitle = currentState.work.title,
                    coverUrl = currentState.work.coverUrl,
                    chapters = currentState.chapters,
                    chapter = currentState.chapter,
                    pages = currentState.pages,
                    layout = settings.readingLayoutEnum,
                    direction = settings.readingDirectionEnum,
                    viewModel = viewModel,
                    onChapterChange = { viewModel.openChapter(it) },
                    onBack = onBack,
                    modifier = modifier,
                )
            }
        }
    }
}

/** Fonte de mangá da obra ("FONTE:id"); null para anime (sem leitor de texto). */
private fun mangaSourceFor(workKey: String): MangaSource? {
    val (source, id) = parseWorkKey(workKey)
    return when (source) {
        // Fontes removidas (MangaDex na 1.0.5; MANGAFLIX/MANHASTRO/
        // ANIMEFIRE na 1.0.0) — sem leitor de texto.
        SourceId.MANGADEX -> null
        SourceId.MANGAFLIX -> null
        SourceId.MANHASTRO -> null
        SourceId.ANIMEFIRE -> null
        // Obra de extensão — o id é "<extensão>::<remoto>".
        SourceId.EXTENSION -> ExtensionRegistry.sourceForExtensionId(
            id.substringBefore("::", ""),
        )
    }
}

/** Ordem dos modos no menu do leitor. */
private val READER_MODE_MENU_ORDER = listOf(
    ReaderMode.VERTICAL,
    ReaderMode.PAGED,
    ReaderMode.WEBTOON,
    ReaderMode.AUTO,
)

private fun readerModeLabel(mode: ReaderMode): String = when (mode) {
    ReaderMode.VERTICAL -> "Vertical"
    ReaderMode.PAGED -> "Paginado"
    ReaderMode.WEBTOON -> "Webtoon (tira longa)"
    ReaderMode.AUTO -> "Automático"
}

@Composable
private fun ReaderContent(
    workKey: String,
    workTitle: String,
    coverUrl: String?,
    chapters: List<Chapter>,
    chapter: Chapter,
    pages: List<String>,
    layout: ReadingLayout,
    direction: ReadingDirection,
    viewModel: ReaderViewModel,
    onChapterChange: (Chapter) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sorted = remember(chapters) { chapters.sortedBy { it.number } }
    val index = sorted.indexOfFirst { it.id == chapter.id }.coerceAtLeast(0)
    val prevChapter = sorted.getOrNull(index - 1)
    val nextChapter = sorted.getOrNull(index + 1)

    var showChapters by remember { mutableStateOf(false) }
    var pageIndex by remember(chapter.id) { mutableIntStateOf(0) }
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    // Headers das imagens das páginas (1.0.2): as fontes Mihon
    // precisam do Referer/User-Agent da fonte no Coil — sem eles,
    // os sites que exigem Referer devolvem 403 nas imagens. Nas
    // outras fontes vem vazio e fica só o UA do ApiClient.
    val pageHeaders = remember(chapter) {
        runCatching {
            ExtensionRegistry.sourceForChapter(chapter)
                ?.pageHeaders(chapter).orEmpty()
        }.getOrDefault(emptyMap())
    }

    // Tema pela capa: destaque da barra superior.
    val accent = rememberCoverAccent(coverUrl, MaterialTheme.colorScheme.primary)
    val onAccent = accentOnColor(accent)

    // Tradução IA no aparelho (vive no ViewModel, com cache).
    val translations by viewModel.translations.collectAsStateWithLifecycle()
    val translationStatus by viewModel.translationStatus.collectAsStateWithLifecycle()
    val translationVisible by viewModel.translationVisible.collectAsStateWithLifecycle()

    // Modo de leitura por obra: o fixado vence; senão, o global.
    // (A deteção automática de webtoon pela primeira página caiu
    // nesta v1 — o menu continua a permitir fixar o modo por obra.)
    val modeStore = remember(context) { ReaderModeStore(context) }
    val storedMode by modeStore.modeFlow(workKey).collectAsStateWithLifecycle(initialValue = ReaderMode.AUTO)
    val effectiveLayout: ReadingLayout = when (storedMode) {
        ReaderMode.PAGED -> ReadingLayout.PAGED
        ReaderMode.VERTICAL, ReaderMode.WEBTOON -> ReadingLayout.VERTICAL
        ReaderMode.AUTO -> layout
    }

    var showMenu by remember { mutableStateOf(false) }

    // 1.0.7 — tradução automática ao abrir a página (o ViewModel
    // traduz sozinho e o estado é por página; ver onPageShown).
    LaunchedEffect(chapter.id, pageIndex) {
        val pageUrl = pages.getOrNull(pageIndex) ?: return@LaunchedEffect
        viewModel.onPageShown(pageUrl, pageIndex)
    }

    LaunchedEffect(chapter.id) {
        pageIndex = 0
        if (pages.isNotEmpty()) pagerState.scrollToPage(0)
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Topo: voltar, título, capítulo, menu — com o destaque da capa.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(accent)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Default.ArrowBack,
                    contentDescription = "Voltar",
                    tint = onAccent,
                )
            }
            Text(
                text = workTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = onAccent,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            Text(
                text = formatChapterNumber(chapter.number),
                style = MaterialTheme.typography.bodyMedium,
                color = onAccent,
            )
            Box {
                IconButton(onClick = { showMenu = true }) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Opções do leitor",
                        tint = onAccent,
                    )
                }
                DropdownMenu(
                    expanded = showMenu,
                    onDismissRequest = { showMenu = false },
                ) {
                    val currentTranslated = translations.containsKey(pageIndex)
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if (currentTranslated) {
                                    "Traduzir página ✓"
                                } else {
                                    "Traduzir página"
                                },
                            )
                        },
                        onClick = {
                            showMenu = false
                            val pageUrl = pages.getOrNull(pageIndex) ?: return@DropdownMenuItem
                            viewModel.translatePage(pageUrl, pageIndex)
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(text = "Tradução") },
                        trailingIcon = {
                            if (translationVisible) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                )
                            }
                        },
                        onClick = {
                            showMenu = false
                            viewModel.setTranslationVisible(!translationVisible)
                        },
                    )
                    HorizontalDivider()
                    for (mode in READER_MODE_MENU_ORDER) {
                        DropdownMenuItem(
                            text = { Text(text = readerModeLabel(mode)) },
                            trailingIcon = {
                                if (mode == storedMode) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = null,
                                    )
                                }
                            },
                            onClick = {
                                showMenu = false
                                scope.launch {
                                    runCatching {
                                        if (mode == ReaderMode.AUTO) {
                                            modeStore.clearMode(workKey)
                                        } else {
                                            modeStore.setMode(workKey, mode)
                                        }
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }

        // Estado da tradução (download do modelo / a traduzir / erro).
        val translationUiState = translationStatus
        when (translationUiState) {
            TranslationUiState.Idle -> {}
            is TranslationUiState.Downloading -> TranslationStatusRow(
                text = "A baixar modelo de tradução…",
                progress = translationUiState.progress,
            )
            TranslationUiState.Translating -> TranslationStatusRow(
                text = "A traduzir a página…",
                progress = null,
            )
            is TranslationUiState.Error -> Text(
                text = translationUiState.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )
            TranslationUiState.Done -> Text(
                text = "Página traduzida — toca num balão para ver o original.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )
            TranslationUiState.NoText -> Text(
                text = "Sem texto detetado nesta página",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )
            TranslationUiState.SameLanguage -> Text(
                text = "Esta página já está em português.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        // Páginas.
        Box(modifier = Modifier.weight(1f)) {
            if (pages.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "Nenhuma página encontrada neste capítulo.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else if (effectiveLayout == ReadingLayout.PAGED) {
                PagedReader(
                    pages = pages,
                    pageHeaders = pageHeaders,
                    direction = direction,
                    pagerState = pagerState,
                    translations = translations,
                    translationVisible = translationVisible,
                    onPageChange = { pageIndex = it },
                )
            } else {
                VerticalReader(
                    pages = pages,
                    pageHeaders = pageHeaders,
                    translations = translations,
                    translationVisible = translationVisible,
                    onPageChange = { pageIndex = it },
                )
            }
        }

        // Barra inferior: lista de capítulos, progresso, prev/next.
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Capítulos",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.clickable { showChapters = !showChapters },
                )
                IconButton(onClick = { showChapters = !showChapters }) {
                    Icon(
                        imageVector = if (showChapters) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (showChapters) "Esconder capítulos" else "Mostrar capítulos",
                    )
                }
            }
            if (showChapters) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp),
                ) {
                    itemsIndexed(sorted.reversed()) { _, item ->
                        val selected = item.id == chapter.id
                        Text(
                            text = formatChapterNumber(item.number),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onChapterChange(item) }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                        )
                    }
                }
            }
            if (pages.isNotEmpty()) {
                Text(
                    text = "Página ${pageIndex + 1} de ${pages.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (effectiveLayout == ReadingLayout.PAGED) {
                    Slider(
                        value = pageIndex.toFloat(),
                        onValueChange = { value ->
                            pageIndex = value.toInt().coerceIn(0, pages.size - 1)
                            scope.launch { pagerState.scrollToPage(pageIndex) }
                        },
                        valueRange = 0f..(pages.size - 1).coerceAtLeast(1).toFloat(),
                        steps = (pages.size - 2).coerceAtLeast(0),
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { (pageIndex + 1).toFloat() / pages.size },
                        modifier = Modifier.fillMaxWidth(),
                        color = accent,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { if (prevChapter != null) onChapterChange(prevChapter) },
                    enabled = prevChapter != null,
                ) {
                    Text(text = "← Anterior")
                }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { if (nextChapter != null) onChapterChange(nextChapter) },
                    enabled = nextChapter != null,
                ) {
                    Text(
                        text = if (nextChapter != null) {
                            "Próximo: ${formatChapterNumber(nextChapter.number)}"
                        } else {
                            "Último capítulo"
                        },
                    )
                }
            }
        }
    }
}

/** Linha de estado da tradução: texto + barra (determinada no download, indeterminada a traduzir). */
@Composable
private fun TranslationStatusRow(text: String, progress: Float?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (progress == null) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            )
        } else {
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
            )
        }
    }
}

/**
 * Leitor de texto para capítulos de novel: texto rolável com tamanho
 * de fonte, modo sépia e modo noturno, e navegação prev/next igual à
 * do leitor de imagens.
 */
@Composable
private fun TextReader(
    textChapter: TextChapter,
    workTitle: String,
    chapters: List<Chapter>,
    coverUrl: String?,
    onChapterChange: (Chapter) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sorted = remember(chapters) { chapters.sortedBy { it.number } }
    val index = sorted.indexOfFirst { it.id == textChapter.chapter.id }.coerceAtLeast(0)
    val prevChapter = sorted.getOrNull(index - 1)
    val nextChapter = sorted.getOrNull(index + 1)

    var fontSizeSp by remember { mutableFloatStateOf(18f) }
    var sepia by remember { mutableStateOf(false) }
    var night by remember { mutableStateOf(false) }

    val accent = rememberCoverAccent(coverUrl, MaterialTheme.colorScheme.primary)
    val onAccent = accentOnColor(accent)
    val backgroundColor: Color
    val textColor: Color
    if (night) {
        backgroundColor = Color(0xFF000000)
        textColor = Color(0xFFE0E0E0)
    } else if (sepia) {
        backgroundColor = Color(0xFFF5E9C9)
        textColor = Color(0xFF3E2723)
    } else {
        backgroundColor = MaterialTheme.colorScheme.background
        textColor = MaterialTheme.colorScheme.onBackground
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(accent)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Default.ArrowBack,
                    contentDescription = "Voltar",
                    tint = onAccent,
                )
            }
            Text(
                text = workTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = onAccent,
                modifier = Modifier.weight(1f),
                maxLines = 1,
            )
            Text(
                text = formatChapterNumber(textChapter.chapter.number),
                style = MaterialTheme.typography.bodyMedium,
                color = onAccent,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(onClick = { fontSizeSp = (fontSizeSp - 2f).coerceAtLeast(14f) }) {
                Text(text = "A−")
            }
            Text(
                text = "${fontSizeSp.toInt()}",
                style = MaterialTheme.typography.bodyMedium,
                color = textColor,
            )
            OutlinedButton(onClick = { fontSizeSp = (fontSizeSp + 2f).coerceAtMost(26f) }) {
                Text(text = "A+")
            }
            Spacer(modifier = Modifier.weight(1f))
            OutlinedButton(onClick = {
                sepia = !sepia
                if (sepia) night = false
            }) {
                Text(text = if (sepia) "Sépia ✓" else "Sépia")
            }
            OutlinedButton(onClick = {
                night = !night
                if (night) sepia = false
            }) {
                Text(text = if (night) "Noturno ✓" else "Noturno")
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Text(
                text = textChapter.content,
                fontSize = fontSizeSp.sp,
                lineHeight = (fontSizeSp * 1.5f).sp,
                color = textColor,
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(
                onClick = { if (prevChapter != null) onChapterChange(prevChapter) },
                enabled = prevChapter != null,
            ) {
                Text(text = "← Anterior")
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(
                onClick = { if (nextChapter != null) onChapterChange(nextChapter) },
                enabled = nextChapter != null,
            ) {
                Text(
                    text = if (nextChapter != null) {
                        "Próximo: ${formatChapterNumber(nextChapter.number)}"
                    } else {
                        "Último capítulo"
                    },
                )
            }
        }
    }
}

@Composable
private fun VerticalReader(
    pages: List<String>,
    pageHeaders: Map<String, String>,
    translations: Map<Int, TranslationResult>,
    translationVisible: Boolean,
    onPageChange: (Int) -> Unit,
) {
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemIndex }.collectLatest { onPageChange(it) }
    }
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
        itemsIndexed(pages) { index, url ->
            val result = if (translationVisible) translations[index] else null
            PageImage(
                pageUrl = url,
                pageHeaders = pageHeaders,
                pageNumber = index + 1,
                contentScale = ContentScale.FillWidth,
                translationBoxes = result?.boxes,
                translationPageWidth = result?.pageWidth ?: 0,
                translationPageHeight = result?.pageHeight ?: 0,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun PagedReader(
    pages: List<String>,
    pageHeaders: Map<String, String>,
    direction: ReadingDirection,
    pagerState: androidx.compose.foundation.pager.PagerState,
    translations: Map<Int, TranslationResult>,
    translationVisible: Boolean,
    onPageChange: (Int) -> Unit,
) {
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collectLatest { onPageChange(it) }
    }
    HorizontalPager(
        state = pagerState,
        reverseLayout = direction == ReadingDirection.RTL,
        modifier = Modifier.fillMaxSize(),
    ) { page ->
        val result = if (translationVisible) translations[page] else null
        PageImage(
            pageUrl = pages[page],
            pageHeaders = pageHeaders,
            pageNumber = page + 1,
            contentScale = ContentScale.Fit,
            translationBoxes = result?.boxes,
            translationPageWidth = result?.pageWidth ?: 0,
            translationPageHeight = result?.pageHeight ?: 0,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * Pedido de imagem de página com o User-Agent de navegador do
 * [ApiClient]: as chamadas JSON das fontes já usam esse UA e passam;
 * o Coil, por omissão, pede com "okhttp/4.x". Os [pageHeaders] da
 * fonte (Mihon: Referer + UA da fonte) sobrepõem-se ao UA por
 * omissão — sem `Referer`, os sites que o exigem devolvem 403.
 */
private fun pageImageRequest(
    context: Context,
    pageUrl: String,
    pageHeaders: Map<String, String> = emptyMap(),
): ImageRequest {
    val builder = ImageRequest.Builder(context)
        .data(pageUrl)
        .setHeader("User-Agent", ApiClient.USER_AGENT)
    for ((name, value) in pageHeaders) {
        builder.setHeader(name, value)
    }
    return builder.build()
}

/**
 * Uma página do capítulo: [AsyncImage] simples (Coil 2) com zoom por
 * toque duplo (1x ↔ 2x, sem pinch). Se a imagem falhar, mostra o erro
 * no lugar da página, com o host da URL para diagnóstico — tocar
 * tenta de novo.
 *
 * Quando a página tem tradução, a imagem e o overlay partilham o
 * mesmo contentor, para o zoom por toque duplo escalar os dois
 * juntos. Sem tradução, o caminho é o simples de antes.
 */
@Composable
private fun PageImage(
    pageUrl: String,
    pageHeaders: Map<String, String>,
    pageNumber: Int,
    contentScale: ContentScale,
    translationBoxes: List<TextBox>?,
    translationPageWidth: Int,
    translationPageHeight: Int,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var zoomed by remember(pageUrl) { mutableStateOf(false) }
    var failed by remember(pageUrl) { mutableStateOf(false) }
    var retryKey by remember(pageUrl) { mutableIntStateOf(0) }
    val host = remember(pageUrl) {
        runCatching { java.net.URI(pageUrl).host }.getOrNull()
    }

    if (failed) {
        Box(
            modifier = modifier.clickable {
                failed = false
                retryKey++
            },
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Não foi possível carregar a página $pageNumber" +
                    (host?.let { " ($it)" } ?: "") +
                    " — tocar para tentar de novo",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp),
            )
        }
    } else if (translationBoxes == null) {
        // key() faz o retry recarregar de verdade: sem ele, tocar para
        // tentar de novo não mudaria nada, porque o model é a mesma URL.
        key(pageUrl, retryKey) {
            AsyncImage(
                model = pageImageRequest(context, pageUrl, pageHeaders),
                contentDescription = "Página $pageNumber",
                contentScale = contentScale,
                placeholder = ColorPainter(Color(0xFF1A1A1A)),
                error = ColorPainter(Color(0xFF1A1A1A)),
                onError = { failed = true },
                modifier = modifier
                    .graphicsLayer {
                        val scale = if (zoomed) 2f else 1f
                        scaleX = scale
                        scaleY = scale
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = { zoomed = !zoomed })
                    },
            )
        }
    } else {
        key(pageUrl, retryKey) {
            Box(
                modifier = modifier
                    .graphicsLayer {
                        val scale = if (zoomed) 2f else 1f
                        scaleX = scale
                        scaleY = scale
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(onDoubleTap = { zoomed = !zoomed })
                    },
            ) {
                val imageModifier = if (contentScale == ContentScale.FillWidth) {
                    Modifier.fillMaxWidth()
                } else {
                    Modifier.fillMaxSize()
                }
                AsyncImage(
                    model = pageImageRequest(context, pageUrl, pageHeaders),
                    contentDescription = "Página $pageNumber",
                    contentScale = contentScale,
                    placeholder = ColorPainter(Color(0xFF1A1A1A)),
                    error = ColorPainter(Color(0xFF1A1A1A)),
                    onError = { failed = true },
                    modifier = imageModifier,
                )
                TranslationOverlay(
                    boxes = translationBoxes,
                    pageWidth = translationPageWidth,
                    pageHeight = translationPageHeight,
                    contentScale = contentScale,
                    modifier = Modifier.matchParentSize(),
                )
            }
        }
    }
}

/**
 * Overlay da tradução sobre a página: cada [TextBox.rect] (0..1) vira
 * uma caixa tocável com o texto traduzido (tocar mostra o original).
 * A posição usa o retângulo onde a imagem é mesmo desenhada — com
 * FillWidth é a largura toda, com Fit é a imagem centrada (letterbox).
 */
@Composable
private fun TranslationOverlay(
    boxes: List<TextBox>,
    pageWidth: Int,
    pageHeight: Int,
    contentScale: ContentScale,
    modifier: Modifier = Modifier,
) {
    if (pageWidth <= 0 || pageHeight <= 0) return
    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        val aspect = pageWidth.toFloat() / pageHeight
        val displayWidthPx: Float
        val displayHeightPx: Float
        if (contentScale == ContentScale.FillWidth) {
            displayWidthPx = constraints.maxWidth.toFloat()
            displayHeightPx = displayWidthPx / aspect
        } else {
            val scale = minOf(
                constraints.maxWidth.toFloat() / pageWidth,
                constraints.maxHeight.toFloat() / pageHeight,
            )
            displayWidthPx = pageWidth * scale
            displayHeightPx = pageHeight * scale
        }
        Box(
            modifier = Modifier
                .size(
                    width = with(density) { displayWidthPx.toDp() },
                    height = with(density) { displayHeightPx.toDp() },
                )
                .align(Alignment.Center),
        ) {
            for (box in boxes) {
                TranslationBoxOverlay(
                    box = box,
                    displayWidthPx = displayWidthPx,
                    displayHeightPx = displayHeightPx,
                )
            }
        }
    }
}

/**
 * Uma caixa de tradução: caixa branca com texto preto traduzido por
 * cima da página; tocar mostra o original. Sem inpainting — a caixa
 * tapa o texto original por baixo, não o apaga.
 */
@Composable
private fun TranslationBoxOverlay(
    box: TextBox,
    displayWidthPx: Float,
    displayHeightPx: Float,
) {
    var showOriginal by remember(box) { mutableStateOf(false) }
    val density = LocalDensity.current
    val left = with(density) { (box.rect.left * displayWidthPx).toDp() }
    val top = with(density) { (box.rect.top * displayHeightPx).toDp() }
    val width = with(density) { (box.rect.width() * displayWidthPx).toDp() }
    val height = with(density) { (box.rect.height() * displayHeightPx).toDp() }
    Box(
        modifier = Modifier
            .offset(x = left, y = top)
            .size(width = width, height = height)
            .background(Color.White)
            .clickable { showOriginal = !showOriginal }
            .padding(2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (showOriginal) box.originalText else box.translatedText,
            color = Color.Black,
            fontSize = 11.sp,
            lineHeight = 13.sp,
            maxLines = 6,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

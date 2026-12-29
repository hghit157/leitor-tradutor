// ViewModels do Otaku Translate 1.0.0 — só mangá, sem anime, sem
// tracker, sem download, sem feed, sem estatísticas.
//
// A camada de dados é a do contrato da v1: LibraryRepository com
// favoritesFlow/isFavorite/toggleFavorite/removeFavorite/getProgress/
// updateProgress/recordHistory/historyFlow/popularManga/latestManga/
// searchManga/searchAllManga/mangaDetails/chapterPages/isAdult.
// Fontes: só extensões (1.0.5, sem embutida).
// (SourceId.EXTENSION). Nada aqui chama métodos de anime, DownloadManager,
// TrackerStore, FeedRepository, StatsRepository, MergeManager,
// MigrationManager, WebDAV ou OPDS.
//
// Tradução (ReaderViewModel): TranslationCache +
// PageBitmapLoader da camada de dados (data/translation/), par en->pt.
package com.multifontes.leitor.tradutor.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.multifontes.leitor.tradutor.data.mihon.LockedChapterException
import com.multifontes.leitor.tradutor.data.repo.LibraryRepository
import com.multifontes.leitor.tradutor.data.settings.Settings
import com.multifontes.leitor.tradutor.data.settings.SettingsStore
import com.multifontes.leitor.tradutor.data.translation.MlKitTranslator
import com.multifontes.leitor.tradutor.data.translation.ModelDownloader
import com.multifontes.leitor.tradutor.data.translation.PageBitmapLoader
import com.multifontes.leitor.tradutor.data.translation.TranslationCache
import com.multifontes.leitor.tradutor.data.translation.TranslationResult
import com.multifontes.leitor.tradutor.data.translation.UnsupportedTranslationLanguageException
import com.multifontes.leitor.tradutor.db.FavoriteEntity
import com.multifontes.leitor.tradutor.db.HistoryEntity
import com.multifontes.leitor.tradutor.model.Chapter
import com.multifontes.leitor.tradutor.model.SourceId
import com.multifontes.leitor.tradutor.model.Work
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import java.text.DateFormat
import java.util.Date

/** Estado de uma lista vinda da rede: carregar, mostrar ou erro com retry. */
sealed interface ListState<out T> {
    data object Loading : ListState<Nothing>
    data class Data<T>(val items: List<T>) : ListState<T>
    data class Error(val message: String) : ListState<Nothing>
}

/** "FONTE:id" -> (fonte, id). */
fun parseWorkKey(workKey: String): Pair<SourceId, String> {
    val idx = workKey.indexOf(':')
    if (idx < 0) return SourceId.MANGADEX to workKey
    return SourceId.fromName(workKey.substring(0, idx)) to workKey.substring(idx + 1)
}

/** Obra mínima só com fonte+id, para o repositório buscar os detalhes. */
fun placeholderWork(source: SourceId, id: String): Work = Work(
    id = id,
    source = source,
    title = "",
    coverUrl = null,
    description = "",
    genres = emptyList(),
    status = "",
    detailUrl = "",
    extraInfo = "",
)

/** Mensagem curta de erro a partir de uma exceção. */
fun errorMessage(e: Throwable): String =
    e.message?.takeIf { it.isNotBlank() } ?: "Falha ao carregar. Verifique a conexão."

/** true se a exceção (ou uma causa dela) for falha de rede. */
private fun Throwable.hasNetworkCause(): Boolean {
    var current: Throwable? = this
    while (current != null) {
        if (current is java.io.IOException) return true
        current = current.cause
    }
    return false
}

/**
 * Mensagem em português claro para um erro da tradução de página
 * (1.0.7): sem internet para baixar o modelo, idioma sem suporte
 * ou o erro original — nunca o erro cru do ML Kit.
 */
fun translationErrorMessage(e: Throwable): String = when {
    e is UnsupportedTranslationLanguageException ->
        "Idioma sem suporte para tradução no aparelho."
    e.hasNetworkCause() ->
        "Sem internet para baixar o modelo de tradução. Liga o Wi-Fi ou os dados e tenta de novo."
    else -> errorMessage(e)
}

// ---------------------------------------------------------------------------
// Biblioteca
// ---------------------------------------------------------------------------

class LibraryViewModel(private val repository: LibraryRepository) : ViewModel() {

    val favorites: StateFlow<List<FavoriteEntity>> =
        repository.favoritesFlow()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _progressByWork = MutableStateFlow<Map<String, Float>>(emptyMap())
    val progressByWork: StateFlow<Map<String, Float>> = _progressByWork.asStateFlow()

    init {
        viewModelScope.launch {
            favorites.collect { favs -> refreshProgress(favs) }
        }
    }

    fun removeFavorite(workKey: String) {
        viewModelScope.launch {
            runCatching { repository.removeFavorite(workKey) }
        }
    }

    private suspend fun refreshProgress(favs: List<FavoriteEntity>) {
        if (favs.isEmpty()) {
            _progressByWork.value = emptyMap()
            return
        }
        val map = supervisorScope {
            favs.map { fav ->
                async {
                    val progress = runCatching {
                        repository.getProgress(fav.workKey)?.lastRead
                    }.getOrNull()
                    fav.workKey to (progress ?: 0f)
                }
            }.awaitAll().toMap()
        }
        _progressByWork.value = map
    }
}

// ---------------------------------------------------------------------------
// Atualizações
// ---------------------------------------------------------------------------

class UpdatesViewModel(private val repository: LibraryRepository) : ViewModel() {

    private val _state = MutableStateFlow<ListState<Work>>(ListState.Loading)
    val state: StateFlow<ListState<Work>> = _state.asStateFlow()

    private var page = 1
    private var loadingMore = false

    init {
        load()
    }

    fun load() {
        page = 1
        viewModelScope.launch {
            _state.value = ListState.Loading
            _state.value = try {
                ListState.Data(repository.latestManga(1))
            } catch (e: Exception) {
                ListState.Error(errorMessage(e))
            }
        }
    }

    fun loadMore() {
        val currentState = _state.value
        if (currentState !is ListState.Data || loadingMore) return
        loadingMore = true
        viewModelScope.launch {
            try {
                val next = repository.latestManga(page + 1)
                if (next.isNotEmpty()) {
                    page += 1
                    _state.value = ListState.Data(currentState.items + next)
                }
            } catch (_: Exception) {
                // Falha ao carregar mais: fica a lista que já existe.
            } finally {
                loadingMore = false
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Histórico
// ---------------------------------------------------------------------------

data class HistoryItem(
    val workKey: String,
    val title: String,
    val coverUrl: String?,
    val source: SourceId,
    val chapterNumber: Float,
    val chapterTitle: String,
    val openedAt: Long,
) {
    /** Data curta ("28/12/2026") para a lista. */
    val dateText: String
        get() = DateFormat.getDateInstance(DateFormat.SHORT).format(Date(openedAt))
}

class HistoryViewModel(private val repository: LibraryRepository) : ViewModel() {

    private val _items = MutableStateFlow<List<HistoryItem>>(emptyList())
    val items: StateFlow<List<HistoryItem>> = _items.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _loading.value = true
            val entries = runCatching {
                repository.historyFlow().first()
            }.getOrDefault(emptyList())
            val favorites = runCatching {
                repository.favoritesFlow().first()
            }.getOrDefault(emptyList()).associateBy { it.workKey }
            _items.value = resolveItems(entries, favorites)
            _loading.value = false
        }
    }

    /**
     * Resolve título/capa de cada entrada: primeiro nos favoritos,
     * senão nos detalhes da obra (no máximo 30 chamadas de rede, com
     * falha ignorada — nesse caso o título é a chave da obra).
     */
    private suspend fun resolveItems(
        entries: List<HistoryEntity>,
        favorites: Map<String, FavoriteEntity>,
    ): List<HistoryItem> {
        val pending = entries.filter { it.workKey !in favorites }
        val resolved = supervisorScope {
            pending.take(30).map { entry ->
                async {
                    runCatching {
                        val (source, id) = parseWorkKey(entry.workKey)
                        val (full, _) = repository.mangaDetails(placeholderWork(source, id))
                        entry.workKey to full
                    }.getOrNull()
                }
            }.awaitAll().filterNotNull().toMap()
        }
        return entries.map { entry ->
            val (source, _) = parseWorkKey(entry.workKey)
            val favorite = favorites[entry.workKey]
            val full = resolved[entry.workKey]
            HistoryItem(
                workKey = entry.workKey,
                title = favorite?.title ?: full?.title ?: entry.workKey,
                coverUrl = favorite?.coverUrl ?: full?.coverUrl,
                source = source,
                chapterNumber = entry.chapterNumber,
                chapterTitle = entry.chapterTitle,
                openedAt = entry.openedAt,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Explorar (busca + populares)
// ---------------------------------------------------------------------------

class ExploreViewModel(private val repository: LibraryRepository) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _popular = MutableStateFlow<ListState<Work>>(ListState.Loading)
    val popular: StateFlow<ListState<Work>> = _popular.asStateFlow()

    private val _results = MutableStateFlow<ListState<Work>>(ListState.Loading)
    val results: StateFlow<ListState<Work>> = _results.asStateFlow()

    /** Busca em curso (para cancelar quando o texto muda). */
    private var searchJob: Job? = null

    init {
        loadPopular()
    }

    /**
     * Cada tecla dispara a busca com debounce de 400 ms e cancela
     * a anterior: sem isto, a busca de "o" podia terminar depois
     * da de "one" e trocar o resultado final (corrida). O retry
     * do botão usa [search], sem debounce.
     */
    fun setQuery(value: String) {
        _query.value = value
        searchJob?.cancel()
        if (value.isBlank()) {
            _results.value = ListState.Data(emptyList())
        } else {
            searchJob = viewModelScope.launch {
                delay(SEARCH_DEBOUNCE_MS)
                runSearch(value)
            }
        }
    }

    fun loadPopular() {
        viewModelScope.launch {
            _popular.value = ListState.Loading
            _popular.value = try {
                ListState.Data(repository.popularManga(1))
            } catch (e: Exception) {
                ListState.Error(errorMessage(e))
            }
        }
    }

    fun search(query: String) {
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            runSearch(query)
        }
    }

    private suspend fun runSearch(query: String) {
        _results.value = ListState.Loading
        _results.value = try {
            ListState.Data(repository.searchAllManga(query, 1))
        } catch (e: CancellationException) {
            // Cancelada por uma tecla nova: não é erro, não toca no estado.
            throw e
        } catch (e: Exception) {
            ListState.Error(errorMessage(e))
        }
    }

    companion object {
        /** Espera entre a última tecla e a busca (ms). */
        const val SEARCH_DEBOUNCE_MS = 400L
    }
}

// ---------------------------------------------------------------------------
// Detalhes (só mangá)
// ---------------------------------------------------------------------------

sealed interface DetailsState {
    data object Loading : DetailsState
    data class Manga(val work: Work, val chapters: List<Chapter>) : DetailsState
    data class Error(val message: String) : DetailsState
    /** O repositório bloqueou conteúdo adulto. */
    data object Blocked : DetailsState
}

class DetailsViewModel(private val repository: LibraryRepository) : ViewModel() {

    private val _state = MutableStateFlow<DetailsState>(DetailsState.Loading)
    val state: StateFlow<DetailsState> = _state.asStateFlow()

    private val _isFavorite = MutableStateFlow(false)
    val isFavorite: StateFlow<Boolean> = _isFavorite.asStateFlow()

    private val _progress = MutableStateFlow<Float?>(null)
    val progress: StateFlow<Float?> = _progress.asStateFlow()

    fun load(workKey: String) {
        viewModelScope.launch {
            _state.value = DetailsState.Loading
            _isFavorite.value = runCatching { repository.isFavorite(workKey) }.getOrDefault(false)
            _progress.value = runCatching { repository.getProgress(workKey)?.lastRead }.getOrNull()
            _state.value = try {
                val (source, id) = parseWorkKey(workKey)
                val (full, chapters) = repository.mangaDetails(placeholderWork(source, id))
                DetailsState.Manga(full, chapters.sortedBy { it.number })
            } catch (e: Exception) {
                if (e.message?.contains("adulto", ignoreCase = true) == true) {
                    DetailsState.Blocked
                } else {
                    DetailsState.Error(errorMessage(e))
                }
            }
        }
    }

    fun toggleFavorite() {
        val currentState = _state.value
        if (currentState !is DetailsState.Manga) return
        viewModelScope.launch {
            val nowFavorite = runCatching { repository.toggleFavorite(currentState.work) }.getOrNull()
            if (nowFavorite != null) _isFavorite.value = nowFavorite
        }
    }

    /** Próximo capítulo não lido — nunca o já lido. */
    fun nextUnreadChapter(): Chapter? {
        val currentState = _state.value
        if (currentState !is DetailsState.Manga) return null
        val last = _progress.value ?: 0f
        return currentState.chapters
            .filter { it.number > last }
            .minByOrNull { it.number }
            ?: currentState.chapters.maxByOrNull { it.number }
    }
}

// ---------------------------------------------------------------------------
// Leitor + tradução no aparelho
// ---------------------------------------------------------------------------

sealed interface ReaderState {
    data object Loading : ReaderState
    data class Ready(
        val work: Work,
        val chapters: List<Chapter>,
        val chapter: Chapter,
        val pages: List<String>,
    ) : ReaderState
    /**
     * Capítulo bloqueado na fonte (1.0.8): precisa de desbloqueio
     * em WebView antes de carregar — a tela mostra o UnlockScreen
     * com [chapterUrl] em vez do erro.
     */
    data class Locked(val chapterUrl: String) : ReaderState
    data class Error(val message: String) : ReaderState
}

/** Estado da tradução da página atual. */
sealed interface TranslationUiState {
    data object Idle : TranslationUiState
    data class Downloading(val progress: Float) : TranslationUiState
    data object Translating : TranslationUiState
    data class Error(val message: String) : TranslationUiState
    /** Tradução pronta (com texto). */
    data object Done : TranslationUiState
    /** O OCR não encontrou texto nesta página. */
    data object NoText : TranslationUiState
    /** A página já está no idioma de destino (ex.: fonte PT-BR). */
    data object SameLanguage : TranslationUiState
}

class ReaderViewModel(
    private val repository: LibraryRepository,
    private val settingsStore: SettingsStore,
    private val appContext: Context? = null,
) : ViewModel() {

    private val _state = MutableStateFlow<ReaderState>(ReaderState.Loading)
    val state: StateFlow<ReaderState> = _state.asStateFlow()

    val settings: StateFlow<Settings> = settingsStore.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Settings())

    // ---------- Tradução ----------

    /** Cache em memória, chave "chapterId:pageIndex" -> resultado. */
    private val translationCache = TranslationCache()

    /** Traduções do capítulo atual, por índice de página. */
    private val _translations = MutableStateFlow<Map<Int, TranslationResult>>(emptyMap())
    val translations: StateFlow<Map<Int, TranslationResult>> = _translations.asStateFlow()

    private val _translationStatus = MutableStateFlow<TranslationUiState>(TranslationUiState.Idle)
    val translationStatus: StateFlow<TranslationUiState> = _translationStatus.asStateFlow()

    /** Liga/desliga a camada de tradução por cima das páginas. */
    private val _translationVisible = MutableStateFlow(true)
    val translationVisible: StateFlow<Boolean> = _translationVisible.asStateFlow()

    private val modelDownloader: ModelDownloader? =
        appContext?.let { context ->
            runCatching { ModelDownloader(context) }.getOrNull()
        }
    private val translator: MlKitTranslator? =
        modelDownloader?.let { MlKitTranslator(it) }

    private val pageBitmapLoader: PageBitmapLoader? =
        appContext?.let { PageBitmapLoader(it) }

    private var currentWorkKey: String = ""
    private var currentChapterId: String = ""

    /** Páginas cuja tradução está a decorrer (evita traduzir 2x). */
    private val translatingPages = mutableSetOf<Int>()

    /** Páginas já detetadas no idioma de destino (sem overlay). */
    private val sameLanguagePages = mutableSetOf<Int>()

    /** Última página mostrada (para retomar ao religar o toggle). */
    private var lastShownPageUrl: String? = null
    private var lastShownPageIndex: Int = -1

    /** Capítulos em que o desbloqueio em WebView já foi tentado (1.0.8). */
    private val unlockAttemptedChapters = mutableSetOf<String>()

    fun load(workKey: String, chapterId: String, resetUnlockAttempt: Boolean = false) {
        currentWorkKey = workKey
        currentChapterId = chapterId
        if (resetUnlockAttempt) unlockAttemptedChapters.remove(chapterId)
        _translations.value = emptyMap()
        _translationStatus.value = TranslationUiState.Idle
        translatingPages.clear()
        sameLanguagePages.clear()
        lastShownPageUrl = null
        lastShownPageIndex = -1
        viewModelScope.launch {
            _state.value = ReaderState.Loading
            _state.value = try {
                val (source, id) = parseWorkKey(workKey)
                val work = placeholderWork(source, id)
                val (full, chapters) = repository.mangaDetails(work)
                val chapter = chapters.firstOrNull { it.id == chapterId }
                    ?: chapters.firstOrNull()
                    ?: throw IllegalStateException("Capítulo não encontrado")
                val pages = repository.chapterPages(chapter)
                repository.updateProgress(workKey, chapter.number)
                repository.recordHistory(workKey, chapter.number, chapter.name)
                unlockAttemptedChapters.remove(chapterId)
                ReaderState.Ready(full, chapters, chapter, pages)
            } catch (e: Exception) {
                // 1.0.8 — capítulo bloqueado: abre o WebView de
                // desbloqueio em vez do erro. Se o desbloqueio já foi
                // tentado para este capítulo e continua bloqueado,
                // mostra o motivo em português claro, sem o erro cru
                // da exceção e sem repetir o WebView em ciclo.
                val locked = findLockedChapter(e)
                if (locked != null && chapterId !in unlockAttemptedChapters) {
                    ReaderState.Locked(locked.chapterUrl)
                } else if (locked != null) {
                    ReaderState.Error(
                        "Este capítulo continua bloqueado na fonte mesmo depois " +
                            "do desbloqueio. Tenta de novo mais tarde ou abre o " +
                            "capítulo no site da fonte.",
                    )
                } else {
                    ReaderState.Error(errorMessage(e))
                }
            }
        }
    }

    /**
     * Depois de desbloquear no WebView (1.0.8): tenta carregar o
     * capítulo de novo sozinho, sem o usuário ter de tocar em
     * "Tentar de novo". Marca o capítulo como "desbloqueio tentado"
     * para, se continuar bloqueado, mostrar o motivo em vez de
     * voltar ao WebView em ciclo.
     */
    fun retryAfterUnlock(workKey: String, chapterId: String) {
        unlockAttemptedChapters += chapterId
        load(workKey, chapterId)
    }

    /** LockedChapterException na cadeia de causas, ou null. */
    private fun findLockedChapter(e: Throwable): LockedChapterException? {
        var current: Throwable? = e
        while (current != null) {
            if (current is LockedChapterException) return current
            current = current.cause
        }
        return null
    }

    fun openChapter(chapter: Chapter) {
        load(currentWorkKey, chapter.id)
    }

    /** Guarda o progresso ao trocar de capítulo dentro do leitor. */
    fun markChapterRead(chapter: Chapter) {
        viewModelScope.launch {
            runCatching {
                repository.updateProgress(currentWorkKey, chapter.number)
                repository.recordHistory(currentWorkKey, chapter.number, chapter.name)
            }
        }
    }

    fun setTranslationVisible(visible: Boolean) {
        _translationVisible.value = visible
        if (visible) {
            val url = lastShownPageUrl
            val index = lastShownPageIndex
            if (url != null && index >= 0) onPageShown(url, index)
        }
    }

    /** Remove a tradução de uma página (tocar de novo em "Traduzir página"). */
    fun clearPageTranslation(pageIndex: Int) {
        translationCache.remove(currentChapterId, pageIndex)
        _translations.value = _translations.value - pageIndex
        sameLanguagePages.remove(pageIndex)
        _translationStatus.value = TranslationUiState.Idle
    }

    /**
     * Página que o leitor está a mostrar (1.0.7).
     *
     * O estado da tradução é POR PÁGINA: antes era do capítulo todo,
     * e o banner "Página traduzida" de uma página ficava nas outras
     * — foi o bug da 1.0.6 (a página 2 mostrava o banner sem ter
     * tradução nenhuma). Aqui o estado volta a ser o da página atual
     * e, se ela ainda não foi traduzida, traduz sozinha.
     */
    fun onPageShown(pageUrl: String, pageIndex: Int) {
        lastShownPageUrl = pageUrl
        lastShownPageIndex = pageIndex
        val cached = _translations.value[pageIndex]
        if (cached != null) {
            _translationStatus.value = if (cached.boxes.isEmpty()) {
                TranslationUiState.NoText
            } else {
                TranslationUiState.Done
            }
            return
        }
        if (pageIndex in sameLanguagePages) {
            _translationStatus.value = TranslationUiState.SameLanguage
            return
        }
        if (!_translationVisible.value) {
            _translationStatus.value = TranslationUiState.Idle
            return
        }
        translatePage(pageUrl, pageIndex)
    }

    /**
     * Traduz a página atual (1.0.7): o idioma é detetado sozinho
     * (OCR + ML Kit Language Identification) e a tradução para PT-BR
     * é automática — o botão "Traduzir página" continua lá, mas já
     * não é preciso tocar nele. Consulta primeiro o cache; sem
     * modelo, baixa-o antes (o progresso aparece em
     * [TranslationUiState.Downloading]). Se a página já estiver em
     * português, não traduz — marca SameLanguage.
     */
    fun translatePage(pageUrl: String, pageIndex: Int) {
        if (_translations.value.containsKey(pageIndex)) {
            clearPageTranslation(pageIndex)
            return
        }
        if (pageIndex in sameLanguagePages) {
            sameLanguagePages.remove(pageIndex)
            _translationStatus.value = TranslationUiState.Idle
            return
        }
        if (pageIndex in translatingPages) return
        val translator = translator
        val context = appContext
        if (translator == null || context == null) {
            _translationStatus.value = TranslationUiState.Error(
                "Tradução indisponível neste aparelho.",
            )
            return
        }
        val cached = translationCache.get(currentChapterId, pageIndex)
        if (cached != null) {
            if (cached.boxes.isEmpty()) {
                _translations.value = _translations.value + (pageIndex to cached)
                _translationStatus.value = TranslationUiState.NoText
            } else if (cached.sourceLang == cached.targetLang) {
                sameLanguagePages.add(pageIndex)
                _translationStatus.value = TranslationUiState.SameLanguage
            } else {
                _translations.value = _translations.value + (pageIndex to cached)
                _translationStatus.value = TranslationUiState.Done
            }
            return
        }
        translatingPages.add(pageIndex)
        val chapterId = currentChapterId
        viewModelScope.launch {
            try {
                _translationStatus.value = TranslationUiState.Translating
                // Progresso do download do modelo (só aparece se o
                // modelo do idioma detetado ainda não estiver
                // baixado): a 1ª emissão do StateFlow é o valor atual
                // e ignora-se com drop(1) — o fluxo começa em 1f e
                // só muda para 0f quando um download começa.
                val progressJob = launch {
                    translator.modelDownloadProgress().drop(1).collect { progress ->
                        _translationStatus.value = if (progress < 1f) {
                            TranslationUiState.Downloading(progress)
                        } else {
                            TranslationUiState.Translating
                        }
                    }
                }
                try {
                    val bitmap = pageBitmapLoader
                        ?.loadBitmap(context, pageUrl)
                        ?: throw IllegalStateException("Não foi possível carregar a página para traduzir.")
                    val result = translator.translatePageAuto(bitmap)
                    // O capítulo mudou enquanto traduzia: não aplicar
                    // o resultado à página do capítulo novo.
                    if (chapterId != currentChapterId) return@launch
                    translationCache.put(currentChapterId, pageIndex, result)
                    if (result.sourceLang == result.targetLang) {
                        sameLanguagePages.add(pageIndex)
                        _translationStatus.value = TranslationUiState.SameLanguage
                    } else {
                        _translations.value = _translations.value + (pageIndex to result)
                        _translationStatus.value = if (result.boxes.isEmpty()) {
                            TranslationUiState.NoText
                        } else {
                            TranslationUiState.Done
                        }
                    }
                } finally {
                    progressJob.cancel()
                }
            } catch (e: Exception) {
                if (chapterId == currentChapterId) {
                    _translationStatus.value = TranslationUiState.Error(translationErrorMessage(e))
                }
            } finally {
                translatingPages.remove(pageIndex)
            }
        }
    }

    fun clearTranslationStatus() {
        _translationStatus.value = TranslationUiState.Idle
    }
}

// ViewModels do Otaku Translate 1.0.0 — só mangá, sem anime, sem
// tracker, sem download, sem feed, sem estatísticas.
//
// A camada de dados é a do contrato da v1: LibraryRepository com
// favoritesFlow/isFavorite/toggleFavorite/removeFavorite/getProgress/
// updateProgress/recordHistory/historyFlow/popularManga/latestManga/
// searchManga/searchAllManga/mangaDetails/chapterPages/isAdult.
// Fonte embutida: MangaDex (SourceId.MANGADEX) + extensões v1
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
import com.multifontes.leitor.tradutor.data.repo.LibraryRepository
import com.multifontes.leitor.tradutor.data.settings.Settings
import com.multifontes.leitor.tradutor.data.settings.SettingsStore
import com.multifontes.leitor.tradutor.data.translation.MlKitTranslator
import com.multifontes.leitor.tradutor.data.translation.ModelDownloader
import com.multifontes.leitor.tradutor.data.translation.PageBitmapLoader
import com.multifontes.leitor.tradutor.data.translation.TranslationCache
import com.multifontes.leitor.tradutor.data.translation.TranslationResult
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

    fun load(workKey: String, chapterId: String) {
        currentWorkKey = workKey
        currentChapterId = chapterId
        _translations.value = emptyMap()
        _translationStatus.value = TranslationUiState.Idle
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
                ReaderState.Ready(full, chapters, chapter, pages)
            } catch (e: Exception) {
                ReaderState.Error(errorMessage(e))
            }
        }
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
    }

    /** Remove a tradução de uma página (tocar de novo em "Traduzir página"). */
    fun clearPageTranslation(pageIndex: Int) {
        translationCache.remove(currentChapterId, pageIndex)
        _translations.value = _translations.value - pageIndex
        _translationStatus.value = TranslationUiState.Idle
    }

    /**
     * Traduz a página atual (inglês -> português, no aparelho).
     * Consulta primeiro o cache; sem modelo, baixa-o antes (o
     * progresso aparece em [TranslationUiState.Downloading]).
     */
    fun translatePage(pageUrl: String, pageIndex: Int) {
        if (_translations.value.containsKey(pageIndex)) {
            clearPageTranslation(pageIndex)
            return
        }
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
            _translations.value = _translations.value + (pageIndex to cached)
            _translationStatus.value = if (cached.boxes.isEmpty()) {
                TranslationUiState.NoText
            } else {
                TranslationUiState.Done
            }
            return
        }
        viewModelScope.launch {
            try {
                // Direto no ModelDownloader com o par en->pt: o
                // isModelReady() do MlKitTranslator lê o "par atual",
                // que por omissão é ja->pt e mentiria aqui.
                val modelReady = modelDownloader?.isTranslateModelDownloaded("en", "pt") ?: false
                if (!modelReady) {
                    _translationStatus.value = TranslationUiState.Downloading(0f)
                    val progressJob = launch {
                        translator.modelDownloadProgress().collect { progress ->
                            _translationStatus.value = TranslationUiState.Downloading(progress)
                        }
                    }
                    try {
                        translator.ensureModelsDownloaded("en", "pt")
                    } finally {
                        progressJob.cancel()
                    }
                }
                _translationStatus.value = TranslationUiState.Translating
                val bitmap = pageBitmapLoader
                    ?.loadBitmap(context, pageUrl)
                    ?: throw IllegalStateException("Não foi possível carregar a página para traduzir.")
                val result = translator.translatePage(bitmap, "en", "pt")
                translationCache.put(currentChapterId, pageIndex, result)
                _translations.value = _translations.value + (pageIndex to result)
                _translationStatus.value = if (result.boxes.isEmpty()) {
                    TranslationUiState.NoText
                } else {
                    TranslationUiState.Done
                }
            } catch (e: Exception) {
                _translationStatus.value = TranslationUiState.Error(errorMessage(e))
            }
        }
    }

    fun clearTranslationStatus() {
        _translationStatus.value = TranslationUiState.Idle
    }
}

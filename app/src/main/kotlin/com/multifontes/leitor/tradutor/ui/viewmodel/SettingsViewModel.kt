// Ajustes do Otaku Translate 1.0.0 — ViewModel mínimo.
//
// Só tema/idioma/leitor + tradução en->pt. Sem WebDAV, sem OPDS,
// sem backup, sem DownloadManager: nada disso existe na v1.
package com.multifontes.leitor.tradutor.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.multifontes.leitor.tradutor.data.settings.Settings
import com.multifontes.leitor.tradutor.data.settings.SettingsStore
import com.multifontes.leitor.tradutor.data.translation.MlKitTranslator
import com.multifontes.leitor.tradutor.data.translation.ModelDownloader
import com.multifontes.leitor.tradutor.ui.settings.Accent
import com.multifontes.leitor.tradutor.ui.settings.AppLanguage
import com.multifontes.leitor.tradutor.ui.settings.ReadingDirection
import com.multifontes.leitor.tradutor.ui.settings.ReadingLayout
import com.multifontes.leitor.tradutor.ui.settings.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SettingsViewModel(
    context: Context,
    private val settingsStore: SettingsStore,
) : ViewModel() {

    private val appContext: Context = context.applicationContext

    val settings: StateFlow<Settings> = settingsStore.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Settings())

    private fun launchUpdate(block: suspend () -> Unit) {
        viewModelScope.launch { runCatching { block() } }
    }

    fun setThemeMode(mode: ThemeMode) = launchUpdate { settingsStore.updateThemeMode(mode.name) }
    fun setAccent(accent: Accent) = launchUpdate { settingsStore.updateAccent(accent.name) }
    fun setPureBlack(enabled: Boolean) = launchUpdate { settingsStore.updatePureBlack(enabled) }
    fun setLanguage(language: AppLanguage) = launchUpdate { settingsStore.updateLanguage(language.code) }
    fun setReadingLayout(layout: ReadingLayout) =
        launchUpdate { settingsStore.updateReaderLayout(layout.name) }
    fun setReadingDirection(direction: ReadingDirection) =
        launchUpdate { settingsStore.updateReadingDirection(direction.name) }
    fun setKeepScreenOn(enabled: Boolean) =
        launchUpdate { settingsStore.updateKeepScreenOn(enabled) }

    // ------------------------------------------------------------------
    // Tradução: modelo en->pt do ML Kit (via Play Services, ~30 MB).
    // ------------------------------------------------------------------

    private val modelDownloader: ModelDownloader? =
        runCatching { ModelDownloader(appContext) }.getOrNull()
    private val translator: MlKitTranslator? =
        modelDownloader?.let { MlKitTranslator(it) }

    /**
     * Progresso do download do modelo do par atual: 0f enquanto
     * baixa, 1f quando pronto. O ML Kit não expõe progresso em
     * bytes, por isso não há valores intermédios.
     */
    val translationProgress: StateFlow<Float> =
        modelDownloader?.translationProgress ?: MutableStateFlow(0f)

    /** true = modelo en->pt pronto; false = por baixar; null = a verificar. */
    private val _translationReady = MutableStateFlow<Boolean?>(null)
    val translationReady: StateFlow<Boolean?> = _translationReady.asStateFlow()

    private val _downloadingModel = MutableStateFlow(false)
    val downloadingModel: StateFlow<Boolean> = _downloadingModel.asStateFlow()

    /** Erro do último download falhado (null = sem erro). */
    private val _translationError = MutableStateFlow<String?>(null)
    val translationError: StateFlow<String?> = _translationError.asStateFlow()

    init {
        refreshTranslationReady()
    }

    /** Revalida se o modelo en->pt já está baixado no aparelho. */
    fun refreshTranslationReady() {
        val downloader = modelDownloader
        if (downloader == null) {
            _translationReady.value = false
            _translationError.value = "Tradução indisponível neste aparelho."
            return
        }
        viewModelScope.launch {
            // Direto no ModelDownloader com o par en->pt: o
            // isModelReady() do MlKitTranslator lê o "par atual",
            // que por omissão é ja->pt e mentiria aqui.
            _translationReady.value =
                runCatching { downloader.isTranslateModelDownloaded("en", "pt") }.getOrNull()
        }
    }

    /** Baixa o modelo de tradução en->pt. */
    fun downloadTranslationModel() {
        if (_downloadingModel.value) return
        val translator = translator
        if (translator == null) {
            _translationError.value = "Tradução indisponível neste aparelho."
            return
        }
        viewModelScope.launch {
            _downloadingModel.value = true
            _translationError.value = null
            runCatching {
                translator.ensureModelsDownloaded("en", "pt")
            }.onSuccess {
                _translationReady.value = true
            }.onFailure { e ->
                _translationError.value = errorMessage(e)
                refreshTranslationReady()
            }
            _downloadingModel.value = false
        }
    }

    fun clearTranslationError() {
        _translationError.value = null
    }
}

package com.kotonote.app.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kotonote.app.audio.JapaneseAudioPlayer
import com.kotonote.app.data.local.AppSettings
import com.kotonote.app.data.local.SettingsDataStore
import com.kotonote.app.data.repository.BackupManager
import com.kotonote.app.data.repository.WordRepository
import com.kotonote.app.domain.model.ThemeMode
import com.kotonote.app.domain.review.SrsScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter

data class VocabStats(
    val totalCount: Int = 0,
    val favoriteCount: Int = 0,
    val masteredCount: Int = 0,
    val dueCount: Int = 0
)

data class SettingsUiState(
    val apiKeyInput: String = "",
    val baseUrlInput: String = "",
    val modelInput: String = "",
    val hasSavedApiKey: Boolean = false,
    val isApiKeyVisible: Boolean = false,
    val isSavingApiKey: Boolean = false,
    val isTestingConnection: Boolean = false,
    val connectionTestMessage: String? = null,
    val connectionTestSuccess: Boolean? = null,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val ttsSpeechRate: Float = 0.95f,
    val onlineTtsFallback: Boolean = true,
    val preferOnlineTts: Boolean = true,
    val autoPlayReviewAudio: Boolean = true,
    val isOfflineTtsReady: Boolean = false,
    val isExporting: Boolean = false,
    val isImporting: Boolean = false,
    val stats: VocabStats = VocabStats()
)

sealed interface SettingsEvent {
    data class ShowMessage(val message: String) : SettingsEvent
}

class SettingsViewModel(
    private val settingsDataStore: SettingsDataStore,
    private val wordRepository: WordRepository,
    private val backupManager: BackupManager,
    private val audioPlayer: JapaneseAudioPlayer
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        SettingsUiState(isOfflineTtsReady = audioPlayer.isOfflineJapaneseAvailable())
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<SettingsEvent>()
    val events: SharedFlow<SettingsEvent> = _events.asSharedFlow()

    private var hasInitializedApiFields = false

    init {
        viewModelScope.launch {
            settingsDataStore.settingsFlow.collect { settings ->
                _uiState.update { current ->
                    val shouldSyncInputs = !hasInitializedApiFields
                    if (shouldSyncInputs) {
                        hasInitializedApiFields = true
                    }
                    current.copy(
                        apiKeyInput = if (shouldSyncInputs) settings.apiKey else current.apiKeyInput,
                        baseUrlInput = if (shouldSyncInputs) settings.baseUrl else current.baseUrlInput,
                        modelInput = if (shouldSyncInputs) settings.model else current.modelInput,
                        hasSavedApiKey = settings.apiKey.isNotBlank(),
                        themeMode = settings.themeMode,
                        ttsSpeechRate = settings.ttsSpeechRate,
                        onlineTtsFallback = settings.onlineTtsFallback,
                        preferOnlineTts = settings.preferOnlineTts,
                        autoPlayReviewAudio = settings.autoPlayReviewAudio,
                        isOfflineTtsReady = audioPlayer.isOfflineJapaneseAvailable()
                    )
                }
            }
        }

        viewModelScope.launch {
            wordRepository.observeAllWords().collect { allWords ->
                val now = System.currentTimeMillis()
                _uiState.update { current ->
                    current.copy(
                        stats = VocabStats(
                            totalCount = allWords.size,
                            favoriteCount = allWords.count { it.isFavorite },
                            masteredCount = allWords.count { it.masteryLevel >= 2 },
                            dueCount = allWords.count { SrsScheduler.isDueForReview(it, now) }
                        )
                    )
                }
            }
        }
    }

    fun onApiKeyInputChange(value: String) {
        _uiState.update {
            it.copy(
                apiKeyInput = value,
                connectionTestMessage = null,
                connectionTestSuccess = null
            )
        }
    }

    fun onBaseUrlInputChange(value: String) {
        _uiState.update {
            it.copy(
                baseUrlInput = value,
                connectionTestMessage = null,
                connectionTestSuccess = null
            )
        }
    }

    fun onModelInputChange(value: String) {
        _uiState.update {
            it.copy(
                modelInput = value,
                connectionTestMessage = null,
                connectionTestSuccess = null
            )
        }
    }

    fun onToggleApiKeyVisibility() {
        _uiState.update { it.copy(isApiKeyVisible = !it.isApiKeyVisible) }
    }

    fun onSaveApiConfig() {
        if (_uiState.value.isSavingApiKey) return
        val current = _uiState.value
        val key = current.apiKeyInput.trim()
        val normalizedUrl = SettingsDataStore.normalizeBaseUrl(current.baseUrlInput)
        val cleanModel = current.modelInput.trim().ifEmpty { AppSettings().model }
        viewModelScope.launch {
            _uiState.update { it.copy(isSavingApiKey = true) }
            try {
                settingsDataStore.saveApiConfig(
                    apiKey = key,
                    baseUrl = normalizedUrl,
                    model = cleanModel
                )
                _uiState.update {
                    it.copy(
                        apiKeyInput = key,
                        baseUrlInput = normalizedUrl,
                        modelInput = cleanModel
                    )
                }
                _events.emit(
                    SettingsEvent.ShowMessage(
                        if (key.isEmpty()) "已保存接口设置（API Key 为空）" else "API 配置已保存"
                    )
                )
            } finally {
                _uiState.update { it.copy(isSavingApiKey = false) }
            }
        }
    }

    fun onTestConnection() {
        if (_uiState.value.isTestingConnection) return
        val current = _uiState.value
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isTestingConnection = true,
                    connectionTestMessage = null,
                    connectionTestSuccess = null
                )
            }
            val result = wordRepository.testApiConnection(
                apiKey = current.apiKeyInput,
                baseUrl = current.baseUrlInput,
                model = current.modelInput
            )
            result.onSuccess { message ->
                _uiState.update {
                    it.copy(
                        isTestingConnection = false,
                        connectionTestMessage = message,
                        connectionTestSuccess = true
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isTestingConnection = false,
                        connectionTestMessage = err.message ?: "连接失败",
                        connectionTestSuccess = false
                    )
                }
            }
        }
    }

    fun onClearApiKey() {
        viewModelScope.launch {
            settingsDataStore.saveApiKey("")
            _uiState.update {
                it.copy(
                    apiKeyInput = "",
                    connectionTestMessage = null,
                    connectionTestSuccess = null
                )
            }
            _events.emit(SettingsEvent.ShowMessage("已清除 API Key"))
        }
    }

    fun onThemeModeChange(mode: ThemeMode) {
        viewModelScope.launch {
            settingsDataStore.saveThemeMode(mode)
        }
    }

    fun onTtsSpeechRateChange(rate: Float) {
        val clamped = rate.coerceIn(0.6f, 1.4f)
        _uiState.update { it.copy(ttsSpeechRate = clamped) }
        viewModelScope.launch {
            val s = settingsDataStore.getSettings()
            settingsDataStore.saveTtsSettings(
                speechRate = clamped,
                onlineFallback = s.onlineTtsFallback,
                preferOnlineTts = s.preferOnlineTts,
                autoPlayReviewAudio = s.autoPlayReviewAudio
            )
        }
    }

    fun onOnlineTtsFallbackChange(enabled: Boolean) {
        viewModelScope.launch {
            val s = settingsDataStore.getSettings()
            settingsDataStore.saveTtsSettings(
                speechRate = s.ttsSpeechRate,
                onlineFallback = enabled,
                preferOnlineTts = s.preferOnlineTts,
                autoPlayReviewAudio = s.autoPlayReviewAudio
            )
        }
    }

    fun onPreferOnlineTtsChange(enabled: Boolean) {
        viewModelScope.launch {
            val s = settingsDataStore.getSettings()
            settingsDataStore.saveTtsSettings(
                speechRate = s.ttsSpeechRate,
                onlineFallback = s.onlineTtsFallback,
                preferOnlineTts = enabled,
                autoPlayReviewAudio = s.autoPlayReviewAudio
            )
        }
    }

    fun onAutoPlayReviewAudioChange(enabled: Boolean) {
        viewModelScope.launch {
            val s = settingsDataStore.getSettings()
            settingsDataStore.saveTtsSettings(
                speechRate = s.ttsSpeechRate,
                onlineFallback = s.onlineTtsFallback,
                preferOnlineTts = s.preferOnlineTts,
                autoPlayReviewAudio = enabled
            )
        }
    }

    fun onTestSpeech() {
        val current = _uiState.value
        audioPlayer.speak(
            text = "こんにちは",
            key = "settings_test",
            speechRate = current.ttsSpeechRate,
            useOnlineFallback = current.onlineTtsFallback,
            preferOnline = current.preferOnlineTts,
            onError = { msg ->
                viewModelScope.launch { _events.emit(SettingsEvent.ShowMessage(msg)) }
            }
        )
    }

    fun exportBackupToUri(context: Context, uri: Uri) {
        if (_uiState.value.isExporting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isExporting = true) }
            try {
                val (jsonContent, count) = backupManager.exportWordsAsJson()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { stream ->
                        OutputStreamWriter(stream, Charsets.UTF_8).use { writer ->
                            writer.write(jsonContent)
                        }
                    } ?: throw IllegalStateException("无法打开导出文件")
                }
                _events.emit(SettingsEvent.ShowMessage("已导出 $count 个词条"))
            } catch (e: Exception) {
                _events.emit(SettingsEvent.ShowMessage("导出失败：${e.localizedMessage ?: "未知错误"}"))
            } finally {
                _uiState.update { it.copy(isExporting = false) }
            }
        }
    }

    fun importBackupFromUri(context: Context, uri: Uri) {
        if (_uiState.value.isImporting) return
        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true) }
            try {
                val rawJson = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).readText()
                    } ?: throw IllegalStateException("无法读取备份文件")
                }
                val result = backupManager.importWordsFromJson(rawJson)
                _events.emit(
                    SettingsEvent.ShowMessage(
                        "导入完成：新增 ${result.importedCount} 条，跳过重复 ${result.skippedDuplicateCount} 条"
                    )
                )
            } catch (e: Exception) {
                _events.emit(SettingsEvent.ShowMessage("导入失败：${e.localizedMessage ?: "格式错误"}"))
            } finally {
                _uiState.update { it.copy(isImporting = false) }
            }
        }
    }

    companion object {
        fun factory(
            settingsDataStore: SettingsDataStore,
            wordRepository: WordRepository,
            backupManager: BackupManager,
            audioPlayer: JapaneseAudioPlayer
        ): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return SettingsViewModel(
                        settingsDataStore = settingsDataStore,
                        wordRepository = wordRepository,
                        backupManager = backupManager,
                        audioPlayer = audioPlayer
                    ) as T
                }
            }
        }
    }
}

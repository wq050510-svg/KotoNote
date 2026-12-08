package com.kotonote.app.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kotonote.app.audio.JapaneseAudioPlayer
import com.kotonote.app.data.local.SettingsDataStore
import com.kotonote.app.data.local.WordEntity
import com.kotonote.app.data.repository.LookupResult
import com.kotonote.app.data.repository.WordRepository
import com.kotonote.app.domain.model.MasteryLevel
import com.kotonote.app.domain.model.WordExample
import com.kotonote.app.domain.model.joinCategoryTags
import com.kotonote.app.domain.model.parseCategoryTags
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class EditableExample(
    val id: Int,
    val jp: String = "",
    val cn: String = ""
)

data class WordDetailUiState(
    val word: WordEntity? = null,
    val examples: List<WordExample> = emptyList(),
    val isLoading: Boolean = true,
    val isEditSheetVisible: Boolean = false,
    val isReEnriching: Boolean = false,
    val playingKey: String? = null,
    val previousWordId: Long? = null,
    val nextWordId: Long? = null,
    val suggestedCategories: List<String> = emptyList()
)

sealed interface WordDetailEvent {
    data object WordDeleted : WordDetailEvent
    data class ShowMessage(val message: String) : WordDetailEvent
}

class WordDetailViewModel(
    private val wordId: Long,
    private val wordRepository: WordRepository,
    private val settingsDataStore: SettingsDataStore,
    private val audioPlayer: JapaneseAudioPlayer
) : ViewModel() {

    private val isEditSheetVisible = MutableStateFlow(false)
    private val isReEnriching = MutableStateFlow(false)
    private val _events = MutableSharedFlow<WordDetailEvent>()
    val events: SharedFlow<WordDetailEvent> = _events.asSharedFlow()

    val uiState: StateFlow<WordDetailUiState> = combine(
        wordRepository.observeWordById(wordId),
        wordRepository.observeAllWords(),
        isEditSheetVisible,
        isReEnriching,
        audioPlayer.playingKey
    ) { word, allWords, editing, enriching, playingKey ->
        val currentIdx = allWords.indexOfFirst { it.id == wordId }
        val prevId = if (currentIdx > 0) allWords[currentIdx - 1].id else null
        val nextId = if (currentIdx >= 0 && currentIdx < allWords.lastIndex) allWords[currentIdx + 1].id else null
        val categories = allWords.flatMap { parseCategoryTags(it.categories) }.distinct().sorted()

        WordDetailUiState(
            word = word,
            examples = word?.let { wordRepository.decodeExamples(it.examplesJson) } ?: emptyList(),
            isLoading = false,
            isEditSheetVisible = editing,
            isReEnriching = enriching,
            playingKey = playingKey,
            previousWordId = prevId,
            nextWordId = nextId,
            suggestedCategories = categories
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WordDetailUiState(isLoading = true)
    )

    fun onSpeakWord() {
        val current = uiState.value.word ?: return
        speak(text = current.hiragana.ifBlank { current.word }, key = "detail_word_${current.id}")
    }

    fun onSpeakExample(index: Int, japaneseText: String) {
        val current = uiState.value.word ?: return
        speak(text = japaneseText, key = "detail_ex_${current.id}_$index")
    }

    private fun speak(text: String, key: String) {
        viewModelScope.launch {
            val settings = settingsDataStore.getSettings()
            audioPlayer.speak(
                text = text,
                key = key,
                speechRate = settings.ttsSpeechRate,
                useOnlineFallback = settings.onlineTtsFallback,
                preferOnline = settings.preferOnlineTts,
                onError = { msg ->
                    viewModelScope.launch { _events.emit(WordDetailEvent.ShowMessage(msg)) }
                }
            )
        }
    }

    fun onToggleFavorite() {
        val current = uiState.value.word ?: return
        viewModelScope.launch {
            wordRepository.toggleFavorite(current.id, !current.isFavorite)
        }
    }

    fun onSetMastery(level: MasteryLevel) {
        val current = uiState.value.word ?: return
        viewModelScope.launch {
            wordRepository.setMasteryLevel(current.id, level)
        }
    }

    fun onReEnrichWithAi() {
        if (isReEnriching.value) return
        viewModelScope.launch {
            isReEnriching.value = true
            try {
                when (val result = wordRepository.reEnrichWord(wordId)) {
                    is LookupResult.Success -> {
                        _events.emit(WordDetailEvent.ShowMessage("已使用 AI 更新词条解析"))
                    }
                    is LookupResult.MissingApiKey -> {
                        _events.emit(WordDetailEvent.ShowMessage("请先在设置中配置 DeepSeek API Key"))
                    }
                    is LookupResult.Error -> {
                        _events.emit(WordDetailEvent.ShowMessage(result.message))
                    }
                    is LookupResult.AlreadyExists -> Unit
                }
            } finally {
                isReEnriching.value = false
            }
        }
    }

    fun onOpenEditSheet() {
        isEditSheetVisible.value = true
    }

    fun onCloseEditSheet() {
        isEditSheetVisible.value = false
    }

    fun onSaveEdit(
        word: String,
        hiragana: String,
        pitchAccentInput: String,
        partOfSpeech: String,
        meaning: String,
        categoriesInput: String,
        usage: String,
        examples: List<EditableExample>
    ) {
        val current = uiState.value.word ?: return
        val cleanWord = word.trim()
        val cleanHiragana = hiragana.trim()
        if (cleanWord.isEmpty() || cleanHiragana.isEmpty()) {
            viewModelScope.launch {
                _events.emit(WordDetailEvent.ShowMessage("单词与假名不能为空"))
            }
            return
        }

        val parsedPitch = pitchAccentInput.trim().toIntOrNull()?.takeIf { it >= 0 } ?: -1
        val normalizedCategories = joinCategoryTags(
            categoriesInput.split(',', '，', '、')
        )
        val encodedExamples = wordRepository.encodeExamples(
            examples.map { WordExample(jp = it.jp, cn = it.cn) }
        )

        val updated = current.copy(
            word = cleanWord,
            hiragana = cleanHiragana,
            pitchAccent = parsedPitch,
            partOfSpeech = partOfSpeech.trim(),
            meaning = meaning.trim(),
            categories = normalizedCategories,
            usage = usage.trim(),
            examplesJson = encodedExamples
        )

        viewModelScope.launch {
            wordRepository.updateWord(updated)
            isEditSheetVisible.value = false
            _events.emit(WordDetailEvent.ShowMessage("已保存修改"))
        }
    }

    fun onDeleteWord() {
        viewModelScope.launch {
            audioPlayer.stop()
            wordRepository.deleteWordById(wordId)
            _events.emit(WordDetailEvent.WordDeleted)
        }
    }

    companion object {
        fun factory(
            wordId: Long,
            wordRepository: WordRepository,
            settingsDataStore: SettingsDataStore,
            audioPlayer: JapaneseAudioPlayer
        ): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return WordDetailViewModel(wordId, wordRepository, settingsDataStore, audioPlayer) as T
                }
            }
        }
    }
}

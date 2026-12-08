package com.kotonote.app.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kotonote.app.audio.JapaneseAudioPlayer
import com.kotonote.app.data.local.SettingsDataStore
import com.kotonote.app.data.local.WordEntity
import com.kotonote.app.data.repository.WordRepository
import com.kotonote.app.domain.model.WordExample
import com.kotonote.app.domain.review.ReviewRating
import com.kotonote.app.domain.review.SrsScheduler
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ReviewScope(val label: String) {
    DUE("待复习"),
    FAVORITES("收藏词条"),
    ALL("全部词条")
}

data class FlashcardReviewUiState(
    val scope: ReviewScope = ReviewScope.DUE,
    val queue: List<WordEntity> = emptyList(),
    val currentIndex: Int = 0,
    val isAnswerRevealed: Boolean = false,
    val hideKanaOnFront: Boolean = false,
    val showPitchOnFront: Boolean = true,
    val isLoading: Boolean = true,
    val isCompleted: Boolean = false,
    val againCount: Int = 0,
    val hardCount: Int = 0,
    val goodCount: Int = 0,
    val currentExamples: List<WordExample> = emptyList(),
    val playingKey: String? = null
) {
    val currentWord: WordEntity?
        get() = queue.getOrNull(currentIndex)

    val totalCards: Int
        get() = queue.size

    val totalReviewed: Int
        get() = againCount + hardCount + goodCount
}

class FlashcardReviewViewModel(
    private val wordRepository: WordRepository,
    private val settingsDataStore: SettingsDataStore,
    private val audioPlayer: JapaneseAudioPlayer
) : ViewModel() {

    private val _uiState = MutableStateFlow(FlashcardReviewUiState())
    val uiState: StateFlow<FlashcardReviewUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<String>()
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val requeuedInSession = mutableSetOf<Long>()

    init {
        viewModelScope.launch {
            audioPlayer.playingKey.collect { key ->
                _uiState.update { it.copy(playingKey = key) }
            }
        }
        loadDeck(ReviewScope.DUE)
    }

    fun onSelectScope(scope: ReviewScope) {
        loadDeck(scope)
    }

    fun loadDeck(scope: ReviewScope = _uiState.value.scope) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, scope = scope) }
            requeuedInSession.clear()

            val allWords = wordRepository.getAllWordsOnce()
            val now = System.currentTimeMillis()
            val filtered = when (scope) {
                ReviewScope.DUE -> allWords.filter { SrsScheduler.isDueForReview(it, now) }
                ReviewScope.FAVORITES -> allWords.filter { it.isFavorite }
                ReviewScope.ALL -> allWords
            }.shuffled()

            val firstWord = filtered.firstOrNull()
            _uiState.update {
                it.copy(
                    scope = scope,
                    queue = filtered,
                    currentIndex = 0,
                    isAnswerRevealed = false,
                    isLoading = false,
                    isCompleted = filtered.isEmpty(),
                    againCount = 0,
                    hardCount = 0,
                    goodCount = 0,
                    currentExamples = firstWord?.let { w -> wordRepository.decodeExamples(w.examplesJson) } ?: emptyList()
                )
            }

            if (firstWord != null && settingsDataStore.getSettings().autoPlayReviewAudio) {
                speakWord(firstWord)
            }
        }
    }

    fun onToggleHideKana() {
        _uiState.update { it.copy(hideKanaOnFront = !it.hideKanaOnFront) }
    }

    fun onToggleShowPitch() {
        _uiState.update { it.copy(showPitchOnFront = !it.showPitchOnFront) }
    }

    fun onRevealAnswer() {
        _uiState.update { it.copy(isAnswerRevealed = true) }
    }

    fun onSpeakCurrentWord() {
        val current = _uiState.value.currentWord ?: return
        speakWord(current)
    }

    private fun speakWord(word: WordEntity) {
        viewModelScope.launch {
            val settings = settingsDataStore.getSettings()
            audioPlayer.speak(
                text = word.hiragana.ifBlank { word.word },
                key = "review_${word.id}",
                speechRate = settings.ttsSpeechRate,
                useOnlineFallback = settings.onlineTtsFallback,
                preferOnline = settings.preferOnlineTts,
                onError = { msg ->
                    viewModelScope.launch { _events.emit(msg) }
                }
            )
        }
    }

    fun onRateCard(rating: ReviewRating) {
        val state = _uiState.value
        val current = state.currentWord ?: return

        viewModelScope.launch {
            val updatedWord = wordRepository.recordReview(current, rating)
            val nextQueue = state.queue.toMutableList()
            if (rating == ReviewRating.AGAIN && requeuedInSession.add(current.id)) {
                val insertPos = minOf(state.currentIndex + 3, nextQueue.size)
                nextQueue.add(insertPos, updatedWord)
            }

            val nextIndex = state.currentIndex + 1
            val completed = nextIndex >= nextQueue.size
            val nextWord = nextQueue.getOrNull(nextIndex)

            _uiState.update { currentUi ->
                currentUi.copy(
                    queue = nextQueue,
                    currentIndex = nextIndex,
                    isAnswerRevealed = false,
                    isCompleted = completed,
                    againCount = currentUi.againCount + if (rating == ReviewRating.AGAIN) 1 else 0,
                    hardCount = currentUi.hardCount + if (rating == ReviewRating.HARD) 1 else 0,
                    goodCount = currentUi.goodCount + if (rating == ReviewRating.GOOD) 1 else 0,
                    currentExamples = nextWord?.let { wordRepository.decodeExamples(it.examplesJson) } ?: emptyList()
                )
            }

            if (nextWord != null && settingsDataStore.getSettings().autoPlayReviewAudio) {
                speakWord(nextWord)
            }
        }
    }

    companion object {
        fun factory(
            wordRepository: WordRepository,
            settingsDataStore: SettingsDataStore,
            audioPlayer: JapaneseAudioPlayer
        ): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return FlashcardReviewViewModel(wordRepository, settingsDataStore, audioPlayer) as T
                }
            }
        }
    }
}

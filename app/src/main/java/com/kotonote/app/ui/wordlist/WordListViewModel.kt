package com.kotonote.app.ui.wordlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.kotonote.app.audio.JapaneseAudioPlayer
import com.kotonote.app.data.local.SettingsDataStore
import com.kotonote.app.data.local.WordEntity
import com.kotonote.app.data.repository.LookupResult
import com.kotonote.app.data.repository.WordRepository
import com.kotonote.app.domain.model.WordExample
import com.kotonote.app.domain.model.joinCategoryTags
import com.kotonote.app.domain.model.normalizeSearchText
import com.kotonote.app.domain.model.parseCategoryTags
import com.kotonote.app.domain.review.SrsScheduler
import com.kotonote.app.ui.detail.EditableExample
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class WordSortOrder(val label: String) {
    NEWEST("最新添加"),
    OLDEST("最早添加"),
    GOJUON("假名排序"),
    DUE_FIRST("待巩固优先")
}

data class CategoryFilterItem(
    val name: String,
    val count: Int
)

data class AddWordDialogState(
    val isVisible: Boolean = false,
    val inputText: String = "",
    val isLoading: Boolean = false,
    val errorMessage: String? = null,
    val isAuthError: Boolean = false,
    val hasApiKey: Boolean = true,
    val duplicateExisting: WordEntity? = null,
    val duplicateCandidate: WordEntity? = null
)

data class WordListUiState(
    val words: List<WordEntity> = emptyList(),
    val searchQuery: String = "",
    val selectedCategory: String? = null,
    val onlyFavorites: Boolean = false,
    val onlyUnmastered: Boolean = false,
    val sortOrder: WordSortOrder = WordSortOrder.NEWEST,
    val categoryFilters: List<CategoryFilterItem> = emptyList(),
    val addDialogState: AddWordDialogState = AddWordDialogState(),
    val isManualCreateVisible: Boolean = false,
    val totalWordCount: Int = 0,
    val masteredCount: Int = 0,
    val dueReviewCount: Int = 0,
    val playingKey: String? = null
)

sealed interface WordListEvent {
    data class OpenWordDetail(val wordId: Long) : WordListEvent
    data object OpenSettings : WordListEvent
    data class ShowMessage(val message: String) : WordListEvent
    data class WordDeletedWithUndo(val deletedWord: WordEntity) : WordListEvent
}

private data class ListFilterState(
    val searchQuery: String = "",
    val selectedCategory: String? = null,
    val onlyFavorites: Boolean = false,
    val onlyUnmastered: Boolean = false,
    val sortOrder: WordSortOrder = WordSortOrder.NEWEST
)

class WordListViewModel(
    private val wordRepository: WordRepository,
    private val settingsDataStore: SettingsDataStore,
    private val audioPlayer: JapaneseAudioPlayer
) : ViewModel() {

    private val filterState = MutableStateFlow(ListFilterState())
    private val addDialogState = MutableStateFlow(AddWordDialogState())
    private val isManualCreateVisible = MutableStateFlow(false)

    private val _events = MutableSharedFlow<WordListEvent>()
    val events: SharedFlow<WordListEvent> = _events.asSharedFlow()

    val uiState: StateFlow<WordListUiState> = combine(
        wordRepository.observeAllWords(),
        filterState,
        addDialogState,
        isManualCreateVisible,
        audioPlayer.playingKey
    ) { allWords, filters, dialog, manualVisible, playingKey ->
        val categoryCounts = linkedMapOf<String, Int>()
        for (entity in allWords) {
            for (tag in parseCategoryTags(entity.categories)) {
                categoryCounts[tag] = (categoryCounts[tag] ?: 0) + 1
            }
        }
        val categoryItems = categoryCounts.entries
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { CategoryFilterItem(it.key, it.value) }

        val activeCategory = filters.selectedCategory?.takeIf { it in categoryCounts.keys }
        val normalizedQuery = normalizeSearchText(filters.searchQuery)
        val rawLowerQuery = filters.searchQuery.trim().lowercase()

        val filtered = allWords.filter { entity ->
            val matchesCategory = activeCategory == null ||
                parseCategoryTags(entity.categories).contains(activeCategory)
            val matchesFav = !filters.onlyFavorites || entity.isFavorite
            val matchesUnmastered = !filters.onlyUnmastered || entity.masteryLevel < 2
            val matchesQuery = normalizedQuery.isEmpty() ||
                normalizeSearchText(entity.word).contains(normalizedQuery) ||
                normalizeSearchText(entity.hiragana).contains(normalizedQuery) ||
                entity.meaning.lowercase().contains(rawLowerQuery) ||
                entity.partOfSpeech.lowercase().contains(rawLowerQuery) ||
                entity.categories.lowercase().contains(rawLowerQuery) ||
                entity.usage.lowercase().contains(rawLowerQuery)

            matchesCategory && matchesFav && matchesUnmastered && matchesQuery
        }

        val sorted = when (filters.sortOrder) {
            WordSortOrder.NEWEST -> filtered
            WordSortOrder.OLDEST -> filtered.sortedWith(compareBy<WordEntity> { it.createdAt }.thenBy { it.id })
            WordSortOrder.GOJUON -> filtered.sortedWith(
                compareBy<WordEntity> { normalizeSearchText(it.hiragana) }.thenBy { it.word }
            )
            WordSortOrder.DUE_FIRST -> {
                val now = System.currentTimeMillis()
                filtered.sortedWith(
                    compareByDescending<WordEntity> { SrsScheduler.isDueForReview(it, now) }
                        .thenBy { it.masteryLevel }
                        .thenByDescending { it.createdAt }
                )
            }
        }

        val now = System.currentTimeMillis()
        WordListUiState(
            words = sorted,
            searchQuery = filters.searchQuery,
            selectedCategory = activeCategory,
            onlyFavorites = filters.onlyFavorites,
            onlyUnmastered = filters.onlyUnmastered,
            sortOrder = filters.sortOrder,
            categoryFilters = categoryItems,
            addDialogState = dialog,
            isManualCreateVisible = manualVisible,
            totalWordCount = allWords.size,
            masteredCount = allWords.count { it.masteryLevel >= 2 },
            dueReviewCount = allWords.count { SrsScheduler.isDueForReview(it, now) },
            playingKey = playingKey
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WordListUiState()
    )

    fun onSearchQueryChange(query: String) {
        filterState.value = filterState.value.copy(searchQuery = query)
    }

    fun onSelectCategory(category: String?) {
        filterState.value = filterState.value.copy(selectedCategory = category)
    }

    fun onToggleFavoritesFilter() {
        filterState.value = filterState.value.copy(onlyFavorites = !filterState.value.onlyFavorites)
    }

    fun onToggleUnmasteredFilter() {
        filterState.value = filterState.value.copy(onlyUnmastered = !filterState.value.onlyUnmastered)
    }

    fun onSortOrderChange(sortOrder: WordSortOrder) {
        filterState.value = filterState.value.copy(sortOrder = sortOrder)
    }

    fun onSpeakWord(word: WordEntity) {
        viewModelScope.launch {
            val settings = settingsDataStore.getSettings()
            val speakText = word.hiragana.ifBlank { word.word }
            audioPlayer.speak(
                text = speakText,
                key = "list_${word.id}",
                speechRate = settings.ttsSpeechRate,
                useOnlineFallback = settings.onlineTtsFallback,
                preferOnline = settings.preferOnlineTts,
                onError = { msg ->
                    viewModelScope.launch { _events.emit(WordListEvent.ShowMessage(msg)) }
                }
            )
        }
    }

    fun onToggleFavorite(word: WordEntity) {
        viewModelScope.launch {
            wordRepository.toggleFavorite(word.id, !word.isFavorite)
        }
    }

    fun onOpenAddDialog() {
        viewModelScope.launch {
            val hasKey = wordRepository.hasApiKeyConfigured()
            addDialogState.value = AddWordDialogState(
                isVisible = true,
                hasApiKey = hasKey
            )
        }
    }

    fun onDismissAddDialog() {
        if (addDialogState.value.isLoading) return
        addDialogState.value = AddWordDialogState(isVisible = false)
    }

    fun onAddWordInputChange(text: String) {
        addDialogState.value = addDialogState.value.copy(
            inputText = text,
            errorMessage = null,
            isAuthError = false
        )
    }

    fun onSubmitAddWord() {
        val current = addDialogState.value
        if (current.isLoading) return
        val input = current.inputText.trim()
        if (input.isEmpty()) {
            addDialogState.value = current.copy(errorMessage = "请输入日文单词")
            return
        }

        viewModelScope.launch {
            addDialogState.value = addDialogState.value.copy(
                isLoading = true,
                errorMessage = null,
                isAuthError = false
            )
            when (val result = wordRepository.lookupAndSaveWord(input)) {
                is LookupResult.Success -> {
                    addDialogState.value = AddWordDialogState(isVisible = false)
                    _events.emit(WordListEvent.OpenWordDetail(result.wordId))
                }
                is LookupResult.AlreadyExists -> {
                    addDialogState.value = addDialogState.value.copy(
                        isLoading = false,
                        duplicateExisting = result.existingWord,
                        duplicateCandidate = result.candidateWord
                    )
                }
                is LookupResult.MissingApiKey -> {
                    addDialogState.value = addDialogState.value.copy(
                        isLoading = false,
                        hasApiKey = false
                    )
                }
                is LookupResult.Error -> {
                    addDialogState.value = addDialogState.value.copy(
                        isLoading = false,
                        errorMessage = result.message,
                        isAuthError = result.isAuthError
                    )
                }
            }
        }
    }

    fun onResetDuplicateState() {
        addDialogState.value = addDialogState.value.copy(
            duplicateExisting = null,
            duplicateCandidate = null
        )
    }

    fun onOpenExistingDuplicate(wordId: Long) {
        addDialogState.value = AddWordDialogState(isVisible = false)
        viewModelScope.launch {
            _events.emit(WordListEvent.OpenWordDetail(wordId))
        }
    }

    fun onOverwriteDuplicate() {
        val existing = addDialogState.value.duplicateExisting ?: return
        val candidate = addDialogState.value.duplicateCandidate ?: return
        viewModelScope.launch {
            val id = wordRepository.overwriteExistingWord(existing, candidate)
            addDialogState.value = AddWordDialogState(isVisible = false)
            _events.emit(WordListEvent.ShowMessage("已更新「${candidate.word}」"))
            _events.emit(WordListEvent.OpenWordDetail(id))
        }
    }

    fun onOpenManualCreate() {
        addDialogState.value = AddWordDialogState(isVisible = false)
        isManualCreateVisible.value = true
    }

    fun onDismissManualCreate() {
        isManualCreateVisible.value = false
    }

    fun onSaveManualWord(
        word: String,
        hiragana: String,
        pitchAccentInput: String,
        partOfSpeech: String,
        meaning: String,
        categoriesInput: String,
        usage: String,
        examples: List<EditableExample>
    ) {
        val cleanWord = word.trim()
        val cleanHiragana = hiragana.trim()
        if (cleanWord.isEmpty() || cleanHiragana.isEmpty()) {
            viewModelScope.launch {
                _events.emit(WordListEvent.ShowMessage("单词与假名不能为空"))
            }
            return
        }
        val pitchAccent = pitchAccentInput.trim().toIntOrNull()?.takeIf { it >= 0 } ?: -1
        val categories = joinCategoryTags(categoriesInput.split(',', '，', '、'))
        val wordExamples = examples.map { WordExample(jp = it.jp, cn = it.cn) }

        viewModelScope.launch {
            val newId = wordRepository.createManualWord(
                word = cleanWord,
                hiragana = cleanHiragana,
                pitchAccent = pitchAccent,
                partOfSpeech = partOfSpeech,
                meaning = meaning,
                categories = categories,
                usage = usage,
                examples = wordExamples
            )
            isManualCreateVisible.value = false
            _events.emit(WordListEvent.ShowMessage("已保存「$cleanWord」"))
            _events.emit(WordListEvent.OpenWordDetail(newId))
        }
    }

    fun onDeleteWord(word: WordEntity) {
        viewModelScope.launch {
            wordRepository.deleteWordById(word.id)
            _events.emit(WordListEvent.WordDeletedWithUndo(word))
        }
    }

    fun onUndoDelete(word: WordEntity) {
        viewModelScope.launch {
            wordRepository.restoreWord(word)
            _events.emit(WordListEvent.ShowMessage("已恢复「${word.word}」"))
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
                    return WordListViewModel(wordRepository, settingsDataStore, audioPlayer) as T
                }
            }
        }
    }
}

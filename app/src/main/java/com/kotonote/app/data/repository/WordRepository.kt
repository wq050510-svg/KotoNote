package com.kotonote.app.data.repository

import com.kotonote.app.data.local.SettingsDataStore
import com.kotonote.app.data.local.WordDao
import com.kotonote.app.data.local.WordEntity
import com.kotonote.app.data.remote.ChatCompletionRequest
import com.kotonote.app.data.remote.ChatMessage
import com.kotonote.app.data.remote.DeepSeekApiService
import com.kotonote.app.data.remote.DeepSeekParseException
import com.kotonote.app.data.remote.DeepSeekPrompt
import com.kotonote.app.data.remote.DeepSeekResponseParser
import com.kotonote.app.data.remote.buildConnectionTestRequest
import com.kotonote.app.domain.model.MasteryLevel
import com.kotonote.app.domain.model.WordExample
import com.kotonote.app.domain.model.normalizeSearchText
import com.kotonote.app.domain.review.ReviewRating
import com.kotonote.app.domain.review.SrsScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException

sealed interface LookupResult {
    data class Success(val wordId: Long, val isUpdatedExisting: Boolean = false) : LookupResult
    data class AlreadyExists(val existingWord: WordEntity, val candidateWord: WordEntity) : LookupResult
    data object MissingApiKey : LookupResult
    data class Error(val message: String, val isAuthError: Boolean = false) : LookupResult
}

class WordRepository(
    private val wordDao: WordDao,
    private val apiService: DeepSeekApiService,
    private val settingsDataStore: SettingsDataStore,
    private val responseParser: DeepSeekResponseParser,
    private val json: Json
) {
    fun observeAllWords(): Flow<List<WordEntity>> = wordDao.observeAllWords()

    fun observeWordById(id: Long): Flow<WordEntity?> = wordDao.observeWordById(id)

    suspend fun getAllWordsOnce(): List<WordEntity> = withContext(Dispatchers.IO) {
        wordDao.getAllWordsOnce()
    }

    suspend fun updateWord(word: WordEntity) = withContext(Dispatchers.IO) {
        wordDao.updateWord(word)
    }

    suspend fun deleteWordById(id: Long) = withContext(Dispatchers.IO) {
        wordDao.deleteWordById(id)
    }

    suspend fun restoreWord(word: WordEntity): Long = withContext(Dispatchers.IO) {
        wordDao.insertWord(word)
    }

    suspend fun createManualWord(
        word: String,
        hiragana: String,
        pitchAccent: Int,
        partOfSpeech: String,
        meaning: String,
        categories: String,
        usage: String,
        examples: List<WordExample>
    ): Long = withContext(Dispatchers.IO) {
        val entity = WordEntity(
            word = word.trim(),
            hiragana = hiragana.trim(),
            pitchAccent = pitchAccent,
            meaning = meaning.trim(),
            partOfSpeech = partOfSpeech.trim(),
            categories = categories.trim(),
            examplesJson = encodeExamples(examples),
            usage = usage.trim(),
            createdAt = System.currentTimeMillis()
        )
        wordDao.insertWord(entity)
    }

    suspend fun toggleFavorite(id: Long, isFavorite: Boolean) = withContext(Dispatchers.IO) {
        wordDao.setFavorite(id, isFavorite)
    }

    suspend fun setMasteryLevel(id: Long, level: MasteryLevel) = withContext(Dispatchers.IO) {
        val existing = wordDao.getWordByIdOnce(id) ?: return@withContext
        val now = System.currentTimeMillis()
        val nextReview = when (level) {
            MasteryLevel.NEW -> 0L
            MasteryLevel.LEARNING -> now + 24L * 3600_000L
            MasteryLevel.MASTERED -> now + 7L * 24L * 3600_000L
        }
        wordDao.updateReviewProgress(
            id = id,
            masteryLevel = level.value,
            reviewCount = existing.reviewCount,
            nextReviewAt = nextReview,
            lastReviewedAt = now
        )
    }

    suspend fun recordReview(word: WordEntity, rating: ReviewRating): WordEntity =
        withContext(Dispatchers.IO) {
            val updated = SrsScheduler.applyReview(word, rating)
            wordDao.updateReviewProgress(
                id = updated.id,
                masteryLevel = updated.masteryLevel,
                reviewCount = updated.reviewCount,
                nextReviewAt = updated.nextReviewAt,
                lastReviewedAt = updated.lastReviewedAt
            )
            updated
        }

    suspend fun hasApiKeyConfigured(): Boolean {
        return settingsDataStore.getApiKey().isNotBlank()
    }

    suspend fun lookupAndSaveWord(inputWord: String): LookupResult = withContext(Dispatchers.IO) {
        val trimmedInput = inputWord.trim()
        if (trimmedInput.isEmpty()) {
            return@withContext LookupResult.Error("请输入日文单词")
        }

        val settings = settingsDataStore.getSettings()
        if (settings.apiKey.isBlank()) {
            return@withContext LookupResult.MissingApiKey
        }

        val url = DeepSeekApiService.buildChatCompletionsUrl(settings.baseUrl)
        val request = ChatCompletionRequest(
            model = settings.model,
            messages = listOf(
                ChatMessage(role = "system", content = DeepSeekPrompt.SYSTEM_PROMPT),
                ChatMessage(role = "user", content = trimmedInput)
            )
        ).toJsonObject()

        try {
            val response = apiService.createChatCompletion(
                url = url,
                authorization = "Bearer ${settings.apiKey}",
                request = request
            )
            val content = response.choices.firstOrNull()?.message?.content.orEmpty()
            val candidate = responseParser.parseToWordEntity(
                rawContent = content,
                fallbackInputWord = trimmedInput
            )

            val existing = findDuplicateWord(candidate)
            if (existing != null) {
                return@withContext LookupResult.AlreadyExists(
                    existingWord = existing,
                    candidateWord = candidate
                )
            }

            val insertedId = wordDao.insertWord(candidate)
            LookupResult.Success(wordId = insertedId, isUpdatedExisting = false)
        } catch (e: Exception) {
            mapExceptionToLookupError(e)
        }
    }

    suspend fun overwriteExistingWord(existingWord: WordEntity, candidate: WordEntity): Long =
        withContext(Dispatchers.IO) {
            val merged = existingWord.copy(
                word = candidate.word,
                hiragana = candidate.hiragana,
                pitchAccent = candidate.pitchAccent,
                meaning = candidate.meaning,
                partOfSpeech = candidate.partOfSpeech,
                categories = candidate.categories,
                examplesJson = candidate.examplesJson,
                usage = candidate.usage
            )
            wordDao.updateWord(merged)
            existingWord.id
        }

    suspend fun reEnrichWord(wordId: Long): LookupResult = withContext(Dispatchers.IO) {
        val existing = wordDao.getWordByIdOnce(wordId)
            ?: return@withContext LookupResult.Error("词条不存在")

        val settings = settingsDataStore.getSettings()
        if (settings.apiKey.isBlank()) {
            return@withContext LookupResult.MissingApiKey
        }

        val url = DeepSeekApiService.buildChatCompletionsUrl(settings.baseUrl)
        val queryText = if (existing.hiragana.isNotBlank() && existing.word != existing.hiragana) {
            "${existing.word}（${existing.hiragana}）"
        } else {
            existing.word
        }

        val request = ChatCompletionRequest(
            model = settings.model,
            messages = listOf(
                ChatMessage(role = "system", content = DeepSeekPrompt.SYSTEM_PROMPT),
                ChatMessage(role = "user", content = queryText)
            )
        ).toJsonObject()

        try {
            val response = apiService.createChatCompletion(
                url = url,
                authorization = "Bearer ${settings.apiKey}",
                request = request
            )
            val content = response.choices.firstOrNull()?.message?.content.orEmpty()
            val candidate = responseParser.parseToWordEntity(
                rawContent = content,
                fallbackInputWord = existing.word
            )
            overwriteExistingWord(existing, candidate)
            LookupResult.Success(wordId = existing.id, isUpdatedExisting = true)
        } catch (e: Exception) {
            mapExceptionToLookupError(e)
        }
    }

    suspend fun testApiConnection(
        apiKey: String,
        baseUrl: String,
        model: String
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("请先填写 API Key"))
        }
        val url = DeepSeekApiService.buildChatCompletionsUrl(baseUrl)
        val cleanModel = model.trim().ifEmpty { DeepSeekApiService.DEFAULT_MODEL }
        return@withContext try {
            val response = apiService.createChatCompletion(
                url = url,
                authorization = "Bearer $cleanKey",
                request = buildConnectionTestRequest(cleanModel)
            )
            val reply = response.choices.firstOrNull()?.message?.content?.trim().orEmpty()
            val usedModel = response.model.ifBlank { cleanModel }
            Result.success("连接成功（模型：$usedModel${if (reply.isNotEmpty()) "，响应正常" else ""}）")
        } catch (e: Exception) {
            val mapped = mapExceptionToLookupError(e)
            Result.failure(IllegalStateException(mapped.message))
        }
    }

    private suspend fun findDuplicateWord(candidate: WordEntity): WordEntity? {
        val normalizedWord = normalizeSearchText(candidate.word)
        val normalizedKana = normalizeSearchText(candidate.hiragana)
        val allWords = wordDao.getAllWordsOnce()
        return allWords.firstOrNull { existing ->
            normalizeSearchText(existing.word) == normalizedWord &&
                normalizeSearchText(existing.hiragana) == normalizedKana
        }
    }

    private fun mapExceptionToLookupError(e: Exception): LookupResult.Error {
        return when (e) {
            is DeepSeekParseException -> LookupResult.Error("词典数据解析失败，请重试。")
            is SocketTimeoutException -> LookupResult.Error("请求超时，请检查网络连接后重试。")
            is IOException -> LookupResult.Error("网络连接失败，请检查网络设置后重试。")
            is SerializationException -> LookupResult.Error("返回格式异常，解析失败，请重试。")
            is HttpException -> when (e.code()) {
                401 -> LookupResult.Error(
                    message = "DeepSeek API Key 无效或已过期，请前往设置页检查配置。",
                    isAuthError = true
                )
                402 -> LookupResult.Error("DeepSeek 账户余额不足，请检查 API 账户额度。")
                404 -> LookupResult.Error("API 接口地址或模型名称无效（HTTP 404），请检查设置。")
                429 -> LookupResult.Error("请求过于频繁，请稍后再试。")
                in 500..599 -> LookupResult.Error("DeepSeek 服务暂时繁忙（HTTP ${e.code()}），请稍后重试。")
                else -> LookupResult.Error("请求失败（HTTP ${e.code()}），请稍后重试。")
            }
            else -> LookupResult.Error("查询失败：${e.localizedMessage ?: "未知错误"}")
        }
    }

    fun decodeExamples(examplesJson: String): List<WordExample> {
        if (examplesJson.isBlank()) return emptyList()
        return try {
            json.decodeFromString<List<WordExample>>(examplesJson)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun encodeExamples(examples: List<WordExample>): String {
        val cleaned = examples
            .map { it.copy(jp = it.jp.trim(), cn = it.cn.trim()) }
            .filter { it.jp.isNotEmpty() || it.cn.isNotEmpty() }
        return json.encodeToString(cleaned)
    }
}

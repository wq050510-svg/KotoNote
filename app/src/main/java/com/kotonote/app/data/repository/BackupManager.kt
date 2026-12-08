package com.kotonote.app.data.repository

import androidx.room.withTransaction
import com.kotonote.app.data.local.KotoNoteDatabase
import com.kotonote.app.data.local.WordEntity
import com.kotonote.app.domain.model.BackupPayload
import com.kotonote.app.domain.model.BackupWordItem
import com.kotonote.app.domain.model.ImportResult
import com.kotonote.app.domain.model.normalizeSearchText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class BackupManager(
    private val database: KotoNoteDatabase
) {
    private val prettyJson = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    suspend fun exportWordsAsJson(): Pair<String, Int> = withContext(Dispatchers.IO) {
        val words = database.wordDao().getAllWordsOnce()
        val exportedAt = System.currentTimeMillis()
        val items = words.map { entity ->
            BackupWordItem(
                word = entity.word,
                hiragana = entity.hiragana,
                pitchAccent = entity.pitchAccent,
                meaning = entity.meaning,
                partOfSpeech = entity.partOfSpeech,
                categories = entity.categories,
                examplesJson = entity.examplesJson,
                usage = entity.usage,
                createdAt = entity.createdAt,
                isFavorite = entity.isFavorite,
                masteryLevel = entity.masteryLevel,
                reviewCount = entity.reviewCount,
                nextReviewAt = entity.nextReviewAt,
                lastReviewedAt = entity.lastReviewedAt
            )
        }
        val payload = BackupPayload(
            version = 2,
            exportedAt = exportedAt,
            words = items
        )
        prettyJson.encodeToString(payload) to words.size
    }

    suspend fun importWordsFromJson(rawJson: String): ImportResult = withContext(Dispatchers.IO) {
        val items = decodeItems(rawJson)
        database.withTransaction {
            val dao = database.wordDao()
            val existingKeys = dao.getAllWordsOnce()
                .map { dedupKey(it.word, it.hiragana) }
                .toMutableSet()

            val toInsert = mutableListOf<WordEntity>()
            var skippedDuplicates = 0

            for (item in items) {
                val cleanWord = item.word.trim()
                val cleanHiragana = item.hiragana.trim()
                if (cleanWord.isEmpty() || cleanHiragana.isEmpty()) continue

                val key = dedupKey(cleanWord, cleanHiragana)
                if (!existingKeys.add(key)) {
                    skippedDuplicates++
                    continue
                }

                toInsert.add(
                    WordEntity(
                        word = cleanWord,
                        hiragana = cleanHiragana,
                        pitchAccent = if (item.pitchAccent >= 0) item.pitchAccent else -1,
                        meaning = item.meaning.trim(),
                        partOfSpeech = item.partOfSpeech.trim(),
                        categories = item.categories.trim(),
                        examplesJson = item.examplesJson.ifBlank { "[]" },
                        usage = item.usage.trim(),
                        createdAt = if (item.createdAt > 0) item.createdAt else System.currentTimeMillis(),
                        isFavorite = item.isFavorite,
                        masteryLevel = item.masteryLevel.coerceIn(0, 2),
                        reviewCount = item.reviewCount.coerceAtLeast(0),
                        nextReviewAt = item.nextReviewAt.coerceAtLeast(0L),
                        lastReviewedAt = item.lastReviewedAt.coerceAtLeast(0L)
                    )
                )
            }

            if (toInsert.isNotEmpty()) {
                dao.insertWords(toInsert)
            }

            ImportResult(
                importedCount = toInsert.size,
                skippedDuplicateCount = skippedDuplicates
            )
        }
    }

    fun decodeItems(rawJson: String): List<BackupWordItem> {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            throw IllegalArgumentException("备份文件内容为空")
        }
        return if (trimmed.startsWith("[")) {
            prettyJson.decodeFromString<List<BackupWordItem>>(trimmed)
        } else {
            prettyJson.decodeFromString<BackupPayload>(trimmed).words
        }
    }

    private fun dedupKey(word: String, hiragana: String): Pair<String, String> {
        return word.trim().lowercase() to normalizeSearchText(hiragana)
    }
}

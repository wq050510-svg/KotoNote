package com.kotonote.app.domain.model

import kotlinx.serialization.Serializable

@Serializable
data class WordExample(
    val jp: String = "",
    val cn: String = ""
)

enum class MasteryLevel(val value: Int, val label: String) {
    NEW(0, "待学习"),
    LEARNING(1, "巩固中"),
    MASTERED(2, "已掌握");

    companion object {
        fun fromValue(value: Int): MasteryLevel {
            return entries.firstOrNull { it.value == value } ?: NEW
        }
    }
}

enum class ThemeMode(val key: String, val label: String) {
    SYSTEM("system", "跟随系统"),
    LIGHT("light", "和纸浅色"),
    DARK("dark", "墨韵深色");

    companion object {
        fun fromKey(key: String?): ThemeMode {
            return entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: SYSTEM
        }
    }
}

@Serializable
data class BackupWordItem(
    val word: String,
    val hiragana: String,
    val pitchAccent: Int = -1,
    val meaning: String = "",
    val partOfSpeech: String = "",
    val categories: String = "",
    val examplesJson: String = "[]",
    val usage: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val isFavorite: Boolean = false,
    val masteryLevel: Int = 0,
    val reviewCount: Int = 0,
    val nextReviewAt: Long = 0L,
    val lastReviewedAt: Long = 0L
)

@Serializable
data class BackupPayload(
    val version: Int = 2,
    val exportedAt: Long = System.currentTimeMillis(),
    val words: List<BackupWordItem> = emptyList()
)

data class ImportResult(
    val importedCount: Int,
    val skippedDuplicateCount: Int
)

fun parseCategoryTags(categories: String): List<String> {
    if (categories.isBlank()) return emptyList()
    return categories
        .split(',', '，', '、')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
}

fun joinCategoryTags(tags: List<String>): String {
    return tags
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .joinToString(",")
}

/**
 * Converts standard katakana (ァ..ヶ) to hiragana (ぁ..ゖ) while keeping ー intact
 * so search, deduplication, and pitch mora splitting match seamlessly.
 */
fun katakanaToHiragana(input: String): String {
    if (input.isEmpty()) return input
    val sb = StringBuilder(input.length)
    for (ch in input) {
        if (ch in '\u30A1'..'\u30F6') {
            sb.append((ch.code - 0x60).toChar())
        } else {
            sb.append(ch)
        }
    }
    return sb.toString()
}

fun normalizeSearchText(input: String): String {
    return katakanaToHiragana(input)
        .trim()
        .lowercase()
        .replace(Regex("[\\s　・]+"), "")
}

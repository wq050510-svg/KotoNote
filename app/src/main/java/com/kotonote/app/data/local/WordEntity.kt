package com.kotonote.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "words")
data class WordEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val word: String,
    val hiragana: String,
    val pitchAccent: Int = -1,
    val meaning: String,
    val partOfSpeech: String,
    val categories: String,
    val examplesJson: String,
    val usage: String,
    val createdAt: Long = System.currentTimeMillis(),
    val isFavorite: Boolean = false,
    val masteryLevel: Int = 0,
    val reviewCount: Int = 0,
    val nextReviewAt: Long = 0L,
    val lastReviewedAt: Long = 0L
)

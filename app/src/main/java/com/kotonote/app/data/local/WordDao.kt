package com.kotonote.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface WordDao {
    @Query("SELECT * FROM words ORDER BY createdAt DESC, id DESC")
    fun observeAllWords(): Flow<List<WordEntity>>

    @Query("SELECT * FROM words WHERE id = :id LIMIT 1")
    fun observeWordById(id: Long): Flow<WordEntity?>

    @Query("SELECT * FROM words WHERE id = :id LIMIT 1")
    suspend fun getWordByIdOnce(id: Long): WordEntity?

    @Query("SELECT * FROM words ORDER BY createdAt DESC, id DESC")
    suspend fun getAllWordsOnce(): List<WordEntity>

    @Query("SELECT * FROM words WHERE word = :word")
    suspend fun findByExactWord(word: String): List<WordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWord(word: WordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWords(words: List<WordEntity>): List<Long>

    @Update
    suspend fun updateWord(word: WordEntity)

    @Query("UPDATE words SET isFavorite = :isFavorite WHERE id = :id")
    suspend fun setFavorite(id: Long, isFavorite: Boolean)

    @Query(
        "UPDATE words SET masteryLevel = :masteryLevel, reviewCount = :reviewCount, " +
            "nextReviewAt = :nextReviewAt, lastReviewedAt = :lastReviewedAt WHERE id = :id"
    )
    suspend fun updateReviewProgress(
        id: Long,
        masteryLevel: Int,
        reviewCount: Int,
        nextReviewAt: Long,
        lastReviewedAt: Long
    )

    @Query("DELETE FROM words WHERE id = :id")
    suspend fun deleteWordById(id: Long)
}

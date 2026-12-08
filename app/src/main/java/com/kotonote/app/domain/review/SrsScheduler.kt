package com.kotonote.app.domain.review

import com.kotonote.app.data.local.WordEntity
import java.util.concurrent.TimeUnit

enum class ReviewRating(val label: String) {
    AGAIN("不认识"),
    HARD("有点模糊"),
    GOOD("已掌握")
}

object SrsScheduler {
    private val ONE_DAY_MS = TimeUnit.DAYS.toMillis(1)
    private val THREE_DAYS_MS = TimeUnit.DAYS.toMillis(3)
    private val SEVEN_DAYS_MS = TimeUnit.DAYS.toMillis(7)
    private val FOURTEEN_DAYS_MS = TimeUnit.DAYS.toMillis(14)

    fun applyReview(
        word: WordEntity,
        rating: ReviewRating,
        nowMillis: Long = System.currentTimeMillis()
    ): WordEntity {
        val nextCount = word.reviewCount + 1
        return when (rating) {
            ReviewRating.AGAIN -> word.copy(
                masteryLevel = 0,
                reviewCount = nextCount,
                nextReviewAt = nowMillis,
                lastReviewedAt = nowMillis
            )
            ReviewRating.HARD -> {
                val intervalMs = if (word.masteryLevel >= 1) ONE_DAY_MS * 2 else ONE_DAY_MS
                word.copy(
                    masteryLevel = 1,
                    reviewCount = nextCount,
                    nextReviewAt = nowMillis + intervalMs,
                    lastReviewedAt = nowMillis
                )
            }
            ReviewRating.GOOD -> {
                when (word.masteryLevel) {
                    0 -> word.copy(
                        masteryLevel = 1,
                        reviewCount = nextCount,
                        nextReviewAt = nowMillis + ONE_DAY_MS,
                        lastReviewedAt = nowMillis
                    )
                    1 -> word.copy(
                        masteryLevel = 2,
                        reviewCount = nextCount,
                        nextReviewAt = nowMillis + THREE_DAYS_MS,
                        lastReviewedAt = nowMillis
                    )
                    else -> {
                        val intervalMs = if (word.reviewCount >= 3) FOURTEEN_DAYS_MS else SEVEN_DAYS_MS
                        word.copy(
                            masteryLevel = 2,
                            reviewCount = nextCount,
                            nextReviewAt = nowMillis + intervalMs,
                            lastReviewedAt = nowMillis
                        )
                    }
                }
            }
        }
    }

    fun intervalHint(word: WordEntity, rating: ReviewRating): String {
        return when (rating) {
            ReviewRating.AGAIN -> "稍后再看"
            ReviewRating.HARD -> if (word.masteryLevel >= 1) "2天后" else "1天后"
            ReviewRating.GOOD -> when (word.masteryLevel) {
                0 -> "1天后"
                1 -> "3天后"
                else -> if (word.reviewCount >= 3) "14天后" else "7天后"
            }
        }
    }

    fun isDueForReview(word: WordEntity, nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (word.nextReviewAt <= 0L) {
            return word.masteryLevel < 2
        }
        return word.nextReviewAt <= nowMillis
    }
}

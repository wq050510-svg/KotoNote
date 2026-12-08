package com.kotonote.app

import com.kotonote.app.data.local.WordEntity
import com.kotonote.app.domain.review.ReviewRating
import com.kotonote.app.domain.review.SrsScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.TimeUnit

class SrsSchedulerTest {

    private val baseWord = WordEntity(
        id = 1L,
        word = "頑張る",
        hiragana = "がんばる",
        pitchAccent = 3,
        meaning = "努力",
        partOfSpeech = "五段自动词",
        categories = "日常动作",
        examplesJson = "[]",
        usage = "",
        createdAt = 1_000L
    )

    @Test
    fun `good progression advances mastery from new to learning to mastered`() {
        val t0 = 1_000_000L
        val afterFirst = SrsScheduler.applyReview(baseWord, ReviewRating.GOOD, t0)
        assertEquals(1, afterFirst.masteryLevel)
        assertEquals(1, afterFirst.reviewCount)
        assertEquals(t0 + TimeUnit.DAYS.toMillis(1), afterFirst.nextReviewAt)
        assertFalse(SrsScheduler.isDueForReview(afterFirst, t0 + TimeUnit.HOURS.toMillis(12)))
        assertTrue(SrsScheduler.isDueForReview(afterFirst, t0 + TimeUnit.DAYS.toMillis(1)))

        val t1 = t0 + TimeUnit.DAYS.toMillis(1)
        val afterSecond = SrsScheduler.applyReview(afterFirst, ReviewRating.GOOD, t1)
        assertEquals(2, afterSecond.masteryLevel)
        assertEquals(2, afterSecond.reviewCount)
        assertEquals(t1 + TimeUnit.DAYS.toMillis(3), afterSecond.nextReviewAt)

        val t2 = t1 + TimeUnit.DAYS.toMillis(3)
        val afterThird = SrsScheduler.applyReview(afterSecond, ReviewRating.GOOD, t2)
        assertEquals(2, afterThird.masteryLevel)
        assertEquals(t2 + TimeUnit.DAYS.toMillis(7), afterThird.nextReviewAt)
    }

    @Test
    fun `again rating resets mastery to new and keeps word due`() {
        val learned = baseWord.copy(masteryLevel = 2, reviewCount = 3, nextReviewAt = 500_000_000L)
        val now = 2_000_000L
        val updated = SrsScheduler.applyReview(learned, ReviewRating.AGAIN, now)
        assertEquals(0, updated.masteryLevel)
        assertEquals(4, updated.reviewCount)
        assertEquals(now, updated.nextReviewAt)
        assertTrue(SrsScheduler.isDueForReview(updated, now))
    }

    @Test
    fun `intervalHint reflects current mastery state`() {
        assertEquals("稍后再看", SrsScheduler.intervalHint(baseWord, ReviewRating.AGAIN))
        assertEquals("1天后", SrsScheduler.intervalHint(baseWord, ReviewRating.HARD))
        assertEquals("1天后", SrsScheduler.intervalHint(baseWord, ReviewRating.GOOD))
        assertEquals("3天后", SrsScheduler.intervalHint(baseWord.copy(masteryLevel = 1), ReviewRating.GOOD))
        assertEquals("14天后", SrsScheduler.intervalHint(baseWord.copy(masteryLevel = 2, reviewCount = 3), ReviewRating.GOOD))
    }
}

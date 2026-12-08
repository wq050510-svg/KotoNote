package com.kotonote.app

import com.kotonote.app.domain.pitch.PitchLevel
import com.kotonote.app.domain.pitch.calculateMoraPitches
import com.kotonote.app.domain.pitch.describePitchPattern
import com.kotonote.app.domain.pitch.formatPitchNumber
import com.kotonote.app.domain.pitch.splitIntoMorae
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PitchAccentLogicTest {

    @Test
    fun `splitIntoMorae handles small combining kana and long vowels`() {
        assertEquals(listOf("と", "う", "きょ", "う"), splitIntoMorae("とうきょう"))
        assertEquals(listOf("しゃ", "か", "い"), splitIntoMorae("しゃかい"))
        assertEquals(listOf("こ", "ー", "ひ", "ー"), splitIntoMorae("こーひー"))
        assertEquals(emptyList<String>(), splitIntoMorae("   "))
    }

    @Test
    fun `calculateMoraPitches computes heiban 0 correctly`() {
        val result = calculateMoraPitches(splitIntoMorae("さくら"), 0)
        assertEquals(listOf(PitchLevel.LOW, PitchLevel.HIGH, PitchLevel.HIGH), result.map { it.level })
        assertFalse(result[0].hasLeftTransition)
        assertTrue(result[1].hasLeftTransition)
        assertFalse(result[2].hasRightDrop)
    }

    @Test
    fun `calculateMoraPitches computes atamadaka 1 correctly`() {
        val result = calculateMoraPitches(splitIntoMorae("いのち"), 1)
        assertEquals(listOf(PitchLevel.HIGH, PitchLevel.LOW, PitchLevel.LOW), result.map { it.level })
        assertTrue(result[1].hasLeftTransition)
        assertFalse(result[2].hasRightDrop)
    }

    @Test
    fun `calculateMoraPitches computes odaka drop on last mora`() {
        val result = calculateMoraPitches(splitIntoMorae("ことば"), 3)
        assertEquals(listOf(PitchLevel.LOW, PitchLevel.HIGH, PitchLevel.HIGH), result.map { it.level })
        assertTrue(result[2].hasRightDrop)
    }

    @Test
    fun `formatPitchNumber and describePitchPattern format accurately`() {
        assertEquals("", formatPitchNumber(-1))
        assertEquals("⓪", formatPitchNumber(0))
        assertEquals("①", formatPitchNumber(1))
        assertEquals("④", formatPitchNumber(4))
        assertEquals("(21)", formatPitchNumber(21))

        assertEquals("平板型", describePitchPattern(3, 0))
        assertEquals("頭高型", describePitchPattern(3, 1))
        assertEquals("中高型", describePitchPattern(4, 2))
        assertEquals("尾高型", describePitchPattern(3, 3))
    }
}

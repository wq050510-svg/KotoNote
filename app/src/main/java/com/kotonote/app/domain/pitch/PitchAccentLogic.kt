package com.kotonote.app.domain.pitch

enum class PitchLevel {
    LOW,
    HIGH
}

data class MoraPitch(
    val mora: String,
    val level: PitchLevel,
    val hasLeftTransition: Boolean,
    val hasRightDrop: Boolean
)

private val SMALL_COMBINING_KANA = setOf(
    'ゃ', 'ゅ', 'ょ', 'ぁ', 'ぃ', 'ぅ', 'ぇ', 'ぉ', 'ゎ',
    'ャ', 'ュ', 'ョ', 'ァ', 'ィ', 'ゥ', 'ェ', 'ォ', 'ヮ'
)

fun splitIntoMorae(hiragana: String): List<String> {
    if (hiragana.isBlank()) return emptyList()
    val result = mutableListOf<String>()
    for (ch in hiragana) {
        if (ch.isWhitespace()) continue
        if (ch in SMALL_COMBINING_KANA && result.isNotEmpty()) {
            result[result.lastIndex] = result.last() + ch
        } else {
            result.add(ch.toString())
        }
    }
    return result
}

fun calculateMoraPitches(morae: List<String>, pitchAccent: Int): List<MoraPitch> {
    if (morae.isEmpty() || pitchAccent < 0) return emptyList()
    val length = morae.size
    val levels = List(length) { index ->
        when {
            pitchAccent == 0 -> if (index == 0) PitchLevel.LOW else PitchLevel.HIGH
            pitchAccent == 1 -> if (index == 0) PitchLevel.HIGH else PitchLevel.LOW
            length == 1 -> PitchLevel.HIGH
            else -> {
                val highEnd = minOf(pitchAccent - 1, length - 1)
                if (index in 1..highEnd) PitchLevel.HIGH else PitchLevel.LOW
            }
        }
    }

    return morae.mapIndexed { index, mora ->
        val level = levels[index]
        val hasLeftTransition = index > 0 && level != levels[index - 1]
        val hasRightDrop = index == length - 1 && pitchAccent > 0 && pitchAccent >= length
        MoraPitch(
            mora = mora,
            level = level,
            hasLeftTransition = hasLeftTransition,
            hasRightDrop = hasRightDrop
        )
    }
}

fun formatPitchNumber(pitchAccent: Int): String {
    if (pitchAccent < 0) return ""
    if (pitchAccent == 0) return "⓪"
    if (pitchAccent in 1..20) {
        return ('\u2460'.code + (pitchAccent - 1)).toChar().toString()
    }
    return "($pitchAccent)"
}

fun describePitchPattern(moraCount: Int, pitchAccent: Int): String {
    if (pitchAccent < 0 || moraCount <= 0) return ""
    return when {
        pitchAccent == 0 -> "平板型"
        pitchAccent == 1 -> "頭高型"
        pitchAccent >= moraCount -> "尾高型"
        else -> "中高型"
    }
}

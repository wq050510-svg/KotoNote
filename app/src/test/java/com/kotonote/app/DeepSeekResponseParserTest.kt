package com.kotonote.app

import com.kotonote.app.data.remote.DeepSeekParseException
import com.kotonote.app.data.remote.DeepSeekResponseParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DeepSeekResponseParserTest {

    private val parser = DeepSeekResponseParser()

    @Test
    fun `parses markdown wrapped json and normalizes katakana reading`() {
        val raw = """
            ```json
            {
              "word": "コーヒー",
              "hiragana": "コーヒー",
              "pitchAccent": "3",
              "meaning": "咖啡",
              "partOfSpeech": "名词",
              "categories": ["饮食", "日常"],
              "examples": [
                {"jp": "朝コーヒーを飲みます。", "cn": "早上喝咖啡。"},
                {"jp": "", "cn": ""}
              ],
              "usage": "常与飲む搭配。"
            }
            ```
        """.trimIndent()

        val entity = parser.parseToWordEntity(raw, "coffee", createdAt = 1234L)
        assertEquals("コーヒー", entity.word)
        assertEquals("こーひー", entity.hiragana)
        assertEquals(3, entity.pitchAccent)
        assertEquals("饮食,日常", entity.categories)
        assertEquals(1234L, entity.createdAt)
    }

    @Test
    fun `falls back to input word when dto word is blank`() {
        val raw = """
            {
              "word": "",
              "hiragana": "たべる",
              "pitchAccent": 2,
              "meaning": "吃",
              "partOfSpeech": "一段他动词",
              "categories": "饮食、日常动作"
            }
        """.trimIndent()

        val entity = parser.parseToWordEntity(raw, "食べる")
        assertEquals("食べる", entity.word)
        assertEquals("たべる", entity.hiragana)
        assertEquals(2, entity.pitchAccent)
        assertEquals("饮食,日常动作", entity.categories)
    }

    @Test
    fun `throws DeepSeekParseException on blank or broken payload`() {
        assertThrows(DeepSeekParseException::class.java) {
            parser.parseToWordEntity("   ", "桜")
        }
        assertThrows(DeepSeekParseException::class.java) {
            parser.parseToWordEntity("{not valid json}", "桜")
        }
    }
}

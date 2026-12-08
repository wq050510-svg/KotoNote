package com.kotonote.app

import com.kotonote.app.data.local.SettingsDataStore
import com.kotonote.app.data.remote.DeepSeekApiService
import com.kotonote.app.domain.model.BackupPayload
import com.kotonote.app.domain.model.BackupWordItem
import com.kotonote.app.domain.model.ThemeMode
import com.kotonote.app.domain.model.joinCategoryTags
import com.kotonote.app.domain.model.katakanaToHiragana
import com.kotonote.app.domain.model.normalizeSearchText
import com.kotonote.app.domain.model.parseCategoryTags
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class WordModelsAndSearchTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    @Test
    fun `katakanaToHiragana and normalizeSearchText handle mixed kana and spaces`() {
        assertEquals("さくら", katakanaToHiragana("サクラ"))
        assertEquals("こーひー", katakanaToHiragana("コーヒー"))
        assertEquals("とうきょう", normalizeSearchText("トウキョウ "))
        assertEquals("あるばいと", normalizeSearchText("アル・バイト　"))
    }

    @Test
    fun `category tag helpers split Chinese separators and deduplicate`() {
        val parsed = parseCategoryTags("饮食，日常动作、饮食 , 出行")
        assertEquals(listOf("饮食", "日常动作", "出行"), parsed)
        assertEquals("饮食,日常动作,出行", joinCategoryTags(parsed))
    }

    @Test
    fun `base url normalization and chat endpoint resolution handle variants`() {
        assertEquals(
            "https://api.deepseek.com/",
            SettingsDataStore.normalizeBaseUrl("api.deepseek.com")
        )
        assertEquals(
            "https://api.deepseek.com/chat/completions",
            DeepSeekApiService.buildChatCompletionsUrl("https://api.deepseek.com/")
        )
        assertEquals(
            "https://proxy.example.com/v1/chat/completions",
            DeepSeekApiService.buildChatCompletionsUrl("proxy.example.com/v1")
        )
        assertEquals(
            "https://proxy.example.com/v1/chat/completions",
            DeepSeekApiService.buildChatCompletionsUrl("https://proxy.example.com/v1/chat/completions")
        )
    }

    @Test
    fun `v1 backup json decodes cleanly with v2 defaults`() {
        val v1Json = """
            {
              "version": 1,
              "exportedAt": 1700000000000,
              "words": [
                {
                  "word": "桜",
                  "hiragana": "さくら",
                  "pitchAccent": 0,
                  "meaning": "樱花"
                }
              ]
            }
        """.trimIndent()

        val payload = json.decodeFromString<BackupPayload>(v1Json)
        assertEquals(1, payload.version)
        assertEquals(1, payload.words.size)
        val item: BackupWordItem = payload.words.first()
        assertEquals("桜", item.word)
        assertFalse(item.isFavorite)
        assertEquals(0, item.masteryLevel)
        assertEquals(0L, item.nextReviewAt)
    }

    @Test
    fun `theme mode resolves keys safely`() {
        assertEquals(ThemeMode.LIGHT, ThemeMode.fromKey("light"))
        assertEquals(ThemeMode.DARK, ThemeMode.fromKey("DARK"))
        assertEquals(ThemeMode.SYSTEM, ThemeMode.fromKey("unknown"))
    }
}

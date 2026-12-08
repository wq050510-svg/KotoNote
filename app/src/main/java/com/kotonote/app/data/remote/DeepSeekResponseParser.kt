package com.kotonote.app.data.remote

import com.kotonote.app.data.local.WordEntity
import com.kotonote.app.domain.model.joinCategoryTags
import com.kotonote.app.domain.model.katakanaToHiragana
import com.kotonote.app.domain.model.parseCategoryTags
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

class DeepSeekParseException(
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)

class DeepSeekResponseParser(
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }
) {

    fun parseToWordEntity(
        rawContent: String,
        fallbackInputWord: String,
        createdAt: Long = System.currentTimeMillis()
    ): WordEntity {
        val cleanedJson = stripMarkdownFence(rawContent)
        if (cleanedJson.isBlank()) {
            throw DeepSeekParseException("返回内容为空")
        }

        val dto = try {
            json.decodeFromString<DeepSeekWordDto>(cleanedJson)
        } catch (e: Exception) {
            throw DeepSeekParseException("无法解析返回的 JSON 数据", e)
        }

        val resolvedWord = dto.word.trim().ifEmpty { fallbackInputWord.trim() }
        val resolvedHiragana = katakanaToHiragana(
            dto.hiragana.trim().replace(Regex("[\\s　]+"), "")
        )

        if (resolvedWord.isEmpty() || resolvedHiragana.isEmpty()) {
            throw DeepSeekParseException("返回的单词或平假名读音缺失")
        }

        val pitchAccent = parsePitchAccent(dto.pitchAccent)
        val categories = parseCategories(dto.categories)
        val examples = dto.examples
            .map { it.copy(jp = it.jp.trim(), cn = it.cn.trim()) }
            .filter { it.jp.isNotEmpty() || it.cn.isNotEmpty() }

        return WordEntity(
            word = resolvedWord,
            hiragana = resolvedHiragana,
            pitchAccent = pitchAccent,
            meaning = dto.meaning.trim(),
            partOfSpeech = dto.partOfSpeech.trim(),
            categories = joinCategoryTags(categories),
            examplesJson = json.encodeToString(examples),
            usage = dto.usage.trim(),
            createdAt = createdAt
        )
    }

    private fun parsePitchAccent(element: JsonElement?): Int {
        val primitive = element as? JsonPrimitive ?: return -1
        val parsed = primitive.intOrNull ?: primitive.content.trim().toIntOrNull() ?: return -1
        return if (parsed >= 0) parsed else -1
    }

    private fun parseCategories(element: JsonElement?): List<String> {
        return when (element) {
            is JsonArray -> element.mapNotNull { item ->
                (item as? JsonPrimitive)?.content?.trim()?.takeIf { it.isNotEmpty() }
            }
            is JsonPrimitive -> parseCategoryTags(element.content)
            else -> emptyList()
        }
    }

    internal fun stripMarkdownFence(raw: String): String {
        var text = raw.trim()
        if (text.startsWith("```")) {
            val firstNewline = text.indexOf('\n')
            if (firstNewline != -1) {
                text = text.substring(firstNewline + 1)
            }
            if (text.endsWith("```")) {
                text = text.dropLast(3)
            }
            text = text.trim()
        }
        val firstBrace = text.indexOf('{')
        val lastBrace = text.lastIndexOf('}')
        if (firstBrace != -1 && lastBrace > firstBrace) {
            text = text.substring(firstBrace, lastBrace + 1)
        }
        return text
    }
}

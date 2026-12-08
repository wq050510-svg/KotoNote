package com.kotonote.app.data.remote

import com.kotonote.app.domain.model.WordExample
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

@Serializable
data class ChatCompletionRequest(
    val model: String = "deepseek-chat",
    val temperature: Double = 0.2,
    @SerialName("response_format")
    val responseFormat: ResponseFormat = ResponseFormat("json_object"),
    val messages: List<ChatMessage>
) {
    fun toJsonObject(maxTokens: Int? = null): JsonObject {
        val isReasoner = model.contains("reasoner", ignoreCase = true)
        return buildJsonObject {
            put("model", model)
            if (!isReasoner) {
                put("temperature", temperature)
                putJsonObject("response_format") {
                    put("type", responseFormat.type)
                }
            }
            if (maxTokens != null && maxTokens > 0) {
                put("max_tokens", maxTokens)
            }
            putJsonArray("messages") {
                messages.forEach { msg ->
                    add(
                        buildJsonObject {
                            put("role", msg.role)
                            put("content", msg.content)
                        }
                    )
                }
            }
        }
    }
}

fun buildConnectionTestRequest(model: String): JsonObject {
    val cleanModel = model.trim().ifEmpty { DeepSeekApiService.DEFAULT_MODEL }
    return buildJsonObject {
        put("model", cleanModel)
        put("max_tokens", 16)
        putJsonArray("messages") {
            add(
                buildJsonObject {
                    put("role", "user")
                    put("content", "Reply with OK")
                }
            )
        }
    }
}

@Serializable
data class ResponseFormat(
    val type: String
)

@Serializable
data class ChatMessage(
    val role: String,
    val content: String
)

@Serializable
data class ChatCompletionResponse(
    val choices: List<ChatChoice> = emptyList(),
    val model: String = ""
)

@Serializable
data class ChatChoice(
    val message: ChatMessage? = null
)

@Serializable
data class DeepSeekWordDto(
    val word: String = "",
    val hiragana: String = "",
    val pitchAccent: JsonElement? = null,
    val meaning: String = "",
    val partOfSpeech: String = "",
    val categories: JsonElement? = null,
    val examples: List<WordExample> = emptyList(),
    val usage: String = ""
)

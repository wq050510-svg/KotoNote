package com.kotonote.app.data.remote

import kotlinx.serialization.json.JsonObject
import retrofit2.http.Body
import retrofit2.http.Header
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.Url

interface DeepSeekApiService {

    @Headers("Content-Type: application/json")
    @POST
    suspend fun createChatCompletion(
        @Url url: String,
        @Header("Authorization") authorization: String,
        @Body request: JsonObject
    ): ChatCompletionResponse

    companion object {
        const val BASE_URL = "https://api.deepseek.com/"
        const val DEFAULT_MODEL = "deepseek-chat"

        fun buildChatCompletionsUrl(rawBaseUrl: String): String {
            val trimmed = rawBaseUrl.trim().ifEmpty { BASE_URL }
            val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "https://$trimmed"
            }
            val clean = withScheme.trimEnd('/')
            return if (clean.endsWith("/chat/completions")) {
                clean
            } else {
                "$clean/chat/completions"
            }
        }
    }
}

package com.kotonote.app.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.kotonote.app.data.remote.DeepSeekApiService
import com.kotonote.app.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "kotonote_settings"
)

data class AppSettings(
    val apiKey: String = "",
    val baseUrl: String = DeepSeekApiService.BASE_URL,
    val model: String = DeepSeekApiService.DEFAULT_MODEL,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val ttsSpeechRate: Float = 0.95f,
    val onlineTtsFallback: Boolean = true,
    val preferOnlineTts: Boolean = true,
    val autoPlayReviewAudio: Boolean = true
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val DEEPSEEK_API_KEY = stringPreferencesKey("deepseek_api_key")
        val DEEPSEEK_BASE_URL = stringPreferencesKey("deepseek_base_url")
        val DEEPSEEK_MODEL = stringPreferencesKey("deepseek_model")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val TTS_SPEECH_RATE = floatPreferencesKey("tts_speech_rate")
        val ONLINE_TTS_FALLBACK = booleanPreferencesKey("online_tts_fallback")
        val PREFER_ONLINE_TTS = booleanPreferencesKey("prefer_online_tts")
        val AUTO_PLAY_REVIEW_AUDIO = booleanPreferencesKey("auto_play_review_audio")
    }

    val settingsFlow: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            apiKey = prefs[Keys.DEEPSEEK_API_KEY]?.trim().orEmpty(),
            baseUrl = normalizeBaseUrl(prefs[Keys.DEEPSEEK_BASE_URL]),
            model = prefs[Keys.DEEPSEEK_MODEL]?.trim().orEmpty()
                .ifEmpty { DeepSeekApiService.DEFAULT_MODEL },
            themeMode = ThemeMode.fromKey(prefs[Keys.THEME_MODE]),
            ttsSpeechRate = (prefs[Keys.TTS_SPEECH_RATE] ?: 0.95f).coerceIn(0.6f, 1.4f),
            onlineTtsFallback = prefs[Keys.ONLINE_TTS_FALLBACK] ?: true,
            preferOnlineTts = prefs[Keys.PREFER_ONLINE_TTS] ?: true,
            autoPlayReviewAudio = prefs[Keys.AUTO_PLAY_REVIEW_AUDIO] ?: true
        )
    }

    val apiKeyFlow: Flow<String> = settingsFlow.map { it.apiKey }

    suspend fun getSettings(): AppSettings = settingsFlow.first()

    suspend fun getApiKey(): String = getSettings().apiKey

    suspend fun saveApiKey(apiKey: String) {
        val cleaned = apiKey.trim()
        context.settingsDataStore.edit { prefs ->
            if (cleaned.isEmpty()) {
                prefs.remove(Keys.DEEPSEEK_API_KEY)
            } else {
                prefs[Keys.DEEPSEEK_API_KEY] = cleaned
            }
        }
    }

    suspend fun saveApiConfig(apiKey: String, baseUrl: String, model: String) {
        val cleanKey = apiKey.trim()
        val cleanUrl = normalizeBaseUrl(baseUrl)
        val cleanModel = model.trim().ifEmpty { DeepSeekApiService.DEFAULT_MODEL }
        context.settingsDataStore.edit { prefs ->
            if (cleanKey.isEmpty()) {
                prefs.remove(Keys.DEEPSEEK_API_KEY)
            } else {
                prefs[Keys.DEEPSEEK_API_KEY] = cleanKey
            }
            prefs[Keys.DEEPSEEK_BASE_URL] = cleanUrl
            prefs[Keys.DEEPSEEK_MODEL] = cleanModel
        }
    }

    suspend fun saveThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.key
        }
    }

    suspend fun saveTtsSettings(
        speechRate: Float,
        onlineFallback: Boolean,
        preferOnlineTts: Boolean,
        autoPlayReviewAudio: Boolean
    ) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.TTS_SPEECH_RATE] = speechRate.coerceIn(0.6f, 1.4f)
            prefs[Keys.ONLINE_TTS_FALLBACK] = onlineFallback
            prefs[Keys.PREFER_ONLINE_TTS] = preferOnlineTts
            prefs[Keys.AUTO_PLAY_REVIEW_AUDIO] = autoPlayReviewAudio
        }
    }

    companion object {
        fun normalizeBaseUrl(raw: String?): String {
            val trimmed = raw?.trim().orEmpty()
            if (trimmed.isEmpty()) return DeepSeekApiService.BASE_URL
            val withScheme = if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
                trimmed
            } else {
                "https://$trimmed"
            }
            return if (withScheme.endsWith("/")) withScheme else "$withScheme/"
        }
    }
}

package com.kotonote.app.di

import android.content.Context
import com.kotonote.app.audio.JapaneseAudioPlayer
import com.kotonote.app.data.local.KotoNoteDatabase
import com.kotonote.app.data.local.SettingsDataStore
import com.kotonote.app.data.remote.DeepSeekApiService
import com.kotonote.app.data.remote.DeepSeekResponseParser
import com.kotonote.app.data.repository.BackupManager
import com.kotonote.app.data.repository.WordRepository
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        encodeDefaults = true
    }

    val database: KotoNoteDatabase by lazy {
        KotoNoteDatabase.create(appContext)
    }

    val settingsDataStore: SettingsDataStore by lazy {
        SettingsDataStore(appContext)
    }

    private val okHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private val deepSeekApiService: DeepSeekApiService by lazy {
        Retrofit.Builder()
            .baseUrl(DeepSeekApiService.BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json; charset=UTF-8".toMediaType()))
            .build()
            .create(DeepSeekApiService::class.java)
    }

    private val responseParser: DeepSeekResponseParser by lazy {
        DeepSeekResponseParser(json)
    }

    val wordRepository: WordRepository by lazy {
        WordRepository(
            wordDao = database.wordDao(),
            apiService = deepSeekApiService,
            settingsDataStore = settingsDataStore,
            responseParser = responseParser,
            json = json
        )
    }

    val backupManager: BackupManager by lazy {
        BackupManager(database)
    }

    val audioPlayer: JapaneseAudioPlayer by lazy {
        JapaneseAudioPlayer(
            context = appContext,
            okHttpClient = okHttpClient
        )
    }
}

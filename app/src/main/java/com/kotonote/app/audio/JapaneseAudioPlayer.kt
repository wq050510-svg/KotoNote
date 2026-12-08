package com.kotonote.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale

class JapaneseAudioPlayer(
    context: Context,
    private val okHttpClient: OkHttpClient
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val cacheDir = File(appContext.cacheDir, "tts_cache").apply { mkdirs() }

    private var tts: TextToSpeech? = null
    private var isSystemTtsReady = false
    private var hasTriedEngineScan = false
    private var mediaPlayer: MediaPlayer? = null
    private var activePlaybackJob: Job? = null

    private val _playingKey = MutableStateFlow<String?>(null)
    val playingKey: StateFlow<String?> = _playingKey.asStateFlow()

    init {
        initSystemTts(enginePackage = null)
    }

    private fun initSystemTts(enginePackage: String?) {
        tts?.shutdown()
        isSystemTtsReady = false

        val listener = TextToSpeech.OnInitListener { status ->
            val currentTts = tts ?: return@OnInitListener
            if (status == TextToSpeech.SUCCESS) {
                val jpSupport = currentTts.isLanguageAvailable(Locale.JAPAN)
                val jpnSupport = currentTts.isLanguageAvailable(Locale.JAPANESE)
                if (jpSupport >= TextToSpeech.LANG_AVAILABLE || jpnSupport >= TextToSpeech.LANG_AVAILABLE) {
                    currentTts.language = if (jpSupport >= TextToSpeech.LANG_AVAILABLE) {
                        Locale.JAPAN
                    } else {
                        Locale.JAPANESE
                    }
                    isSystemTtsReady = true
                } else if (!hasTriedEngineScan && enginePackage == null) {
                    hasTriedEngineScan = true
                    val candidateEngine = currentTts.engines
                        .map { it.name }
                        .firstOrNull { pkg ->
                            pkg.contains("google", ignoreCase = true) ||
                                pkg.contains("japan", ignoreCase = true)
                        }
                    if (candidateEngine != null) {
                        initSystemTts(candidateEngine)
                    }
                }
            }
        }

        tts = if (enginePackage != null) {
            TextToSpeech(appContext, listener, enginePackage)
        } else {
            TextToSpeech(appContext, listener)
        }

        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                if (_playingKey.value == utteranceId) {
                    _playingKey.value = null
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                if (_playingKey.value == utteranceId) {
                    _playingKey.value = null
                }
            }
        })
    }

    fun isOfflineJapaneseAvailable(): Boolean = isSystemTtsReady

    fun speak(
        text: String,
        key: String = text,
        speechRate: Float = 0.95f,
        useOnlineFallback: Boolean = true,
        preferOnline: Boolean = true,
        onError: ((String) -> Unit)? = null
    ) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return

        stop()
        _playingKey.value = key

        if (!preferOnline && trySpeakSystemTts(cleanText, key, speechRate)) {
            return
        }

        if (useOnlineFallback) {
            activePlaybackJob = scope.launch {
                val fileResult = withContext(Dispatchers.IO) {
                    fetchOrGetCachedAudio(cleanText)
                }
                fileResult.onSuccess { audioFile ->
                    playAudioFile(
                        file = audioFile,
                        key = key,
                        speechRate = speechRate,
                        onError = onError
                    )
                }.onFailure { err ->
                    if (trySpeakSystemTts(cleanText, key, speechRate)) {
                        return@onFailure
                    }
                    _playingKey.value = null
                    onError?.invoke("发音播放失败：${err.localizedMessage ?: "请检查网络连接"}")
                }
            }
            return
        }

        if (trySpeakSystemTts(cleanText, key, speechRate)) {
            return
        }

        _playingKey.value = null
        onError?.invoke("系统未安装日语语音引擎，可在设置中开启在线语音回退")
    }

    private fun trySpeakSystemTts(text: String, key: String, speechRate: Float): Boolean {
        if (!isSystemTtsReady) return false
        val engine = tts ?: return false
        engine.setSpeechRate(speechRate.coerceIn(0.6f, 1.4f))
        return engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, key) == TextToSpeech.SUCCESS
    }

    fun stop() {
        activePlaybackJob?.cancel()
        activePlaybackJob = null
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        releaseMediaPlayer()
        _playingKey.value = null
    }

    fun release() {
        stop()
        try {
            tts?.shutdown()
        } catch (_: Exception) {
        }
        tts = null
        isSystemTtsReady = false
    }

    private fun fetchOrGetCachedAudio(text: String): Result<File> {
        val cacheFile = File(cacheDir, "${sha256(text)}.mp3")
        if (cacheFile.exists() && cacheFile.length() > 128L) {
            cacheFile.setLastModified(System.currentTimeMillis())
            return Result.success(cacheFile)
        }

        return try {
            val encoded = URLEncoder.encode(text, Charsets.UTF_8.name())
            val request = Request.Builder()
                .url("https://dict.youdao.com/dictvoice?audio=$encoded&le=jap")
                .header("User-Agent", "KotoNote-Android/1.1")
                .build()

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return Result.failure(IllegalStateException("HTTP ${response.code}"))
                }
                val bytes = response.body?.bytes()
                if (bytes == null || bytes.size < 128) {
                    return Result.failure(IllegalStateException("音频内容为空"))
                }
                val tempFile = File(cacheDir, "${cacheFile.name}.tmp")
                tempFile.writeBytes(bytes)
                if (cacheFile.exists()) cacheFile.delete()
                if (!tempFile.renameTo(cacheFile)) {
                    cacheFile.writeBytes(bytes)
                    tempFile.delete()
                }
                pruneCacheIfNeeded()
                Result.success(cacheFile)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun playAudioFile(
        file: File,
        key: String,
        speechRate: Float,
        onError: ((String) -> Unit)?
    ) {
        releaseMediaPlayer()
        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .build()
                )
                setDataSource(file.absolutePath)
                setOnPreparedListener { mp ->
                    try {
                        mp.playbackParams = PlaybackParams().setSpeed(speechRate.coerceIn(0.6f, 1.4f))
                    } catch (_: Exception) {
                    }
                    mp.start()
                }
                setOnCompletionListener {
                    if (_playingKey.value == key) {
                        _playingKey.value = null
                    }
                    releaseMediaPlayer()
                }
                setOnErrorListener { _, _, _ ->
                    if (_playingKey.value == key) {
                        _playingKey.value = null
                    }
                    releaseMediaPlayer()
                    onError?.invoke("音频解码失败")
                    true
                }
                prepareAsync()
            }
            mediaPlayer = player
        } catch (e: Exception) {
            _playingKey.value = null
            releaseMediaPlayer()
            onError?.invoke("无法播放音频：${e.localizedMessage ?: "未知错误"}")
        }
    }

    private fun releaseMediaPlayer() {
        val player = mediaPlayer
        mediaPlayer = null
        if (player != null) {
            try {
                if (player.isPlaying) {
                    player.stop()
                }
            } catch (_: Exception) {
            }
            try {
                player.release()
            } catch (_: Exception) {
            }
        }
    }

    private fun pruneCacheIfNeeded() {
        val maxBytes = 20L * 1024L * 1024L
        val files = cacheDir.listFiles()?.filter { it.isFile } ?: return
        var total = files.sumOf { it.length() }
        if (total <= maxBytes) return

        for (file in files.sortedBy { it.lastModified() }) {
            if (total <= maxBytes) break
            val size = file.length()
            if (file.delete()) {
                total -= size
            }
        }
    }

    private fun sha256(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { byte -> "%02x".format(byte) }
    }
}

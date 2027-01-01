package com.qingyu.weather.tts

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.qingyu.weather.data.WeatherRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * 统一语音播报：默认系统 TTS（离线）；可选内置 mili-tts 精修音色（离线）或 Edge TTS（在线）。
 * 内置音色或 Edge 合成/播放失败时自动回退系统 TTS。
 * 所有公开方法都可在任意线程调用。
 */
object TtsPlayer {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var seq = 0

    private var systemTts: TextToSpeech? = null
    private var mediaPlayer: MediaPlayer? = null
    private var ringtone: Ringtone? = null
    private var pendingDone: (() -> Unit)? = null

    fun speak(
        context: Context,
        text: String,
        asAlarm: Boolean = false,
        onDone: (() -> Unit)? = null
    ) {
        start(context, text, usageAlarm = asAlarm, ringtoneFallback = asAlarm, onDone = onDone)
    }

    /** 极端天气 / 地震速报语音：走闹钟音量，不触发兜底铃声，失败则静默跳过。 */
    fun speakAlert(context: Context, text: String, onDone: (() -> Unit)? = null) {
        start(context, text, usageAlarm = true, ringtoneFallback = false, onDone = onDone)
    }

    private fun start(
        context: Context,
        text: String,
        usageAlarm: Boolean,
        ringtoneFallback: Boolean,
        onDone: (() -> Unit)?
    ) {
        val app = context.applicationContext
        val clean = text.trim().ifEmpty { "你好" }
        mainHandler.post {
            seq++
            val mySeq = seq
            stopPlaybackOnly()
            pendingDone = onDone
            val repo = WeatherRepository(app)
            val engine = EdgeTtsOptions.normalizeEngine(repo.getTtsEngine())
            if (engine == EdgeTtsOptions.ENGINE_MILI) {
                val miliVoice = EdgeTtsOptions.normalizeMiliVoice(repo.getTtsMiliVoice())
                speakMili(app, clean, miliVoice, usageAlarm, ringtoneFallback, mySeq)
            } else if (engine == EdgeTtsOptions.ENGINE_EDGE) {
                val edgeVoice = EdgeTtsOptions.voiceForLanguage(
                    repo.getTtsVoice(),
                    com.qingyu.weather.i18n.I18n.isEnglish
                )
                speakEdge(app, clean, edgeVoice, usageAlarm, ringtoneFallback, mySeq)
            } else {
                speakSystem(app, clean, usageAlarm, ringtoneFallback, mySeq)
            }
        }
    }

    fun stop() {
        seq++
        mainHandler.post { stopPlaybackOnly() }
    }

    private fun stopPlaybackOnly() {
        pendingDone = null
        systemTts?.let { t ->
            runCatching { t.stop() }
            runCatching { t.shutdown() }
        }
        systemTts = null
        mediaPlayer?.let { mp ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        mediaPlayer = null
        ringtone?.let { r -> runCatching { if (r.isPlaying) r.stop() } }
        ringtone = null
    }

    private fun finish(mySeq: Int) {
        if (mySeq != seq) return
        val cb = pendingDone
        stopPlaybackOnly()
        cb?.invoke()
    }

    private fun audioAttributes(asAlarm: Boolean): AudioAttributes =
        AudioAttributes.Builder()
            .setUsage(if (asAlarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

    private fun speakMili(
        app: Context,
        text: String,
        voice: String,
        usageAlarm: Boolean,
        ringtoneFallback: Boolean,
        mySeq: Int
    ) {
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                runCatching { MiliTtsEngine.synthesize(app, text, voice) }.getOrNull()
            }
            if (mySeq != seq) return@launch
            if (file != null) {
                playFile(app, file, text, usageAlarm, ringtoneFallback, mySeq)
            } else {
                speakSystem(app, text, usageAlarm, ringtoneFallback, mySeq)
            }
        }
    }

    private fun speakEdge(
        app: Context,
        text: String,
        voice: String,
        usageAlarm: Boolean,
        ringtoneFallback: Boolean,
        mySeq: Int
    ) {
        scope.launch {
            val file = withContext(Dispatchers.IO) {
                runCatching { EdgeTtsClient.synthesize(app, text, voice) }.getOrNull()
            }
            if (mySeq != seq) return@launch
            if (file != null) {
                playFile(app, file, text, usageAlarm, ringtoneFallback, mySeq)
            } else {
                speakSystem(app, text, usageAlarm, ringtoneFallback, mySeq)
            }
        }
    }

    private fun playFile(
        app: Context,
        file: java.io.File,
        fallbackText: String,
        usageAlarm: Boolean,
        ringtoneFallback: Boolean,
        mySeq: Int
    ) {
        try {
            val mp = MediaPlayer()
            mediaPlayer = mp
            mp.setAudioAttributes(audioAttributes(usageAlarm))
            mp.setDataSource(file.absolutePath)
            mp.setOnCompletionListener {
                mainHandler.post { finish(mySeq) }
            }
            mp.setOnErrorListener { _, _, _ ->
                mainHandler.post {
                    if (mySeq == seq) {
                        mediaPlayer?.release()
                        mediaPlayer = null
                        speakSystem(app, fallbackText, usageAlarm, ringtoneFallback, mySeq)
                    }
                }
                true
            }
            mp.prepare()
            mp.start()
        } catch (_: Exception) {
            if (mySeq == seq) {
                mediaPlayer?.release()
                mediaPlayer = null
                speakSystem(app, fallbackText, usageAlarm, ringtoneFallback, mySeq)
            }
        }
    }

    private fun speakSystem(
        app: Context,
        text: String,
        usageAlarm: Boolean,
        ringtoneFallback: Boolean,
        mySeq: Int
    ) {
        var ttsRef: TextToSpeech? = null
        val listener = object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}

            override fun onDone(utteranceId: String?) {
                mainHandler.post { finish(mySeq) }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                mainHandler.post { fallback(app, ringtoneFallback, mySeq) }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                mainHandler.post { fallback(app, ringtoneFallback, mySeq) }
            }
        }
        val engine = TextToSpeech(app) { status ->
            mainHandler.post {
                if (mySeq != seq) {
                    runCatching { ttsRef?.shutdown() }
                    return@post
                }
                val t = ttsRef
                if (status != TextToSpeech.SUCCESS || t == null) {
                    fallback(app, ringtoneFallback, mySeq)
                    return@post
                }
                val english = com.qingyu.weather.i18n.I18n.isEnglish
                var lang = t.setLanguage(if (english) Locale.ENGLISH else Locale.SIMPLIFIED_CHINESE)
                if (lang == TextToSpeech.LANG_MISSING_DATA || lang == TextToSpeech.LANG_NOT_SUPPORTED) {
                    lang = t.setLanguage(if (english) Locale.US else Locale.CHINA)
                }
                if (lang == TextToSpeech.LANG_MISSING_DATA || lang == TextToSpeech.LANG_NOT_SUPPORTED) {
                    fallback(app, ringtoneFallback, mySeq)
                    return@post
                }
                t.setAudioAttributes(audioAttributes(usageAlarm))
                t.setOnUtteranceProgressListener(listener)
                val ret = t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "qingyu_$mySeq")
                if (ret == TextToSpeech.ERROR) fallback(app, ringtoneFallback, mySeq)
            }
        }
        ttsRef = engine
        systemTts = engine
    }

    /** 系统 TTS 不可用时的兜底：闹钟响默认闹铃 6 秒；普通通知不额外发声。 */
    private fun fallback(app: Context, ringtoneFallback: Boolean, mySeq: Int) {
        if (mySeq != seq) return
        systemTts?.let { runCatching { it.shutdown() } }
        systemTts = null
        if (!ringtoneFallback) {
            finish(mySeq)
            return
        }
        try {
            val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            val r = RingtoneManager.getRingtone(app, uri)
            if (r == null) {
                finish(mySeq)
                return
            }
            r.audioAttributes = audioAttributes(true)
            ringtone = r
            r.play()
            mainHandler.postDelayed({ finish(mySeq) }, 6000)
        } catch (_: Exception) {
            finish(mySeq)
        }
    }
}
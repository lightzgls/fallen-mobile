package com.fallen.platform.tts

import android.content.Context
import com.fallen.data.local.dictionary.offline
import android.content.Intent
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.speech.tts.TextToSpeech.Engine
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.fallen.domain.port.SpeechPlayer
import com.fallen.domain.port.SpeechConfiguration
import com.fallen.domain.model.Word
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Device speech with explicit UK/US voices and cancellation of stale card requests. */
class TtsSpeechPlayer internal constructor(context: Context, private val onUtteranceDone: (() -> Unit)?) : SpeechPlayer {
    constructor(context: Context) : this(context, null)

    private enum class State { IDLE, INITIALIZING, READY, FAILED, CLOSED }

    private val generation = AtomicLong(0)
    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var pendingSpeech: (() -> Unit)? = null
    private var initAttempt = 0
    private var enginePackage: String? = null
    @Volatile private var state = State.IDLE
    private val playback = MutableStateFlow(false)
    override val speaking = playback.asStateFlow()
    private val startup = MutableStateFlow(false)
    override val initializing = startup.asStateFlow()
    @Volatile private var engine: TextToSpeech? = null
    private val missingVoice = "Chưa có giọng tiếng Anh. Hãy tải giọng đọc trong cài đặt Chuyển văn bản thành giọng nói của Android."
    private val errors = mutableMapOf<String, (String) -> Unit>()

    internal fun prepare() {
        if (state == State.IDLE) connect()
    }

    private fun connect() {
        state = State.INITIALIZING
        startup.value = true
        val preferred = Settings.Secure.getString(appContext.contentResolver, Settings.Secure.TTS_DEFAULT_SYNTH)
        val installed = appContext.packageManager.queryIntentServices(Intent(Engine.INTENT_ACTION_TTS_SERVICE), 0)
            .map { it.serviceInfo.packageName }
        connect((listOfNotNull(preferred) + installed + listOf(null)).distinct().iterator())
    }

    private fun connect(candidates: Iterator<String?>) {
        val candidate = candidates.next()
        val attempt = ++initAttempt
        enginePackage = candidate
        engine = TextToSpeech(appContext, { status -> main.post { initialize(attempt, status, candidates) } }, candidate)
        main.postDelayed({ initialize(attempt, TextToSpeech.ERROR, candidates) }, 6_000)
    }

    private fun initialize(attempt: Int, status: Int, candidates: Iterator<String?>) {
        if (state != State.INITIALIZING || attempt != initAttempt) return
        val tts = engine ?: return
        if (status == TextToSpeech.SUCCESS) {
            tts.setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build())
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {
                    synchronized(errors) {
                        if (errors.containsKey(utteranceId)) playback.value = true
                    }
                }

                override fun onStop(utteranceId: String?, interrupted: Boolean) {
                    finish(utteranceId)
                }

                override fun onDone(utteranceId: String?) {
                    if (utteranceId == null) return
                    val completed = finish(utteranceId) != null
                    if (completed) onUtteranceDone?.invoke()
                }

                override fun onError(utteranceId: String?) {
                    reportFailure(utteranceId, "Phát âm thất bại.")
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    val message = if (errorCode == TextToSpeech.ERROR_NOT_INSTALLED_YET) missingVoice
                        else "Phát âm thất bại (mã $errorCode)."
                    reportFailure(utteranceId, message)
                }
            })
            state = State.READY
        } else {
            tts.shutdown()
            engine = null
            if (candidates.hasNext()) {
                connect(candidates)
                return
            }
            state = State.FAILED
        }
        startup.value = false
        val pending = pendingSpeech
        pendingSpeech = null
        pending?.invoke()
    }

    override fun configuration(british: Boolean, slow: Boolean): SpeechConfiguration? {
        prepare()
        val tts = engine ?: return null
        if (state != State.READY) return null
        val locale = if (british) Locale.UK else Locale.US
        val voice = exactInstalledVoice(tts, locale) ?: return null
        val engineId = enginePackage ?: tts.defaultEngine ?: return null
        return SpeechConfiguration(locale.toLanguageTag(), engineId, voice.name, if (slow) 0.75f else 1f)
    }

    override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) {
        prepare()
        if (state == State.FAILED) connect()
        if (state == State.INITIALIZING) {
            pendingSpeech = {
                if (state == State.READY) speak(word, british, slow, onError)
                else onError("Không thể kết nối dịch vụ phát âm trên Android.")
            }
            return
        }
        val requestToken = generation.incrementAndGet()
        val tts = engine
        resetPlayback()
        tts?.stop()
        if (state != State.READY || tts == null) {
            onError("Không thể khởi tạo trình đọc văn bản của Android.")
            return
        }
        val locale = if (british) Locale.UK else Locale.US
        val voiceSelected = englishVoices(tts, locale).any { tts.setVoice(it) == TextToSpeech.SUCCESS }
        if (!voiceSelected && tts.setLanguage(locale) < TextToSpeech.LANG_AVAILABLE &&
            tts.setLanguage(Locale.ENGLISH) < TextToSpeech.LANG_AVAILABLE) {
            onError(missingVoice)
            return
        }
        tts.setSpeechRate(if (slow) 0.75f else 1.0f)
        val text = word.speechText.trim().ifEmpty { word.spelling.trim() }
        if (text.isEmpty()) {
            onError("Không có nội dung để phát âm.")
            return
        }
        val utteranceId = "fallen-${requestToken}-${word.id.hashCode()}"
        synchronized(errors) { errors[utteranceId] = { message ->
            if (generation.get() == requestToken && state == State.READY) onError(message)
        } }
        if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId) != TextToSpeech.SUCCESS) {
            finish(utteranceId)
            onError("Không thể bắt đầu phát âm.")
        }
    }

    override fun stop() {
        pendingSpeech = null
        generation.incrementAndGet()
        resetPlayback()
        if (state == State.READY) engine?.stop()
    }

    override fun close() {
        pendingSpeech = null
        generation.incrementAndGet()
        state = State.CLOSED
        startup.value = false
        resetPlayback()
        engine?.let {
            it.stop()
            it.shutdown()
        }
        engine = null
    }

    private fun exactInstalledVoice(tts: TextToSpeech, wanted: Locale): Voice? =
        englishVoices(tts, wanted).firstOrNull { it.locale.country == wanted.country && !it.isNetworkConnectionRequired }

    private fun englishVoices(tts: TextToSpeech, wanted: Locale): List<Voice> =
        tts.voices.orEmpty()
            .filterNot { it.isNetworkConnectionRequired && appContext.offline() }
            .filter { it.locale.language == wanted.language && Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
            .sortedWith(compareBy<Voice> { it.isNetworkConnectionRequired }
                .thenBy { it.locale.country != wanted.country }
                .thenByDescending { it.quality }.thenBy { it.latency }.thenBy { it.name })

    private fun resetPlayback() = synchronized(errors) {
        errors.clear()
        playback.value = false
    }

    private fun finish(id: String?) = synchronized(errors) {
        errors.remove(id)?.also { playback.value = false }
    }

    private fun reportFailure(utteranceId: String?, message: String) {
        if (utteranceId == null) return
        val callback = finish(utteranceId)
        callback?.invoke(message)
    }
}

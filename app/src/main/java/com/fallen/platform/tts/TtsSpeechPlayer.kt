package com.fallen.platform.tts

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.fallen.domain.port.SpeechPlayer
import com.fallen.domain.port.SpeechConfiguration
import com.fallen.domain.model.Word
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/** Device speech with explicit UK/US voices and cancellation of stale card requests. */
class TtsSpeechPlayer(context: Context) : SpeechPlayer {
    private enum class State { INITIALIZING, READY, FAILED, CLOSED }

    private val generation = AtomicLong(0)
    @Volatile private var state = State.INITIALIZING
    @Volatile private var engine: TextToSpeech? = null
    @Volatile private var initFailure = "Không thể sử dụng chức năng phát âm trên thiết bị này."
    private val errors = mutableMapOf<String, (String) -> Unit>()

    init {
        val appContext = context.applicationContext
        TextToSpeech(appContext) { status ->
            if (state == State.CLOSED) return@TextToSpeech
            if (status != TextToSpeech.SUCCESS) {
                state = State.FAILED
                initFailure = "Không thể khởi tạo chức năng phát âm."
                return@TextToSpeech
            }
            val tts = engine ?: return@TextToSpeech
            state = State.READY
            tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit

                override fun onDone(utteranceId: String?) {
                    if (utteranceId != null) synchronized(errors) { errors.remove(utteranceId) }
                }

                override fun onError(utteranceId: String?) {
                    reportFailure(utteranceId, "Phát âm thất bại.")
                }

                override fun onError(utteranceId: String?, errorCode: Int) {
                    reportFailure(utteranceId, "Phát âm thất bại (mã $errorCode).")
                }
            })
        }.also { engine = it }
    }

    override fun configuration(british: Boolean, slow: Boolean): SpeechConfiguration? {
        val tts = engine ?: return null
        if (state != State.READY) return null
        val locale = if (british) Locale.UK else Locale.US
        val voice = exactInstalledVoice(tts, locale) ?: return null
        val engineId = tts.defaultEngine ?: return null
        return SpeechConfiguration(locale.toLanguageTag(), engineId, voice.name, if (slow) 0.75f else 1f)
    }

    override fun speak(word: Word, british: Boolean, slow: Boolean, onError: (String) -> Unit) {
        val requestToken = generation.incrementAndGet()
        val tts = engine
        tts?.stop()
        if (state != State.READY || tts == null) {
            onError(if (state == State.INITIALIZING) "Chức năng phát âm đang khởi tạo. Vui lòng thử lại." else initFailure)
            return
        }
        val locale = if (british) Locale.UK else Locale.US
        val voice = exactInstalledVoice(tts, locale)
        if (voice == null) {
            onError("Thiết bị chưa cài giọng tiếng Anh ${if (british) "Anh" else "Mỹ"}.")
            return
        }
        val result = tts.setVoice(voice)
        if (result != TextToSpeech.SUCCESS) {
            onError("Không thể chọn giọng phát âm tiếng Anh đã yêu cầu.")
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
            synchronized(errors) { errors.remove(utteranceId) }
            onError("Không thể bắt đầu phát âm.")
        }
    }

    override fun stop() {
        generation.incrementAndGet()
        synchronized(errors) { errors.clear() }
        engine?.stop()
    }

    override fun close() {
        generation.incrementAndGet()
        state = State.CLOSED
        synchronized(errors) { errors.clear() }
        engine?.let {
            it.stop()
            it.shutdown()
        }
        engine = null
    }

    private fun exactInstalledVoice(tts: TextToSpeech, wanted: Locale): Voice? {
        val localeAvailable = tts.isLanguageAvailable(wanted) >= TextToSpeech.LANG_COUNTRY_AVAILABLE
        if (!localeAvailable) return null
        return tts.voices
            ?.asSequence()
            ?.filter { voice ->
                voice.locale.language == wanted.language && voice.locale.country == wanted.country &&
                    !voice.isNetworkConnectionRequired
            }
            ?.sortedWith(compareByDescending<Voice> { it.quality }.thenBy { it.latency }.thenBy { it.name })
            ?.firstOrNull()
    }

    private fun reportFailure(utteranceId: String?, message: String) {
        if (utteranceId == null) return
        val callback = synchronized(errors) { errors.remove(utteranceId) }
        callback?.invoke(message)
    }
}

package app.muse.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** Приглушает музыку на время команды и отвечает голосом. */
class Feedback(context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val attributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANT)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(attributes).setOnAudioFocusChangeListener { }.build()

    /** Пока Muse говорит, её саму не слушаем. */
    @Volatile var speaking = false
        private set
    private var ready = false
    private val tts: TextToSpeech = TextToSpeech(context) { status ->
        ready = status == TextToSpeech.SUCCESS && setUp()
    }

    private fun setUp(): Boolean {
        tts.setAudioAttributes(attributes)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit
            override fun onDone(id: String?) = finished()
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) = finished()
            override fun onStop(id: String?, interrupted: Boolean) = finished()
        })
        return tts.setLanguage(Locale.forLanguageTag("ru-RU")) >= TextToSpeech.LANG_AVAILABLE
    }

    fun duck() {
        audio.requestAudioFocus(focus)
    }

    fun release() {
        if (!speaking) audio.abandonAudioFocusRequest(focus)
    }

    fun say(text: String) {
        if (!ready) return release()
        speaking = true
        duck()
        if (tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "muse") != TextToSpeech.SUCCESS) finished()
    }

    private fun finished() {
        speaking = false
        release()
    }

    fun close() {
        release()
        tts.shutdown()
    }
}

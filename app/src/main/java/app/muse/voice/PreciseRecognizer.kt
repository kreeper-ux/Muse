package app.muse.voice

import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread
import kotlin.coroutines.resume

/**
 * Второе мнение для названий песен: отдаёт уже записанную команду системному распознаванию.
 * Имена артистов на английском офлайн-модель не знает. Если не вышло, возвращает null и работает офлайн-текст.
 */
class PreciseRecognizer(private val context: Context) {
    suspend fun recognize(pcm: ShortArray): String? {
        if (Build.VERSION.SDK_INT < 33 || !SpeechRecognizer.isRecognitionAvailable(context)) return null
        return withContext(Dispatchers.Main) {
            var recognizer: SpeechRecognizer? = null
            var input: ParcelFileDescriptor? = null
            try {
                withTimeoutOrNull(5000) {
                    suspendCancellableCoroutine { done ->
                        val (read, write) = ParcelFileDescriptor.createPipe()
                        input = read
                        thread(name = "muse-pcm") {
                            runCatching {
                                ParcelFileDescriptor.AutoCloseOutputStream(write).use { it.write(bytes(pcm)) }
                            }
                        }
                        val r = SpeechRecognizer.createSpeechRecognizer(context)
                        recognizer = r
                        r.setRecognitionListener(object : RecognitionListener {
                            private fun answer(text: String?) { if (done.isActive) done.resume(text) }
                            override fun onResults(results: Bundle) =
                                answer(results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull())
                            override fun onError(error: Int) = answer(null)
                            override fun onReadyForSpeech(params: Bundle?) = Unit
                            override fun onBeginningOfSpeech() = Unit
                            override fun onRmsChanged(rmsdB: Float) = Unit
                            override fun onBufferReceived(buffer: ByteArray?) = Unit
                            override fun onEndOfSpeech() = Unit
                            override fun onPartialResults(partialResults: Bundle?) = Unit
                            override fun onEvent(eventType: Int, params: Bundle?) = Unit
                        })
                        r.startListening(
                            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ru-RU")
                                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, read)
                                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, VoiceEngine.RATE),
                        )
                    }
                }
            } catch (_: Exception) {
                null
            } finally {
                runCatching { recognizer?.destroy() }
                runCatching { input?.close() }
            }
        }
    }

    /** Полсекунды тишины в конце помогают понять, что фраза закончилась. */
    private fun bytes(pcm: ShortArray): ByteArray =
        ByteBuffer.allocate((pcm.size + VoiceEngine.RATE / 2) * 2).order(ByteOrder.LITTLE_ENDIAN)
            .apply { asShortBuffer().put(pcm) }.array()
}

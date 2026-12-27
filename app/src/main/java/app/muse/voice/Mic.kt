package app.muse.voice

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlin.concurrent.thread
import kotlin.math.sqrt

/** Микрофон телефона: отдаёт звук кусками по 0,1 с в отдельном потоке. */
class Mic(private val context: Context, private val onData: (ShortArray, Int, Float) -> Unit) {
    private class Session { @Volatile var active = true }

    private var session: Session? = null
    val running get() = session != null

    @SuppressLint("MissingPermission")
    fun start(): Boolean {
        if (running) return true
        val chunk = VoiceEngine.RATE / 10
        val min = AudioRecord.getMinBufferSize(VoiceEngine.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val record = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION, VoiceEngine.RATE, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(min, chunk * 2 * 10),
            )
        }.getOrNull() ?: return false
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            return false
        }
        // Только микрофон телефона: иначе колонка может уйти в режим звонка и звук станет плоским
        context.getSystemService(AudioManager::class.java).getDevices(AudioManager.GET_DEVICES_INPUTS)
            .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_MIC }?.let { record.preferredDevice = it }

        val own = Session()
        session = own
        thread(name = "muse-mic", priority = Thread.MAX_PRIORITY) {
            val buffer = ShortArray(chunk)
            runCatching { record.startRecording() }
            while (own.active) {
                val n = record.read(buffer, 0, chunk)
                if (n < 0) break
                if (n == 0) continue
                var sum = 0.0
                for (i in 0 until n) sum += buffer[i].toDouble() * buffer[i]
                onData(buffer, n, (sqrt(sum / n) / 6000).toFloat().coerceIn(0f, 1f))
            }
            runCatching { record.stop() }
            record.release()
        }
        return true
    }

    fun stop() {
        session?.active = false
        session = null
    }
}

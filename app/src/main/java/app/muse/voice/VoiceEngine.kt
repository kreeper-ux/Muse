package app.muse.voice

import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer

/**
 * Слушает поток 16 кГц: сначала ждёт имя (маленький словарь), потом записывает команду (весь словарь).
 * Не знает про микрофон, поэтому проверяется записями.
 */
class VoiceEngine(model: Model, private val listener: Listener) : AutoCloseable {
    interface Listener {
        fun onWake()
        fun onPartial(text: String)
        /** pcm: запись команды без имени. Пустой text: после имени ничего не сказали. */
        fun onCommand(text: String, pcm: ShortArray)
    }

    private val wake = Recognizer(model, RATE.toFloat(), Wake.grammar).apply {
        setWords(true)
        setPartialWords(true)
    }
    private val free = Recognizer(model, RATE.toFloat())

    private val history = ShortArray(RATE * 4)
    private var historySize = 0
    private var wakeSamples = 0L

    private var command: PcmBuffer? = null
    private var partial = ""
    private var quietSamples = 0

    val listening get() = command != null

    /** Команда сразу, без имени: по кнопке. */
    fun startCommand() {
        if (command != null) return
        begin(ShortArray(0))
    }

    fun cancel() {
        command = null
        restartWake()
    }

    fun feed(data: ShortArray, size: Int = data.size) {
        if (command != null) return feedCommand(data, size)
        remember(data, size)
        val closed = wake.acceptWaveForm(data, size)
        wakeSamples += size
        val end = Wake.end(if (closed) wake.result else wake.partialResult) ?: return
        // Всё, что успели сказать после имени, уже относится к команде
        val tail = (wakeSamples - (end * RATE).toLong()).toInt().coerceIn(0, historySize)
        begin(history.copyOfRange(historySize - tail, historySize))
    }

    private fun begin(tail: ShortArray) {
        free.reset()
        partial = ""
        quietSamples = 0
        command = PcmBuffer()
        listener.onWake()
        if (tail.isNotEmpty()) feedCommand(tail, tail.size)
    }

    private fun feedCommand(data: ShortArray, size: Int) {
        val pcm = command ?: return
        pcm.add(data, size)
        val closed = free.acceptWaveForm(data, size)
        val text = if (closed) field(free.result, "text") else field(free.partialResult, "partial")
        if (closed && text.isNotEmpty()) return finish(text)

        if (text.isNotEmpty() && text != partial) {
            partial = text
            quietSamples = 0
            listener.onPartial(text)
        } else {
            quietSamples += size
        }
        // Под музыку тишины не бывает, поэтому конец фразы ловим ещё и по тому, что текст перестал меняться
        val done = if (partial.isEmpty()) pcm.size > RATE * WAIT_SECONDS else quietSamples > RATE * PAUSE_SECONDS
        if (done || pcm.size > RATE * MAX_SECONDS) finish(field(free.finalResult, "text"))
    }

    private fun finish(text: String) {
        val pcm = command?.toArray() ?: return
        command = null
        restartWake()
        listener.onCommand(text, pcm)
    }

    private fun restartWake() {
        // Счёт времени у распознавания сквозной, reset его не обнуляет, поэтому wakeSamples тоже не трогаем
        wake.reset()
        historySize = 0
    }

    private fun remember(data: ShortArray, size: Int) {
        val overflow = historySize + size - history.size
        if (overflow > 0) {
            history.copyInto(history, 0, overflow, historySize)
            historySize -= overflow
        }
        data.copyInto(history, historySize, 0, size)
        historySize += size
    }

    override fun close() {
        wake.close()
        free.close()
    }

    private fun field(json: String, name: String) = JSONObject(json).optString(name).trim()

    private class PcmBuffer {
        private var data = ShortArray(RATE * 4)
        var size = 0
            private set

        fun add(src: ShortArray, n: Int) {
            if (size + n > data.size) data = data.copyOf(maxOf(data.size * 2, size + n))
            src.copyInto(data, size, 0, n)
            size += n
        }

        fun toArray() = data.copyOf(size)
    }

    companion object {
        const val RATE = 16000
        private const val WAIT_SECONDS = 5
        private const val PAUSE_SECONDS = 1.3
        private const val MAX_SECONDS = 9
    }
}

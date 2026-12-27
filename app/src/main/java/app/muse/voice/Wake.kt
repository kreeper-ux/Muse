package app.muse.voice

import org.json.JSONArray
import org.json.JSONObject

/**
 * Имя «Muse» (мьюз). Русская модель такого слова не знает, поэтому ловим похожие на слух слова.
 * Список подобран прогоном синтезированных голосов: tools/wake_lab.py.
 */
object Wake {
    val words = listOf("мьюз", "мюз", "мьюс", "мюс")
    private val calls = listOf("хей", "эй", "хэй", "окей")

    val grammar: String = JSONArray(words + calls.flatMap { c -> words.map { "$c $it" } } + "[unk]").toString()

    /** Секунда от начала потока, на которой закончилось имя, или null. json: ответ распознавания со словами. */
    fun end(json: String): Double? {
        val o = JSONObject(json)
        val a = o.optJSONArray("partial_result") ?: o.optJSONArray("result") ?: return null
        for (i in 0 until a.length()) {
            val w = a.getJSONObject(i)
            if (w.getString("word") in words && w.optDouble("conf", 1.0) >= MIN_CONFIDENCE) return w.getDouble("end")
        }
        return null
    }

    private const val MIN_CONFIDENCE = 0.7
}

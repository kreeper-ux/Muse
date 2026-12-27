package app.muse.voice

import org.json.JSONArray
import org.json.JSONObject

/**
 * Имя «Muse» (мьюз). Ищем его маленьким словарём: само имя и слова-обманки, похожие на слух.
 * Без обманок модель принимает за имя «муж», «минус» и «музыка». Подобрано прогоном голосов: tools/wake_lab.py.
 */
object Wake {
    private val words = listOf("мьюз")
    private val calls = listOf("хей", "эй", "хэй", "окей")
    private val decoys = listOf(
        "музыка", "музыку", "музыки", "музыкант", "музей", "муза", "муж", "мы уже", "минус", "плюс", "союз", "конфуз", "блюз", "арбуз",
        "мой", "мои", "моя", "меня", "мне", "миша", "мисс", "юг", "эй ты", "семью", "семью с", "новости", "ньюс", "люся", "можно", "мимо",
    )

    val grammar: String = JSONArray(words + calls.flatMap { c -> words.map { "$c $it" } } + decoys + "[unk]").toString()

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

    private const val MIN_CONFIDENCE = 0.9
}

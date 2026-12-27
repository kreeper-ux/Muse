package app.muse.voice

/** Сравнение имён на слух: «фонк» и «Phonk», «любимое» и «любимые» должны совпасть. */
object Fuzzy {
    private val cyr = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ё' to "e", 'ж' to "zh", 'з' to "z",
        'и' to "i", 'й' to "i", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r",
        'с' to "s", 'т' to "t", 'у' to "u", 'ф' to "f", 'х' to "h", 'ц' to "ts", 'ч' to "ch", 'ш' to "sh", 'щ' to "sh",
        'ъ' to "", 'ы' to "i", 'ь' to "", 'э' to "e", 'ю' to "iu", 'я' to "ia",
    )
    private val latin = listOf(
        "ph" to "f", "ck" to "k", "th" to "t", "ee" to "i", "oo" to "u", "qu" to "kv", "wh" to "v",
        "w" to "v", "x" to "ks", "y" to "i", "q" to "k", "j" to "dzh",
    )

    fun key(s: String): String {
        var t = s.lowercase()
        for ((a, b) in latin) t = t.replace(a, b)
        t = t.replace(Regex("c(?=[ei])"), "s").replace(Regex("c(?!h)"), "k")
        val out = StringBuilder()
        for (c in t) {
            val r = cyr[c] ?: if (c in 'a'..'z' || c in '0'..'9') c.toString() else ""
            for (x in r) if (out.isEmpty() || out.last() != x) out.append(x)
        }
        return out.toString()
    }

    /** 1 значит одинаково, 0 значит ничего общего. */
    fun similarity(a: String, b: String): Double {
        val x = key(a)
        val y = key(b)
        if (x.isEmpty() || y.isEmpty()) return 0.0
        var prev = IntArray(y.length + 1) { it }
        for (i in 1..x.length) {
            val cur = IntArray(y.length + 1)
            cur[0] = i
            for (j in 1..y.length) {
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (x[i - 1] == y[j - 1]) 0 else 1)
            }
            prev = cur
        }
        return 1.0 - prev[y.length].toDouble() / maxOf(x.length, y.length)
    }
}

package app.muse.music

import app.muse.voice.Fuzzy

data class Song(val id: Long, val title: String, val artist: String)

/**
 * Песни под запрос, лучшие первыми. Сравниваем по словам: у «первая мелодия» и «вторая мелодия»
 * общих букв много, но это разные песни.
 */
fun List<Song>.matching(query: String): List<Song> {
    val asked = query.words()
    if (asked.isEmpty()) return emptyList()
    val scored = map { song ->
        val have = "${song.artist} ${song.title}".words()
        val each = asked.map { a -> have.maxOfOrNull { Fuzzy.similarity(a, it) } ?: 0.0 }
        // В длинном запросе одно слово могло не расслышаться
        val misses = each.count { it < 0.6 }
        song to if (misses > asked.size / 4) 0.0 else each.average()
    }
    val best = scored.maxOfOrNull { it.second } ?: return emptyList()
    if (best < 0.6) return emptyList()
    return scored.filter { it.second >= best - 0.1 }.sortedByDescending { it.second }.map { it.first }
}

private fun String.words() = split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

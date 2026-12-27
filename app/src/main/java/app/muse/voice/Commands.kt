package app.muse.voice

import app.muse.music.Playlist
import app.muse.music.Service

sealed interface Command {
    /** unsure: сказано «выруби», а его легко перепутать с «вруби». */
    data class Pause(val unsure: Boolean = false) : Command
    data object Resume : Command
    data object Next : Command
    data object Previous : Command
    data object WhatPlays : Command
    data class VolumeTo(val percent: Int) : Command
    data class VolumeBy(val percent: Int) : Command
    data class Play(val playlist: Playlist) : Command
    /** unsure: сказано «вруби музыку», а модель слышит так же и «выруби». */
    data class PlayAnything(val service: Service?, val unsure: Boolean = false) : Command
    data class Search(val query: String, val service: Service?) : Command
    data class Unknown(val text: String) : Command
}

object CommandParser {
    private val fillers = setOf(
        "пожалуйста", "ну", "давай", "давайте", "ка", "слушай", "мне", "а", "и", "хей", "эй", "хэй", "брат", "бро", "там", "вот",
    )
    private val playVerbs = listOf(
        "включ", "вруб", "вкруб", "постав", "запуст", "найди", "сыгра", "завед", "поищи", "воспроизвед", "play", "хочу", "послуша",
    )
    private val kindWords = listOf("плейлист", "плэйлист", "музык", "песн", "трек", "композици", "альбом", "групп")
    private val servicePrepositions = setOf("в", "на", "из", "с", "со", "через")

    fun parse(raw: String, playlists: List<Playlist>): Command {
        val words = raw.lowercase().replace('ё', 'е').replace(Regex("[^\\p{L}\\p{N}% ]"), " ")
            .replace(Regex("(в )?(вспоте|спасти ф)\\S*"), "в спотифай")
            .replace("плей лист", "плейлист").replace("плэй лист", "плейлист")
            .split(' ').filter { it.isNotEmpty() && it !in fillers }
        if (words.isEmpty()) return Command.Unknown("")
        fun has(vararg stems: String) = words.any { w -> stems.any { w.startsWith(it) } }
        val text = words.joinToString(" ")
        val verb = words.indexOfFirst { w -> playVerbs.any { w.startsWith(it) } }
        val short = words.size <= if (verb >= 0) 3 else 4

        volume(words, text, verb >= 0)?.let { return it }

        if (verb < 0 && has("что", "кто", "чья", "как") && has("игра", "поет", "песн", "трек", "музык", "называ")) return Command.WhatPlays
        if (short) {
            if (has("пауз", "стоп", "останов", "приостанов", "хватит", "замолч", "тихо")) return Command.Pause()
            if (has("выключ")) return Command.Pause()
            if (words[0].startsWith("вырыв") || has("выруб")) return Command.Pause(unsure = true)
            if (has("следующ", "дальше", "переключ", "пропуст", "скип", "другую", "другой", "другая", "next")) return Command.Next
            if (has("предыдущ", "назад", "прошл", "верни")) return Command.Previous
            if (has("продолж") || text == "играй" || text == "плей") return Command.Resume
        }

        if (verb < 0) {
            val best = best(text, playlists)
            return if (best != null && best.second >= 0.75) Command.Play(best.first) else Command.Unknown(text)
        }

        val after = words.drop(verb + 1).filterNot { w -> playVerbs.any { w.startsWith(it) } }
        val (service, rest) = takeService(after)
        val saidPlaylist = rest.any { it.startsWith("плейлист") || it.startsWith("плэйлист") }
        val subject = rest.filterNot { w -> kindWords.any { w.startsWith(it) } }
        val pool = if (service == null) playlists else playlists.filter { it.service == service }

        // «Вруби музыку» или «включи мой плейлист»: имени нет, берём первый
        if (subject.isEmpty() || subject.all { it.startsWith("мо") && it.length <= 4 || it.startsWith("как") }) {
            val named = best(rest.joinToString(" "), pool)?.takeIf { it.second > 0.9 }?.first
            val pick = named ?: pool.firstOrNull()?.takeIf { saidPlaylist || subject.isNotEmpty() }
            return if (pick != null) Command.Play(pick) else Command.PlayAnything(service, unsure = service == null && words[verb].startsWith("вруб"))
        }

        val need = if (saidPlaylist) 0.55 else 0.72
        val match = listOf(rest, subject, subject.filterNot { it.startsWith("мо") && it.length <= 4 })
            .mapNotNull { best(it.joinToString(" "), pool) }.maxByOrNull { it.second }
        if (match != null && match.second >= need) return Command.Play(match.first)
        // Внутри запроса слова «группа» и «песня» нужны: «группа крови»
        return Command.Search(rest.dropWhile { w -> kindWords.any { w.startsWith(it) } }.joinToString(" "), service)
    }

    private fun best(text: String, playlists: List<Playlist>): Pair<Playlist, Double>? =
        playlists.flatMap { p -> p.aliases.map { p to Fuzzy.similarity(it, text) } }.maxByOrNull { it.second }

    private fun takeService(words: List<String>): Pair<Service?, List<String>> {
        for (i in words.indices) {
            val afterPreposition = i > 0 && words[i - 1] in servicePrepositions
            val s = Service.entries.firstOrNull { s ->
                // «С телефона» значит источник, просто «телефон» может быть названием песни
                (s != Service.FILES || afterPreposition) && s.words.any { Fuzzy.similarity(it, words[i]) >= 0.75 }
            } ?: continue
            val from = if (afterPreposition) i - 1 else i
            val to = if (words.getOrNull(i + 1)?.startsWith("музык") == true) i + 2 else i + 1
            return s to words.filterIndexed { n, _ -> n !in from until to }
        }
        return null to words
    }

    private fun volume(words: List<String>, text: String, play: Boolean): Command? {
        val louder = words.any { it.startsWith("громче") || it.startsWith("погромче") || it.startsWith("прибав") || it.startsWith("увелич") }
        val quieter = words.any { it.startsWith("тише") || it.startsWith("потише") || it.startsWith("убав") || it.startsWith("уменьш") }
        val level = words.any { it.startsWith("громкост") || it.startsWith("звук") }
        val full = Regex("на (всю|полную|максимум)|максимальн").containsMatchIn(text)
        if (!louder && !quieter && !level && !(full && words.size <= 3)) return null
        // «Включи громче травы»: это песня, а не громкость
        if (play && !level && words.size > 3) return null
        val n = Numbers.find(words)?.coerceIn(0, 100)
        return when {
            full -> Command.VolumeTo(100)
            text.contains("минимум") || text.contains("минимальн") -> Command.VolumeTo(10)
            text.contains("половин") -> Command.VolumeTo(50)
            n != null && (louder || quieter) && !words.contains("до") -> Command.VolumeBy(if (quieter) -n else n)
            n != null -> Command.VolumeTo(n)
            louder -> Command.VolumeBy(if (words.any { it == "сильно" || it == "намного" || it == "гораздо" }) 25 else 10)
            quieter -> Command.VolumeBy(if (words.any { it == "сильно" || it == "намного" || it == "гораздо" }) -25 else -10)
            else -> null
        }
    }
}

/** Числа словами от нуля до ста: распознавание пишет «пятьдесят пять», а не 55. */
object Numbers {
    private val units = listOf(
        "ноль", "один", "два", "три", "четыре", "пять", "шесть", "семь", "восемь", "девять", "десять", "одиннадцать",
        "двенадцать", "тринадцать", "четырнадцать", "пятнадцать", "шестнадцать", "семнадцать", "восемнадцать", "девятнадцать",
    ).withIndex().associate { it.value to it.index }
    private val tens = mapOf(
        "двадцать" to 20, "тридцать" to 30, "сорок" to 40, "пятьдесят" to 50, "шестьдесят" to 60,
        "семьдесят" to 70, "восемьдесят" to 80, "девяносто" to 90, "сто" to 100,
    )

    fun find(words: List<String>): Int? {
        for ((i, w) in words.withIndex()) {
            w.trimEnd('%').toIntOrNull()?.let { return it }
            tens[w]?.let { t -> return t + (units[words.getOrNull(i + 1)]?.takeIf { it in 1..9 && t < 100 } ?: 0) }
            units[w]?.let { return it }
        }
        return null
    }
}

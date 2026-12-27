package app.muse.music

import java.net.URI
import java.net.URLEncoder

/** open: адреса, которые пробуем открыть, от лучшего к запасному. uri: адрес для playFromUri. */
data class MusicLink(val service: Service, val uri: String, val open: List<String>)

object Links {
    private val url = Regex("""(https?://|spotify:|yandexmusic://)\S+""")

    /** Достаёт ссылку из текста: «Поделиться» в плеерах присылает её вместе с описанием. */
    fun find(text: String): String? = url.find(text)?.value?.trimEnd('.', ',', ')')

    fun parse(text: String): MusicLink? {
        val link = find(text) ?: return null
        if (link.startsWith("spotify:")) return spotify(link.split(':').drop(1).filter { it.isNotEmpty() && it != "play" })
        if (link.startsWith("yandexmusic://")) return MusicLink(Service.YANDEX, link, listOf(link))
        val u = runCatching { URI(link) }.getOrNull() ?: return null
        val host = u.host?.lowercase()?.removePrefix("www.") ?: return null
        val path = u.path.orEmpty().split('/').filter { it.isNotEmpty() }
        return when {
            host == "open.spotify.com" -> spotify(path.filterNot { it.startsWith("intl-") }, link)
            host == "spotify.link" || host == "spotify.app.link" -> MusicLink(Service.SPOTIFY, link, listOf(link))
            host == "youtu.be" -> youtube(query(u) + listOfNotNull(path.firstOrNull()?.let { "v" to it }), link)
            host == "youtube.com" || host.endsWith(".youtube.com") -> youtube(query(u), link)
            Regex("""music\.yandex\.[a-z.]+""").matches(host) && path.isNotEmpty() -> {
                val p = path.joinToString("/")
                val web = "https://$host/$p"
                MusicLink(Service.YANDEX, web, listOf("yandexmusic://$p/?play=true", web))
            }
            else -> null
        }
    }

    private fun spotify(path: List<String>, web: String? = null): MusicLink? {
        if (path.isEmpty()) return null
        // Старый вид: user/ИМЯ/playlist/КОД
        val p = if (path.size >= 4 && path[0] == "user") path.takeLast(2) else path
        val uri = "spotify:" + p.joinToString(":")
        return MusicLink(Service.SPOTIFY, uri, listOf("$uri:play", uri, web ?: ("https://open.spotify.com/" + p.joinToString("/"))))
    }

    private fun youtube(q: Map<String, String>, original: String): MusicLink {
        val list = q["list"]
        val v = q["v"]
        // Адрес watch сразу играет, а playlist только показывает список.
        val watch = when {
            v != null && list != null -> "https://music.youtube.com/watch?v=$v&list=$list"
            v != null -> "https://music.youtube.com/watch?v=$v"
            list != null -> "https://music.youtube.com/watch?list=$list"
            else -> original
        }
        return MusicLink(Service.YTMUSIC, watch, listOfNotNull(watch, list?.let { "https://music.youtube.com/playlist?list=$it" }).distinct())
    }

    private fun query(u: URI): Map<String, String> = u.rawQuery.orEmpty().split('&')
        .mapNotNull { it.split('=', limit = 2).takeIf { p -> p.size == 2 }?.let { p -> p[0] to p[1] } }.toMap()

    /** Поиск внутри сервиса, если он не принимает системную команду «сыграй по запросу». */
    fun search(service: Service, query: String): String {
        val q = URLEncoder.encode(query, "UTF-8").replace("+", "%20")
        return when (service) {
            Service.SPOTIFY -> "spotify:search:$q"
            Service.YTMUSIC -> "https://music.youtube.com/search?q=$q"
            Service.YANDEX -> "https://music.yandex.ru/search?text=$q"
            Service.FILES -> ""
        }
    }
}

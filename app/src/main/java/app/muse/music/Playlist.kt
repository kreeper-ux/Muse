package app.muse.music

import org.json.JSONArray
import org.json.JSONObject

/** Откуда играет музыка. words: как название звучит по-русски в распознанной речи. */
enum class Service(val title: String, val pkg: String, val words: List<String>) {
    SPOTIFY("Spotify", "com.spotify.music", listOf("спотифай", "спотифае", "спотик", "spotify")),
    YTMUSIC("YouTube Music", "com.google.android.apps.youtube.music", listOf("ютуб", "ютубе", "ютюб", "youtube")),
    YANDEX("Яндекс Музыка", "ru.yandex.music", listOf("яндекс", "яндексе", "yandex")),
    FILES("Файлы на телефоне", "app.muse.speaker", listOf("телефон", "телефона", "файлы", "файлов", "память", "памяти")),
}

/**
 * Плейлист, который зовут голосом.
 * names: имена через запятую. link: ссылка для сервисов. tracks: файлы; пусто значит «вся музыка на телефоне».
 */
data class Playlist(
    val id: Long,
    val names: String,
    val service: Service,
    val link: String = "",
    val tracks: List<Long> = emptyList(),
) {
    val aliases get() = names.split(',').map { it.trim() }.filter { it.isNotEmpty() }
    val title get() = aliases.firstOrNull().orEmpty().replaceFirstChar { it.uppercase() }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("names", names).put("service", service.name)
        .put("link", link).put("tracks", JSONArray(tracks))

    companion object {
        fun fromJson(o: JSONObject) = Playlist(
            o.getLong("id"), o.getString("names"), Service.valueOf(o.getString("service")), o.optString("link"),
            o.optJSONArray("tracks")?.let { a -> List(a.length()) { a.getLong(it) } }.orEmpty(),
        )
    }
}

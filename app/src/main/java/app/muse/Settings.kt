package app.muse

import android.content.Context
import androidx.core.content.edit
import app.muse.music.Playlist
import app.muse.music.Service
import org.json.JSONArray

data class Settings(
    val playlists: List<Playlist> = emptyList(),
    val service: Service = Service.SPOTIFY,
    /** Колонки без «JBL» в имени, которые человек сам отметил как свои. */
    val speakers: Set<String> = emptySet(),
    val speak: Boolean = true,
    val precise: Boolean = true,
    val comeBack: Boolean = true,
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("muse", Context.MODE_PRIVATE)

    fun load() = Settings(
        playlists = runCatching {
            val a = JSONArray(prefs.getString("playlists", "[]"))
            List(a.length()) { Playlist.fromJson(a.getJSONObject(it)) }
        }.getOrDefault(emptyList()),
        service = Service.entries.firstOrNull { it.name == prefs.getString("service", null) } ?: Service.SPOTIFY,
        speakers = prefs.getStringSet("speakers", emptySet()).orEmpty().toSet(),
        speak = prefs.getBoolean("speak", true),
        precise = prefs.getBoolean("precise", true),
        comeBack = prefs.getBoolean("comeBack", true),
    )

    fun save(s: Settings) = prefs.edit {
        putString("playlists", JSONArray(s.playlists.map { it.toJson() }).toString())
        putString("service", s.service.name)
        putStringSet("speakers", s.speakers)
        putBoolean("speak", s.speak)
        putBoolean("precise", s.precise)
        putBoolean("comeBack", s.comeBack)
    }
}

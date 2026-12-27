package app.muse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.muse.music.Links
import app.muse.music.Playlist
import app.muse.music.Service
import app.muse.music.Song

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaylistScreen(
    start: Playlist, isNew: Boolean, musicAllowed: Boolean, askMusic: () -> Unit, loadSongs: suspend () -> List<Song>,
    onSave: (Playlist) -> Unit, onDelete: () -> Unit, onBack: () -> Unit,
) {
    var names by remember { mutableStateOf(start.names) }
    var link by remember { mutableStateOf(start.link) }
    var fromFiles by remember { mutableStateOf(start.service == Service.FILES) }
    var tracks by remember { mutableStateOf(start.tracks) }
    var songs by remember { mutableStateOf<List<Song>?>(null) }
    LaunchedEffect(fromFiles, musicAllowed) { if (fromFiles && musicAllowed) songs = loadSongs() }

    val parsed = Links.parse(link)
    val result = Playlist(start.id, names.trim(), if (fromFiles) Service.FILES else parsed?.service ?: Service.SPOTIFY, link.trim(), tracks)
        .takeIf { it.aliases.isNotEmpty() && (fromFiles || parsed != null) }

    Column(Modifier.fillMaxSize().background(Ink.ground).systemBarsPadding().imePadding()) {
        TopBar(if (isNew) "Новый плейлист" else "Плейлист", onBack)
        LazyColumn(Modifier.weight(1f).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Field(names, { names = it }, "Как будешь его называть", "Мой плейлист, любимое")
                Note("Можно несколько имён через запятую. Скажешь любое из них")
            }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    Chip("По ссылке", !fromFiles) { fromFiles = false }
                    Chip("Файлы на телефоне", fromFiles) { fromFiles = true }
                }
            }
            if (!fromFiles) item {
                Field(link, { link = it }, "Ссылка на плейлист", "https://…")
                Note(
                    when {
                        link.isBlank() -> "Открой плейлист в Spotify, YouTube Music или Яндекс Музыке, нажми «Поделиться» и выбери Muse. Или скопируй ссылку сюда"
                        parsed == null -> "Не узнаю эту ссылку. Подходят Spotify, YouTube Music и Яндекс Музыка"
                        else -> "Узнала: ${parsed.service.title}"
                    },
                )
            } else if (!musicAllowed) item {
                Note("Чтобы увидеть песни, нужен доступ к музыке на телефоне")
                Btn("Разрешить", Modifier.padding(top = 10.dp), onClick = askMusic)
            } else {
                item {
                    Note(
                        when {
                            songs == null -> "Ищу песни"
                            songs!!.isEmpty() -> "На телефоне пока нет музыки. Скачай песни, и они появятся здесь"
                            tracks.isEmpty() -> "Ничего не отмечено: будет играть вся музыка вперемешку"
                            else -> "Отмечено: ${tracks.size}"
                        },
                    )
                }
                items(songs.orEmpty(), key = { it.id }) { song ->
                    val on = song.id in tracks
                    Row(
                        Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { tracks = if (on) tracks - song.id else tracks + song.id }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(song.title, style = Type.strong, color = Ink.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (song.artist.isNotEmpty()) Text(song.artist, style = Type.small, color = Ink.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(Icons.check, null, tint = if (on) Ink.cone else Color.Transparent, modifier = Modifier.size(28.dp))
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!isNew) Btn("Удалить", main = false, onClick = onDelete)
            Btn("Сохранить", Modifier.weight(1f), enabled = result != null) { result?.let(onSave) }
        }
    }
}

@Composable
private fun Note(text: String) = Text(text, style = Type.small, color = Ink.muted, modifier = Modifier.padding(top = 6.dp))

@Composable
private fun Field(value: String, change: (String) -> Unit, label: String, example: String) = OutlinedTextField(
    value, change, Modifier.fillMaxWidth(), textStyle = Type.body,
    label = { Text(label, style = Type.small) }, placeholder = { Text(example, style = Type.body) },
    shape = RoundedCornerShape(16.dp), maxLines = 3,
    colors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = Ink.text, unfocusedTextColor = Ink.text, focusedBorderColor = Ink.cone, unfocusedBorderColor = Ink.line,
        focusedLabelColor = Ink.cone, unfocusedLabelColor = Ink.muted, cursorColor = Ink.cone,
        focusedPlaceholderColor = Ink.muted, unfocusedPlaceholderColor = Ink.muted,
    ),
)

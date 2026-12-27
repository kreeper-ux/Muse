package app.muse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.muse.Settings
import app.muse.UiState
import app.muse.music.Playlist
import app.muse.music.Service

class SettingsActions(
    val back: () -> Unit = {},
    val askBasic: () -> Unit = {},
    val askPlayers: () -> Unit = {},
    val askOverlay: () -> Unit = {},
    val openAppInfo: () -> Unit = {},
    val edit: (Playlist) -> Unit = {},
    val change: ((Settings) -> Settings) -> Unit = {},
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(s: UiState, a: SettingsActions) = Column(Modifier.fillMaxSize().background(Ink.ground).systemBarsPadding()) {
    TopBar("Настройки", a.back)
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
        Head("Доступы")
        AccessRow("Микрофон, Bluetooth и музыка", "Чтобы слышать команды и играть твои файлы", s.access.mic && s.access.bluetooth && s.access.music, a.askBasic)
        AccessRow("Управление плеером", "Чтобы видеть, что играет, и управлять Spotify, YouTube Music и Яндексом. Найди в списке Muse", s.access.players, a.askPlayers)
        AccessRow("Поверх других приложений", "Чтобы Muse сама возвращалась на экран, когда включит музыку", s.access.overlay, a.askOverlay)
        if (!s.access.players || !s.access.overlay) {
            Text(
                "Если переключатель серый: открой сведения о приложении, нажми ⋮ справа вверху и выбери «Разрешить ограниченные настройки». Потом вернись сюда.",
                style = Type.small, color = Ink.muted, modifier = Modifier.padding(top = 8.dp, bottom = 10.dp),
            )
            Btn("Сведения о приложении", main = false, onClick = a.openAppInfo)
        }

        Head("Где искать песни")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Service.entries.forEach { x -> Chip(x.title, s.settings.service == x) { a.change { it.copy(service = x) } } }
        }
        val absent = s.settings.service in s.missing
        Text(
            if (absent) "${s.settings.service.title} не установлен на телефоне" else "Другой сервис можно назвать голосом: «вруби Кино в Яндексе»",
            style = Type.small, color = if (absent) Ink.cone else Ink.muted, modifier = Modifier.padding(top = 10.dp),
        )

        if (s.settings.playlists.isNotEmpty()) {
            Head("Плейлисты")
            s.settings.playlists.forEach { p ->
                Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Изменить") { a.edit(p) }.padding(vertical = 10.dp)) {
                    Text(p.names, style = Type.strong, color = Ink.text)
                    Text(p.service.title, style = Type.small, color = Ink.muted)
                }
            }
        }

        Head("Поведение")
        Toggle("Отвечать голосом", "Когда спросишь, что играет, или что-то не вышло", s.settings.speak) { on -> a.change { it.copy(speak = on) } }
        Toggle("Точнее узнавать названия", "Команду с названием песни распознаёт ещё и Google. Для этого её запись уходит в его сервис", s.settings.precise) { on -> a.change { it.copy(precise = on) } }
        Toggle("Возвращаться в Muse", "После запуска музыки в другом приложении", s.settings.comeBack) { on -> a.change { it.copy(comeBack = on) } }

        if (s.settings.speakers.isNotEmpty()) {
            Head("Мои колонки")
            s.settings.speakers.forEach { name ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                    Text(name, style = Type.body, color = Ink.text, modifier = Modifier.weight(1f))
                    Chip("Убрать", false) { a.change { it.copy(speakers = it.speakers - name) } }
                }
            }
        }

        Head("Что можно сказать")
        listOf(
            "«Вруби мой плейлист»" to "или любое имя плейлиста",
            "«Включи Кино, Группа крови»" to "найдёт песню или артиста",
            "«Пауза», «продолжи», «следующий», «предыдущий»" to "управление треками",
            "«Громче», «тише на 20», «громкость 50»" to "громкость колонки",
            "«Что играет?»" to "назовёт песню",
        ).forEach { (say, does) ->
            Text(say, style = Type.strong, color = Ink.text, modifier = Modifier.padding(top = 10.dp))
            Text(does, style = Type.small, color = Ink.muted)
        }
    }
}

@Composable
private fun Head(text: String) = Text(text, style = Type.title, color = Ink.text, modifier = Modifier.padding(top = 26.dp, bottom = 10.dp))

@Composable
private fun AccessRow(title: String, note: String, ok: Boolean, ask: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
) {
    Column(Modifier.weight(1f)) {
        Text(title, style = Type.strong, color = Ink.text)
        Text(note, style = Type.small, color = Ink.muted)
    }
    if (ok) Icon(Icons.check, "Включено", tint = Ink.cone, modifier = Modifier.size(28.dp)) else Chip("Включить", true, onClick = ask)
}

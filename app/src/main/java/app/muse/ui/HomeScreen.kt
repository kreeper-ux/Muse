package app.muse.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.muse.Phase
import app.muse.UiState
import app.muse.music.Playlist

class HomeActions(
    val tapCone: () -> Unit = {},
    val askMic: () -> Unit = {},
    val openBluetooth: () -> Unit = {},
    val trustSpeaker: () -> Unit = {},
    val openSettings: () -> Unit = {},
    val play: (Playlist) -> Unit = {},
    val add: () -> Unit = {},
    val toggle: () -> Unit = {},
    val next: () -> Unit = {},
    val previous: () -> Unit = {},
    val volume: (Int) -> Unit = {},
)

@Composable
fun HomeScreen(s: UiState, level: State<Float>, a: HomeActions) = Column(
    Modifier.fillMaxSize().background(Ink.ground).systemBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    SpeakerRow(s, a)
    Cone(
        level, lit = s.phase == Phase.LISTENING || s.phase == Phase.WORKING, awake = s.phase == Phase.LISTENING || s.phase == Phase.WAITING,
        label = if (s.phase == Phase.LISTENING) "Отменить" else "Сказать команду",
        modifier = Modifier.padding(horizontal = 44.dp, vertical = 8.dp).widthIn(max = 340.dp),
        onTap = if (s.phase == Phase.NO_MIC) a.askMic else a.tapCone,
    )
    Status(s, a)
    Playlists(s, a)
    Player(s, a)
}

@Composable
private fun SpeakerRow(s: UiState, a: HomeActions) = Row(
    Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Открыть Bluetooth", onClick = a.openBluetooth).padding(vertical = 6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(9.dp).clip(CircleShape).background(if (s.ours) Ink.cone else Ink.line))
            Text(
                s.speaker?.name ?: "Колонка не подключена", style = Type.strong, color = Ink.text,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 9.dp),
            )
        }
        val note = when {
            s.speaker == null -> "Нажми, чтобы открыть Bluetooth"
            s.speaker.battery != null -> "Заряд ${s.speaker.battery}%"
            else -> null
        }
        note?.let { Text(it, style = Type.small, color = Ink.muted, modifier = Modifier.padding(start = 18.dp)) }
    }
    IconBtn(Icons.settings, "Настройки", onClick = a.openSettings)
}

@Composable
private fun Status(s: UiState, a: HomeActions) = Column(
    Modifier.fillMaxWidth().heightIn(min = 126.dp).padding(horizontal = 24.dp, vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    val title = when (s.phase) {
        Phase.LOADING -> "Готовлю распознавание"
        Phase.BROKEN -> "Распознавание не запустилось"
        Phase.NO_MIC -> "Нужен микрофон"
        Phase.NO_SPEAKER -> if (s.speaker == null) "Включи колонку" else "Это твоя колонка?"
        Phase.WAITING -> s.reply.ifEmpty { "Скажи «Hey Muse»" }
        Phase.LISTENING -> s.heard.ifEmpty { "Слушаю" }
        Phase.WORKING -> s.reply.ifEmpty { s.heard.ifEmpty { "Секунду" } }
    }
    Text(
        title, style = Type.display, color = Ink.text, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
    val hint = when (s.phase) {
        Phase.LOADING -> "Первый запуск занимает до минуты"
        Phase.BROKEN -> "Переустанови приложение. Кнопки плеера и плейлисты работают и так"
        Phase.NO_MIC -> "Без него Muse не услышит команду"
        Phase.NO_SPEAKER -> if (s.speaker == null) "Muse начнёт ждать своё имя, когда JBL подключится. Команду можно сказать и сейчас: нажми на динамик" else null
        Phase.WAITING -> if (s.reply.isEmpty()) "Например: «Hey Muse, вруби мой плейлист»" else null
        Phase.LISTENING -> if (s.heard.isEmpty()) "«Вруби мой плейлист», «громче», «следующий»" else null
        Phase.WORKING -> null
    }
    hint?.let { Text(it, style = Type.small, color = Ink.muted, textAlign = TextAlign.Center) }
    if (s.phase == Phase.NO_MIC) Btn("Разрешить микрофон", onClick = a.askMic)
    if (s.phase == Phase.NO_SPEAKER && s.speaker != null) Btn("Да, слушать с ней", onClick = a.trustSpeaker)
}

@Composable
private fun Playlists(s: UiState, a: HomeActions) = Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        s.settings.playlists.forEach { p ->
            Column(
                Modifier.widthIn(min = 132.dp, max = 200.dp).clip(RoundedCornerShape(16.dp)).background(Ink.fabric)
                    .clickable(role = Role.Button, onClickLabel = "Включить") { a.play(p) }.padding(16.dp),
            ) {
                Text(p.title, style = Type.strong, color = Ink.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(p.service.title, style = Type.small, color = Ink.muted, maxLines = 1)
            }
        }
        Row(
            Modifier.clip(RoundedCornerShape(16.dp)).background(Ink.fabric)
                .clickable(role = Role.Button, onClick = a.add).padding(horizontal = 16.dp).heightIn(min = 75.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.plus, null, tint = Ink.cone, modifier = Modifier.size(24.dp))
            Text("Добавить плейлист", style = Type.strong, color = Ink.text, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun Player(s: UiState, a: HomeActions) = Column(
    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        s.now?.cover?.let {
            Image(
                remember(it) { it.asImageBitmap() }, null, contentScale = ContentScale.Crop,
                modifier = Modifier.padding(end = 12.dp).size(48.dp).clip(RoundedCornerShape(10.dp)),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(s.now?.title ?: "Музыка", style = Type.strong, color = Ink.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = s.now?.let { listOf(it.artist, it.app).filter(String::isNotBlank).joinToString(" · ") }
                ?: if (s.access.players) "Ничего не играет" else "Кнопки управляют любым плеером"
            Text(sub, style = Type.small, color = Ink.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconBtn(Icons.previous, "Предыдущий трек", onClick = a.previous)
        val playing = s.now?.playing == true
        IconBtn(if (playing) Icons.pause else Icons.play, if (playing) "Пауза" else "Играть", size = 52.dp, fill = Ink.rubber, onClick = a.toggle)
        IconBtn(Icons.next, "Следующий трек", onClick = a.next)
    }
    var drag by remember { mutableStateOf<Float?>(null) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Slider(
            drag ?: s.volume.toFloat(), { drag = it; a.volume(it.toInt()) }, valueRange = 0f..100f, onValueChangeFinished = { drag = null },
            colors = SliderDefaults.colors(thumbColor = Ink.text, activeTrackColor = Ink.cone, inactiveTrackColor = Ink.rubber),
            modifier = Modifier.weight(1f).semantics { contentDescription = "Громкость" },
        )
        Text("${(drag ?: s.volume.toFloat()).toInt()}%", style = Type.small, color = Ink.muted, textAlign = TextAlign.End, modifier = Modifier.widthIn(min = 48.dp))
    }
}

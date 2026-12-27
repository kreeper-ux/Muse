package app.muse

import android.app.Instrumentation
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioManager
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableFloatStateOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.muse.audio.Speaker
import app.muse.music.LocalLibrary
import app.muse.music.NowPlaying
import app.muse.music.Playlist
import app.muse.music.Service
import app.muse.music.Song
import app.muse.ui.HomeActions
import app.muse.ui.HomeScreen
import app.muse.ui.MuseTheme
import app.muse.ui.PlaylistScreen
import app.muse.ui.SettingsActions
import app.muse.ui.SettingsScreen
import app.muse.voice.CommandParser
import app.muse.voice.SpeechModel
import app.muse.voice.VoiceEngine
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

@RunWith(AndroidJUnit4::class)
class MuseTest {
    private val ins: Instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = ins.targetContext
    private val audio = app.getSystemService(AudioManager::class.java)
    private val mine = Playlist(1, "мой плейлист, любимое", Service.SPOTIFY, "https://open.spotify.com/playlist/abc")

    private fun snap(name: String) {
        ins.waitForIdleSync()
        Thread.sleep(900)
        val dir = File(app.getExternalFilesDir(null), "shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { ins.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun until(what: String, seconds: Int = 15, check: () -> Boolean) {
        repeat(seconds * 5) {
            if (check()) return
            Thread.sleep(200)
        }
        snap("fail_" + System.currentTimeMillis())
        throw AssertionError(what)
    }

    /** Синтезированные голоса идут через настоящий движок: имя, команда, разбор. */
    @Test fun voice() {
        val heard = mutableListOf<String>()
        var wakes = 0
        val engine = VoiceEngine(SpeechModel.load(app), object : VoiceEngine.Listener {
            override fun onWake() { wakes++ }
            override fun onPartial(text: String) = Unit
            override fun onCommand(text: String, pcm: ShortArray) { heard += text }
        })
        val assets = ins.context.assets
        val files = assets.list("voice")!!.sorted()
        assertTrue("Нет записей", files.size >= 6)
        var good = 0
        val log = StringBuilder()
        files.forEach { f ->
            heard.clear()
            wakes = 0
            val bytes = assets.open("voice/$f").use { it.readBytes() }.let { it.copyOfRange(44, it.size) }
            val pcm = ShortArray(bytes.size / 2).also { ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(it) }
            val started = System.nanoTime()
            // Дважды подряд одним движком: второй раз ловит ошибку в счёте времени после сброса
            repeat(2) {
                for (i in pcm.indices step 1600) {
                    val part = pcm.copyOfRange(i, minOf(i + 1600, pcm.size))
                    engine.feed(part, part.size)
                }
            }
            val speed = pcm.size * 2.0 / VoiceEngine.RATE / ((System.nanoTime() - started) / 1e9)
            val want = f.substringAfter("__", "").removeSuffix(".wav").replace('_', ' ')
            val expected = if (want.isEmpty()) emptyList() else List(2) { CommandParser.parse(want, listOf(mine)) }
            val got = heard.map { CommandParser.parse(it, listOf(mine)) }
            val ok = got == expected
            if (ok) good++
            log.append("${if (ok) "ДА " else "НЕТ"} $f имя=$wakes услышано=$heard скорость=x${"%.1f".format(speed)}\n")
        }
        engine.close()
        File(app.getExternalFilesDir(null), "voice.txt").writeText(log.toString())
        assertTrue("Верно $good из ${files.size}\n$log", good >= files.size * 0.75)
    }

    /** Свои файлы: команда голосом, пауза, громкость. */
    @Test fun files(): Unit = ActivityScenario.launch(MainActivity::class.java).use { scene ->
        lateinit var vm: MuseViewModel
        scene.onActivity { vm = ViewModelProvider(it)[MuseViewModel::class.java] }
        until("Модель не загрузилась", 90) { vm.state.value.phase !in setOf(Phase.LOADING, Phase.BROKEN) }
        snap("real_home")
        scene.onActivity { vm.update { Settings(precise = false, speak = false) } }
        fun command(text: String) = scene.onActivity { vm.onWake(); vm.onCommand(text, ShortArray(0)) }

        command("включи музыку с телефона")
        until("Файлы не играют: ${vm.state.value}") { audio.isMusicActive && vm.state.value.now?.playing == true }
        snap("real_files")
        command("пауза")
        until("Не встало на паузу") { vm.state.value.now?.playing == false }
        until("Звук не затих") { !audio.isMusicActive }
        command("вруби музыку")
        until("Не продолжило") { vm.state.value.now?.playing == true }
        command("громкость тридцать")
        until("Громкость: ${vm.state.value.volume}") { vm.state.value.volume in 24..36 }
        command("включи песню вторая мелодия с телефона")
        until("Не нашло песню: ${vm.state.value.now} в ${LocalLibrary.songs(app)}") { vm.state.value.now?.title == "Вторая мелодия" }
        command("выключи музыку")
        until("Не выключило") { !audio.isMusicActive }
    }

    /** Чужой плеер: запуск по поиску и по ссылке, возвращение в Muse, управление. */
    @Test fun otherPlayer(): Unit = ActivityScenario.launch(MainActivity::class.java).use { scene ->
        lateinit var vm: MuseViewModel
        scene.onActivity { vm = ViewModelProvider(it)[MuseViewModel::class.java] }
        until("Модель не загрузилась", 90) { vm.state.value.phase !in setOf(Phase.LOADING, Phase.BROKEN) }
        until("Нет доступа к плеерам") { vm.state.value.access.players && vm.state.value.access.overlay || run { scene.onActivity { vm.refresh() }; false } }
        scene.onActivity { vm.update { Settings(playlists = listOf(mine), precise = false, speak = false) } }
        fun command(text: String) = scene.onActivity { vm.onWake(); vm.onCommand(text, ShortArray(0)) }

        command("включи кино группа крови")
        until("Поиск не сработал: ${vm.state.value}") { vm.state.value.reply.startsWith("Играет") }
        until("Muse не вернулась на экран") { scene.state == Lifecycle.State.RESUMED }
        until("Плеер не виден") { vm.state.value.now?.title == "поиск кино группа крови" }
        snap("real_other")
        command("следующий трек")
        until("Следующий не сработал") { vm.state.value.now?.title == "следующий" }
        command("пауза")
        until("Пауза не сработала") { vm.state.value.now?.playing == false }
        command("вруби мой плейлист")
        until("Плейлист не заиграл: ${vm.state.value}", 20) {
            vm.state.value.now?.playing == true && vm.state.value.now?.title?.startsWith("spotify:playlist:abc") == true
        }
        until("Muse не вернулась после плейлиста") { scene.state == Lifecycle.State.RESUMED }
        command("пауза")
    }

    /** «Поделиться» из плеера открывает добавление плейлиста. */
    @Test fun share() {
        val i = Intent(app, MainActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "Мой плейлист https://open.spotify.com/playlist/37i9dQZF1DX?si=1")
        ActivityScenario.launch<MainActivity>(i).use {
            snap("real_share")
        }
    }

    /** Экраны со всеми состояниями: картинки смотрит человек. */
    @Test fun screens(): Unit = ActivityScenario.launch(MainActivity::class.java).use { scene ->
        val level = mutableFloatStateOf(0.1f)
        val lists = listOf(mine, Playlist(2, "для качалки, спорт", Service.YTMUSIC, "x"), Playlist(3, "дорога", Service.FILES))
        val base = UiState(
            phase = Phase.WAITING, speaker = Speaker("JBL Flip Essential", 80), ours = true, volume = 45,
            now = NowPlaying("Группа крови", "Кино", "Spotify", true, null), settings = Settings(playlists = lists),
            access = Access(true, true, true, true, true),
        )
        fun show(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
            scene.onActivity { it.setContent { MuseTheme { content() } } }
            snap(name)
        }
        show("home_waiting") { HomeScreen(base, level, HomeActions()) }
        level.floatValue = 0.8f
        show("home_listening") { HomeScreen(base.copy(phase = Phase.LISTENING, heard = "вруби мой плейлист"), level, HomeActions()) }
        show("home_no_speaker") {
            HomeScreen(UiState(phase = Phase.NO_SPEAKER, volume = 30, access = Access(mic = true)), level, HomeActions())
        }
        show("home_other_speaker") {
            HomeScreen(base.copy(phase = Phase.NO_SPEAKER, speaker = Speaker("Boombox Кухня", null), ours = false), level, HomeActions())
        }
        show("home_no_mic") { HomeScreen(UiState(phase = Phase.NO_MIC), level, HomeActions()) }
        show("settings_new") { SettingsScreen(base.copy(access = Access(mic = true)), SettingsActions()) }
        show("settings_done") { SettingsScreen(base, SettingsActions()) }
        show("playlist_new") { PlaylistScreen(Playlist(9, "", Service.SPOTIFY), true, true, {}, { emptyList() }, {}, {}, {}) }
        show("playlist_link") { PlaylistScreen(mine, false, true, {}, { emptyList() }, {}, {}, {}) }
        show("playlist_files") {
            PlaylistScreen(lists[2], false, true, {}, { List(12) { Song(it.toLong(), "Песня $it", "Артист") } }, {}, {}, {})
        }
    }
}

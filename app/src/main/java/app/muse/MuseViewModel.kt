package app.muse

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings.canDrawOverlays
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.muse.audio.Feedback
import app.muse.audio.Speaker
import app.muse.audio.SpeakerWatcher
import app.muse.music.FileController
import app.muse.music.Launch
import app.muse.music.Launcher
import app.muse.music.Links
import app.muse.music.LocalLibrary
import app.muse.music.NowPlaying
import app.muse.music.Players
import app.muse.music.Playlist
import app.muse.music.Service
import app.muse.music.Song
import app.muse.music.matching
import app.muse.voice.Command
import app.muse.voice.CommandParser
import app.muse.voice.Mic
import app.muse.voice.PreciseRecognizer
import app.muse.voice.SpeechModel
import app.muse.voice.VoiceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Phase {
    LOADING,      // распаковывается модель
    NO_MIC,       // нет разрешения на микрофон
    NO_SPEAKER,   // колонка не подключена, имя не ждём
    WAITING,      // ждём имя
    LISTENING,    // слушаем команду
    WORKING,      // выполняем
    BROKEN,       // модель не загрузилась
}

data class Access(
    val mic: Boolean = false,
    val bluetooth: Boolean = false,
    val music: Boolean = false,
    val players: Boolean = false,
    val overlay: Boolean = false,
)

data class UiState(
    val phase: Phase = Phase.LOADING,
    val speaker: Speaker? = null,
    /** Подключена своя колонка: JBL или отмеченная вручную. */
    val ours: Boolean = false,
    val heard: String = "",
    val reply: String = "",
    val now: NowPlaying? = null,
    val volume: Int = 0,
    val settings: Settings = Settings(),
    val access: Access = Access(),
    val missing: Set<Service> = emptySet(),
    /** Ссылка пришла через «Поделиться»: открыть добавление плейлиста. */
    val shared: String? = null,
)

class MuseViewModel(app: Application) : AndroidViewModel(app), VoiceEngine.Listener {
    private val store = SettingsStore(app)
    private val players = Players(app)
    private val launcher = Launcher(app, players)
    private val files = FileController(app)
    private val feedback = Feedback(app)
    private val watcher = SpeakerWatcher(app)
    private val precise = PreciseRecognizer(app)
    private var engine: VoiceEngine? = null

    private val _state = MutableStateFlow(UiState(settings = store.load()))
    val state: StateFlow<UiState> = _state
    private val _level = MutableStateFlow(0f)
    val level: StateFlow<Float> = _level

    private var visible = false
    private var failed = false
    private var work: Job? = null
    /** Попросили команду кнопкой: выполняется в потоке микрофона, движок не рассчитан на два потока. */
    @Volatile private var wantCommand = false
    @Volatile private var wantCancel = false
    @Volatile private var byButton = false

    private val engineLock = Any()

    private val mic = Mic(app) { data, size, level ->
        _level.value = level
        // При быстром перезапуске старый поток микрофона может ещё дочитывать свой кусок
        synchronized(engineLock) { hear(data, size) }
    }

    private fun hear(data: ShortArray, size: Int) {
        val e = engine ?: return
        if (wantCancel) {
            wantCancel = false
            e.cancel()
        }
        if (feedback.speaking || _state.value.phase == Phase.WORKING) return
        if (wantCommand) {
            wantCommand = false
            e.startCommand()
            byButton = true
        }
        e.feed(data, size)
    }

    init {
        watcher.start()
        viewModelScope.launch { watcher.speaker.collect { refresh() } }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { VoiceEngine(SpeechModel.load(app), this@MuseViewModel) } }
            engine = result.getOrNull()
            failed = result.isFailure
            result.exceptionOrNull()?.let { android.util.Log.e("Muse", "Модель не загрузилась", it) }
            refresh()
        }
        viewModelScope.launch {
            while (true) {
                if (visible) _state.update { it.copy(now = players.now() ?: files.now(), volume = players.volume) }
                delay(700)
            }
        }
    }

    // Экран

    fun onVisible(v: Boolean) {
        visible = v
        if (v) watcher.refresh() else stopListening()
        refresh()
    }

    private fun stopListening() {
        wantCommand = false
        if (_state.value.phase == Phase.LISTENING) {
            wantCancel = true
            feedback.release()
        }
    }

    /** Пересчитывает, что сейчас можно, и включает или выключает микрофон. */
    fun refresh() {
        val app = getApplication<Application>()
        fun granted(p: String) = ContextCompat.checkSelfPermission(app, p) == PackageManager.PERMISSION_GRANTED
        val access = Access(
            mic = granted(Manifest.permission.RECORD_AUDIO),
            bluetooth = Build.VERSION.SDK_INT < 31 || granted(Manifest.permission.BLUETOOTH_CONNECT),
            music = granted(MUSIC_PERMISSION),
            players = players.hasAccess,
            overlay = canDrawOverlays(app),
        )
        val speaker = watcher.speaker.value
        val s = _state.value
        val ours = speaker != null && (speaker.isJbl || speaker.name in s.settings.speakers)
        val busy = s.phase == Phase.LISTENING || s.phase == Phase.WORKING
        val phase = when {
            failed -> Phase.BROKEN
            engine == null -> Phase.LOADING
            !access.mic -> Phase.NO_MIC
            busy && visible -> s.phase
            work?.isActive == true -> Phase.WORKING
            !ours -> Phase.NO_SPEAKER
            else -> Phase.WAITING
        }
        _state.update {
            it.copy(
                phase = phase, speaker = speaker, ours = ours, access = access, volume = players.volume,
                missing = Service.entries.filterNot(launcher::installed).toSet(),
            )
        }
        if (visible && phase in setOf(Phase.WAITING, Phase.LISTENING, Phase.WORKING)) {
            if (!mic.start()) say("Микрофон занят другим приложением")
        } else {
            mic.stop()
            _level.value = 0f
        }
    }

    /** Нажали на диффузор: слушаем команду без имени, даже если колонки нет. */
    fun tapCone() {
        when (_state.value.phase) {
            Phase.LISTENING -> {
                wantCancel = true
                back()
            }
            Phase.WAITING, Phase.NO_SPEAKER -> {
                wantCommand = true
                if (!mic.start()) say("Микрофон занят другим приложением")
            }
            else -> Unit
        }
    }

    fun update(change: (Settings) -> Settings) {
        _state.update { it.copy(settings = change(it.settings)) }
        store.save(_state.value.settings)
        refresh()
    }

    fun savePlaylist(p: Playlist) = update { s ->
        val old = s.playlists.indexOfFirst { it.id == p.id }
        s.copy(playlists = if (old < 0) s.playlists + p else s.playlists.toMutableList().also { it[old] = p })
    }

    fun deletePlaylist(p: Playlist) = update { s -> s.copy(playlists = s.playlists.filterNot { it.id == p.id }) }

    fun trustSpeaker() {
        val name = _state.value.speaker?.name ?: return
        update { it.copy(speakers = it.speakers + name) }
    }

    fun onShared(text: String) = _state.update { it.copy(shared = Links.find(text) ?: text) }
    fun sharedHandled() = _state.update { it.copy(shared = null) }
    fun setVolume(percent: Int) {
        players.volume = percent
        _state.update { it.copy(volume = players.volume) }
    }

    suspend fun songs(): List<Song> = withContext(Dispatchers.IO) { LocalLibrary.songs(getApplication()) }

    // Кнопки плеера

    fun togglePlay() = if (_state.value.now?.playing ?: players.soundOn) pause() else resume()
    fun next() = files.active?.takeIf { it.isPlaying }?.seekToNextMediaItem() ?: players.next()
    fun previous() = files.active?.takeIf { it.isPlaying }?.seekToPreviousMediaItem() ?: players.previous()
    private fun pause() = files.active?.takeIf { it.isPlaying }?.pause() ?: players.pause()
    private fun resume() {
        val own = files.active
        if (own != null && players.now()?.app.let { it == null || it == "Muse" }) own.play() else players.play()
    }

    fun play(p: Playlist) = task { perform(Command.Play(p)) }

    // Голос: всё ниже приходит из потока микрофона

    override fun onWake() {
        byButton = false
        feedback.duck()
        _state.update { it.copy(phase = Phase.LISTENING, heard = "", reply = "") }
    }

    override fun onPartial(text: String) = _state.update { it.copy(heard = text) }

    override fun onCommand(text: String, pcm: ShortArray) {
        viewModelScope.launch {
            if (text.isEmpty()) {
                back()
                return@launch
            }
            _state.update { it.copy(heard = text) }
            task {
                var command = CommandParser.parse(text, _state.value.settings.playlists)
                if ((command is Command.Search || command is Command.Unknown && byButton) && _state.value.settings.precise) {
                    precise.recognize(pcm)?.let { better ->
                        val again = CommandParser.parse(better, _state.value.settings.playlists)
                        if (again !is Command.Unknown) {
                            command = again
                            _state.update { it.copy(heard = better.lowercase()) }
                        }
                    }
                }
                perform(command)
            }
        }
    }

    // Выполнение

    private fun task(block: suspend () -> Unit) {
        work?.cancel()
        _state.update { it.copy(phase = Phase.WORKING, reply = "") }
        work = viewModelScope.launch {
            try {
                block()
            } finally {
                feedback.release()
            }
        }.also { job ->
            job.invokeOnCompletion { viewModelScope.launch { if (work === job) back() } }
        }
    }

    private fun back() {
        work = null
        feedback.release()
        _state.update { it.copy(phase = Phase.WAITING) }
        refresh()
    }

    private suspend fun perform(c: Command) {
        when (c) {
            is Command.Pause -> {
                // Музыка молчит, значит просили не «выруби», а «вруби»
                if (c.unsure && !players.soundOn) return perform(Command.PlayAnything(null))
                pause()
                say("Пауза", aloud = false)
            }
            Command.Resume -> { resume(); say("Играю дальше", aloud = false) }
            Command.Next -> { next(); say("Следующий", aloud = false) }
            Command.Previous -> { previous(); say("Предыдущий", aloud = false) }
            is Command.VolumeBy -> { players.changeVolume(c.percent); say("Громкость ${players.volume}%", aloud = false) }
            is Command.VolumeTo -> { players.volume = c.percent; say("Громкость ${players.volume}%", aloud = false) }
            Command.WhatPlays -> {
                val now = players.now() ?: files.now()
                say(
                    when {
                        now != null -> listOf(now.artist, now.title).filter { it.isNotBlank() }.joinToString(", ")
                        !players.hasAccess -> "Не вижу плеер. Включи управление плеером в настройках Muse"
                        else -> "Сейчас ничего не играет"
                    },
                )
            }
            is Command.Play -> playList(c.playlist)
            is Command.PlayAnything -> {
                // Музыка уже играет, значит просили «выруби»
                if (c.unsure && players.soundOn) return perform(Command.Pause())
                playAnything(c.service)
            }
            is Command.Search -> search(c.query, c.service ?: _state.value.settings.service)
            // Имя могло послышаться в разговоре, поэтому вслух об этом не говорим
            is Command.Unknown -> say("Не поняла: ${c.text}", aloud = byButton)
        }
    }

    private suspend fun playList(p: Playlist) {
        say("Включаю «${p.title}»", aloud = false)
        if (p.service == Service.FILES) {
            val all = songs()
            val chosen = if (p.tracks.isEmpty()) all else p.tracks.mapNotNull { id -> all.firstOrNull { it.id == id } }
            return playFiles(chosen, shuffle = p.tracks.isEmpty())
        }
        val link = Links.parse(p.link) ?: return say("В плейлисте «${p.title}» сломана ссылка")
        report(link.service, launcher.link(link, comeBack()), p.title)
    }

    private suspend fun playAnything(service: Service?) {
        val s = _state.value.settings
        if (service == null) {
            players.current()?.let { it.transportControls.play(); return say("Играю", aloud = false) }
            s.playlists.firstOrNull()?.let { return playList(it) }
        }
        val target = service ?: s.service
        say("Включаю ${target.title}", aloud = false)
        if (target == Service.FILES) playFiles(songs(), shuffle = true)
        else report(target, launcher.resume(target, comeBack()), target.title)
    }

    private suspend fun search(query: String, s: Service) {
        say("Ищу «$query»", aloud = false)
        if (s == Service.FILES) {
            val found = songs().matching(query)
            return if (found.isEmpty()) say("Не нашла на телефоне: $query") else playFiles(found, shuffle = false)
        }
        report(s, launcher.search(s, query, comeBack()), query)
    }

    private suspend fun playFiles(songs: List<Song>, shuffle: Boolean) {
        when {
            !_state.value.access.music -> say("Нужен доступ к музыке на телефоне. Включи его в настройках Muse")
            songs.isEmpty() -> say("На телефоне нет такой музыки")
            else -> files.play(songs, shuffle)
        }
    }

    private fun report(s: Service, result: Launch, what: String) = when (result) {
        Launch.PLAYING -> say("Играет: $what", aloud = false)
        Launch.OPENED -> say("Открыла ${s.title}, но звука не вижу. Нажми там «играть»", aloud = false)
        Launch.NOT_INSTALLED -> say("${s.title} не установлен")
        Launch.FAILED -> say("${s.title} не смог это открыть")
    }

    private fun comeBack() = _state.value.settings.comeBack

    private fun say(text: String, aloud: Boolean = true) {
        _state.update { it.copy(reply = text) }
        if (aloud && _state.value.settings.speak) feedback.say(text)
        viewModelScope.launch {
            delay(6000)
            _state.update { if (it.reply == text && it.phase != Phase.WORKING) it.copy(reply = "") else it }
        }
    }

    override fun onCleared() {
        mic.stop()
        watcher.stop()
        feedback.close()
        files.close()
    }

    companion object {
        val MUSIC_PERMISSION =
            if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
    }
}

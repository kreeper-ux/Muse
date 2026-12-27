package app.muse

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.muse.music.Links
import app.muse.music.Playlist
import app.muse.music.Service
import app.muse.ui.HomeActions
import app.muse.ui.HomeScreen
import app.muse.ui.MuseTheme
import app.muse.ui.PlaylistScreen
import app.muse.ui.SettingsActions
import app.muse.ui.SettingsScreen
import android.provider.Settings as SystemSettings

class MainActivity : ComponentActivity() {
    private val vm: MuseViewModel by viewModels()
    private val ask = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        vm.refresh()
        // Дважды отказали, и система больше не спрашивает: остаются сведения о приложении
        if (granted.any { !it.value && !shouldShowRequestPermissionRationale(it.key) && it.key == Manifest.permission.RECORD_AUDIO }) openAppInfo()
    }

    private val basic = buildList {
        add(Manifest.permission.RECORD_AUDIO)
        add(MuseViewModel.MUSIC_PERMISSION)
        if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT)
        if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }.toTypedArray()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(0), SystemBarStyle.dark(0))
        // Muse слушает, только пока открыта, поэтому экран не гасим
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (savedInstanceState == null) handle(intent)

        setContent {
            val s by vm.state.collectAsStateWithLifecycle()
            val level = vm.level.collectAsStateWithLifecycle()
            var settings by remember { mutableStateOf(false) }
            var editing by remember { mutableStateOf<Playlist?>(null) }

            fun blank(link: String = "") = Playlist(
                System.currentTimeMillis(), if (s.settings.playlists.isEmpty()) "Мой плейлист" else "", Links.parse(link)?.service ?: Service.SPOTIFY, link,
            )
            LaunchedEffect(s.shared) {
                s.shared?.let {
                    editing = blank(it)
                    vm.sharedHandled()
                }
            }

            MuseTheme {
                val edit = editing
                when {
                    edit != null -> {
                        BackHandler { editing = null }
                        PlaylistScreen(
                            edit, isNew = s.settings.playlists.none { it.id == edit.id }, musicAllowed = s.access.music,
                            askMusic = { ask.launch(arrayOf(MuseViewModel.MUSIC_PERMISSION)) }, loadSongs = vm::songs,
                            onSave = { vm.savePlaylist(it); editing = null },
                            onDelete = { vm.deletePlaylist(edit); editing = null },
                            onBack = { editing = null },
                        )
                    }
                    settings -> {
                        BackHandler { settings = false }
                        SettingsScreen(
                            s,
                            SettingsActions(
                                back = { settings = false },
                                askBasic = { ask.launch(basic) },
                                askPlayers = { open(SystemSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS) },
                                askOverlay = { open(SystemSettings.ACTION_MANAGE_OVERLAY_PERMISSION, ours = true) },
                                openAppInfo = ::openAppInfo,
                                edit = { editing = it },
                                change = vm::update,
                            ),
                        )
                    }
                    else -> HomeScreen(
                        s, level,
                        HomeActions(
                            tapCone = vm::tapCone,
                            askMic = { ask.launch(basic) },
                            openBluetooth = { open(SystemSettings.ACTION_BLUETOOTH_SETTINGS) },
                            trustSpeaker = vm::trustSpeaker,
                            openSettings = { settings = true },
                            play = vm::play,
                            add = { editing = blank() },
                            toggle = { vm.togglePlay() },
                            next = { vm.next() },
                            previous = { vm.previous() },
                            volume = vm::setVolume,
                        ),
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        if (intent.action == Intent.ACTION_SEND) intent.getStringExtra(Intent.EXTRA_TEXT)?.let(vm::onShared)
    }

    override fun onStart() {
        super.onStart()
        vm.onVisible(true)
    }

    override fun onResume() {
        super.onResume()
        vm.refresh()
    }

    override fun onStop() {
        vm.onVisible(false)
        super.onStop()
    }

    private fun openAppInfo() = open(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS, ours = true)

    private fun open(action: String, ours: Boolean = false) {
        val i = Intent(action)
        if (ours) i.data = Uri.parse("package:$packageName")
        runCatching { startActivity(i) }
    }
}

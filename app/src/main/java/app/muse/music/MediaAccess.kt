package app.muse.music

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.view.KeyEvent
import androidx.core.app.NotificationManagerCompat

/** Пустая служба: Android отдаёт список плееров только приложениям с доступом к уведомлениям. */
class MediaAccess : NotificationListenerService()

data class NowPlaying(val title: String, val artist: String, val app: String, val playing: Boolean, val cover: Bitmap?)

/** Управляет любым плеером. С доступом к уведомлениям точно, без него медиакнопками, как гарнитура. */
class Players(private val context: Context) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val sessions = context.getSystemService(MediaSessionManager::class.java)
    private val component = ComponentName(context, MediaAccess::class.java)

    val hasAccess get() = context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)
    val soundOn get() = audio.isMusicActive

    private fun all(): List<MediaController> =
        if (hasAccess) runCatching { sessions.getActiveSessions(component) }.getOrDefault(emptyList()) else emptyList()

    fun of(pkg: String) = all().firstOrNull { it.packageName == pkg }

    /** Тот, что играет сейчас, иначе последний активный. */
    fun current(): MediaController? = all().let { list -> list.firstOrNull { it.isPlaying } ?: list.firstOrNull() }

    fun now(): NowPlaying? {
        val c = current() ?: return null
        val m = c.metadata ?: return null
        val title = m.getString(MediaMetadata.METADATA_KEY_TITLE) ?: m.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE) ?: return null
        val app = runCatching {
            context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(c.packageName, 0)).toString()
        }.getOrDefault(Service.entries.firstOrNull { it.pkg == c.packageName }?.title.orEmpty())
        return NowPlaying(
            title, m.getString(MediaMetadata.METADATA_KEY_ARTIST).orEmpty(), app, c.isPlaying,
            m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: m.getBitmap(MediaMetadata.METADATA_KEY_ART),
        )
    }

    fun play(): Unit = send(KeyEvent.KEYCODE_MEDIA_PLAY) { play() }
    fun pause(): Unit = send(KeyEvent.KEYCODE_MEDIA_PAUSE) { pause() }
    fun next(): Unit = send(KeyEvent.KEYCODE_MEDIA_NEXT) { skipToNext() }
    fun previous(): Unit = send(KeyEvent.KEYCODE_MEDIA_PREVIOUS) { skipToPrevious() }

    private fun send(key: Int, action: MediaController.TransportControls.() -> Unit) {
        val c = current()
        if (c != null) return c.transportControls.action()
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, key))
        audio.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, key))
    }

    var volume: Int
        get() = Math.round(audio.getStreamVolume(STREAM) * 100f / audio.getStreamMaxVolume(STREAM))
        set(percent) {
            val max = audio.getStreamMaxVolume(STREAM)
            runCatching { audio.setStreamVolume(STREAM, Math.round(percent.coerceIn(0, 100) * max / 100f), 0) }
        }

    /** Шаг громкости крупнее процента, поэтому «громче» обязано сдвинуть хотя бы на одно деление. */
    fun changeVolume(percent: Int) {
        val max = audio.getStreamMaxVolume(STREAM)
        val now = audio.getStreamVolume(STREAM)
        val step = Math.round(percent * max / 100f).let { if (it == 0) Integer.signum(percent) else it }
        runCatching { audio.setStreamVolume(STREAM, (now + step).coerceIn(0, max), 0) }
    }

    private companion object { const val STREAM = AudioManager.STREAM_MUSIC }
}

val MediaController.isPlaying get() = playbackState?.state == PlaybackState.STATE_PLAYING ||
    playbackState?.state == PlaybackState.STATE_BUFFERING

val MediaController.track get() = metadata?.run {
    getString(MediaMetadata.METADATA_KEY_TITLE) + "|" + getString(MediaMetadata.METADATA_KEY_ARTIST)
}

fun MediaController.can(action: Long) = (playbackState?.actions ?: 0L) and action != 0L

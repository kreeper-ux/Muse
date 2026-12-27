package app.muse.music

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.media.session.PlaybackState
import android.net.Uri
import android.provider.MediaStore
import app.muse.MainActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

enum class Launch { PLAYING, OPENED, NOT_INSTALLED, FAILED }

/**
 * Запускает музыку в Spotify, YouTube Music и Яндексе.
 * Сначала тихо, через уже живой плеер. Не вышло, открываем приложение, ждём звук и возвращаемся в Muse.
 */
class Launcher(private val context: Context, private val players: Players) {
    fun installed(s: Service) = s == Service.FILES ||
        runCatching { context.packageManager.getPackageInfo(s.pkg, 0) }.isSuccess

    suspend fun link(link: MusicLink, comeBack: Boolean): Launch {
        val s = link.service
        if (!installed(s)) return Launch.NOT_INSTALLED
        val quiet = attempt(s, PlaybackState.ACTION_PLAY_FROM_URI) { playFromUri(Uri.parse(link.uri), null) }
        if (quiet) return Launch.PLAYING
        val intents = buildList {
            if (s == Service.SPOTIFY && link.uri.startsWith("spotify:")) add(playIntent(s).setData(Uri.parse(link.uri)))
            link.open.forEach { add(view(s, it)) }
        }
        return open(s, intents, comeBack) { c ->
            if (c.can(PlaybackState.ACTION_PLAY_FROM_URI)) c.transportControls.playFromUri(Uri.parse(link.uri), null)
            else c.transportControls.play()
        }
    }

    suspend fun search(s: Service, query: String, comeBack: Boolean): Launch {
        if (!installed(s)) return Launch.NOT_INSTALLED
        val quiet = attempt(s, PlaybackState.ACTION_PLAY_FROM_SEARCH) { playFromSearch(query, null) }
        if (quiet) return Launch.PLAYING
        val play = playIntent(s).putExtra(SearchManager.QUERY, query)
            .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
        return open(s, listOf(play, view(s, Links.search(s, query))), comeBack) { c ->
            if (c.can(PlaybackState.ACTION_PLAY_FROM_SEARCH)) c.transportControls.playFromSearch(query, null)
        }
    }

    /** «Вруби музыку»: просто продолжить в этом сервисе. */
    suspend fun resume(s: Service, comeBack: Boolean): Launch {
        if (!installed(s)) return Launch.NOT_INSTALLED
        if (attempt(s, 0, mustChange = false) { play() }) return Launch.PLAYING
        val main = context.packageManager.getLaunchIntentForPackage(s.pkg) ?: return Launch.FAILED
        return open(s, listOf(main), comeBack) { it.transportControls.play() }
    }

    private suspend fun attempt(
        s: Service, action: Long, mustChange: Boolean = true,
        command: android.media.session.MediaController.TransportControls.() -> Unit,
    ): Boolean {
        val c = players.of(s.pkg) ?: return false
        if (action != 0L && !c.can(action)) return false
        val before = c.track.takeIf { c.isPlaying && mustChange }
        c.transportControls.command()
        return withTimeoutOrNull(3000) {
            while (!(c.isPlaying && c.track != before)) delay(150)
            true
        } ?: false
    }

    private suspend fun open(
        s: Service, intents: List<Intent>, comeBack: Boolean, push: (android.media.session.MediaController) -> Unit,
    ): Launch {
        val old = players.of(s.pkg)
        val before = old?.track.takeIf { old?.isPlaying == true }
        val hadSound = players.soundOn
        val opened = intents.any { runCatching { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }
        if (!opened) return Launch.FAILED

        var pushed = false
        val playing = withTimeoutOrNull(9000) {
            var waited = 0
            while (true) {
                delay(250)
                waited += 250
                val c = players.of(s.pkg)
                if (c != null) {
                    if (c.isPlaying && c.track != before && c.metadata != null) return@withTimeoutOrNull true
                    if (!pushed && waited >= 3000) {
                        pushed = true
                        push(c)
                    }
                } else if (!players.hasAccess && waited >= 3500) {
                    // Плеер не виден. Звук появился, значит играет; нет, жмём кнопку «играть»
                    if (players.soundOn && (!hadSound || waited >= 5000)) return@withTimeoutOrNull true
                    if (!pushed && !players.soundOn) {
                        pushed = true
                        players.play()
                    }
                }
            }
            @Suppress("UNREACHABLE_CODE") false
        } ?: false
        if (!playing) return Launch.OPENED
        if (comeBack) {
            runCatching {
                context.startActivity(
                    Intent(context, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
                )
            }
        }
        return Launch.PLAYING
    }

    private fun playIntent(s: Service) = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).setPackage(s.pkg)
    private fun view(s: Service, url: String) = Intent(Intent.ACTION_VIEW, Uri.parse(url)).setPackage(s.pkg)
}

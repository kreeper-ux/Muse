package app.muse.music

import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionToken
import app.muse.voice.Fuzzy
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class Song(val id: Long, val title: String, val artist: String)

/** Музыка, которая лежит на телефоне. */
object LocalLibrary {
    fun songs(context: Context): List<Song> = runCatching {
        val columns = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST)
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, columns,
            "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} > 30000", null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE",
        )?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(Song(c.getLong(0), c.getString(1).orEmpty(), c.getString(2).orEmpty().takeIf { it != "<unknown>" }.orEmpty()))
                }
            }
        }
    }.getOrNull().orEmpty()

    /** Песни, похожие на запрос: по названию, артисту или вместе. */
    fun search(songs: List<Song>, query: String): List<Song> {
        val scored = songs.map { s ->
            s to listOf(s.title, s.artist, "${s.artist} ${s.title}", "${s.title} ${s.artist}").maxOf {
                val inside = Fuzzy.key(query).length >= 4 && Fuzzy.key(it).contains(Fuzzy.key(query))
                if (inside) 0.95 else Fuzzy.similarity(it, query)
            }
        }.filter { it.second >= 0.65 }
        val best = scored.maxOfOrNull { it.second } ?: return emptyList()
        return scored.filter { it.second >= best - 0.1 }.sortedByDescending { it.second }.map { it.first }
    }
}

/** Плеер для своих файлов: играет и при закрытом приложении, управляется из шторки. */
class FilePlayer : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        session = MediaSession.Builder(this, player).setCallback(object : MediaSession.Callback {
            // Адрес файла между процессами не передаётся, восстанавливаем его по номеру
            override fun onAddMediaItems(
                mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: List<MediaItem>,
            ): ListenableFuture<List<MediaItem>> =
                Futures.immediateFuture(mediaItems.map { it.buildUpon().setUri(uri(it.mediaId.toLong())).build() })
        }).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onDestroy() {
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    companion object {
        fun uri(id: Long): Uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
    }
}

/** Пульт к FilePlayer из приложения. */
class FileController(private val context: Context) {
    private var controller: MediaController? = null
    val active get() = controller?.takeIf { it.isConnected && it.mediaItemCount > 0 }

    suspend fun play(songs: List<Song>, shuffle: Boolean) {
        val c = connect() ?: return
        c.setMediaItems(
            songs.map {
                MediaItem.Builder().setMediaId(it.id.toString())
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(it.title).setArtist(it.artist).build()).build()
            },
            if (shuffle) songs.indices.random() else 0, 0,
        )
        c.shuffleModeEnabled = shuffle
        c.repeatMode = MediaController.REPEAT_MODE_ALL
        c.prepare()
        c.play()
    }

    fun now(): NowPlaying? = active?.let {
        NowPlaying(
            it.mediaMetadata.title?.toString().orEmpty(), it.mediaMetadata.artist?.toString().orEmpty(),
            Service.FILES.title, it.isPlaying, null,
        )
    }

    private suspend fun connect(): MediaController? {
        controller?.takeIf { it.isConnected }?.let { return it }
        val future = MediaController.Builder(context, SessionToken(context, ComponentName(context, FilePlayer::class.java))).buildAsync()
        return suspendCancellableCoroutine { done ->
            future.addListener({
                val c = runCatching { future.get() }.getOrNull()
                controller = c
                if (done.isActive) done.resume(c)
            }, ContextCompat.getMainExecutor(context))
        }
    }

    fun close() {
        controller?.release()
        controller = null
    }
}

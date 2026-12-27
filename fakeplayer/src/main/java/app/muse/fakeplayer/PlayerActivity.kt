package app.muse.fakeplayer

import android.app.Activity
import android.app.SearchManager
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.widget.TextView
import kotlin.math.sin

/** Ведёт себя как Spotify: по поиску играет сразу, по ссылке только открывает и ждёт команду «играть». */
class PlayerActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(TextView(this).apply { text = "Тестовый плеер"; textSize = 30f })
        if (session == null) session = MediaSession(applicationContext, "fake").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = play(title)
                override fun onPause() = pause()
                override fun onPlayFromSearch(query: String?, extras: Bundle?) = play("поиск $query")
                override fun onSkipToNext() = play("следующий")
            })
            isActive = true
        }
        onNewIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val query = intent.getStringExtra(SearchManager.QUERY)
        if (query != null) play("поиск $query")
        else {
            title = intent.dataString ?: "просто музыка"
            show(false)
        }
    }

    companion object {
        private var session: MediaSession? = null
        private var title = ""
        private val sound by lazy {
            val rate = 22050
            val pcm = ShortArray(rate) { (sin(it * 0.06) * 4000).toInt().toShort() }
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
                .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC).setBufferSizeInBytes(pcm.size * 2).build()
                .apply { write(pcm, 0, pcm.size); setLoopPoints(0, pcm.size, -1) }
        }

        private fun play(what: String) {
            title = what
            sound.play()
            show(true)
        }

        private fun pause() {
            sound.pause()
            show(false)
        }

        private fun show(playing: Boolean) {
            session?.setMetadata(
                MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, "Проверка").build(),
            )
            session?.setPlaybackState(
                PlaybackState.Builder()
                    .setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_FROM_SEARCH or PlaybackState.ACTION_SKIP_TO_NEXT)
                    .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, 0, 1f).build(),
            )
        }
    }
}

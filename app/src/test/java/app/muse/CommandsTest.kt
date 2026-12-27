package app.muse

import app.muse.music.Links
import app.muse.music.Playlist
import app.muse.music.Service
import app.muse.music.Song
import app.muse.music.matching
import app.muse.voice.Command
import app.muse.voice.Command.*
import app.muse.voice.CommandParser
import app.muse.voice.Fuzzy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandsTest {
    private val mine = Playlist(1, "мой плейлист, любимое", Service.SPOTIFY, "spotify:playlist:1")
    private val gym = Playlist(2, "для качалки, качалка", Service.YTMUSIC, "x")
    private val phonk = Playlist(3, "Phonk", Service.FILES)
    private val all = listOf(mine, gym, phonk)

    private fun check(text: String, want: Command) = assertEquals(text, want, CommandParser.parse(text, all))

    @Test fun playback() {
        check("пауза", Pause())
        check("поставь на паузу", Pause())
        check("стоп", Pause())
        check("останови музыку", Pause())
        check("выключи музыку", Pause())
        check("выруби музыку", Pause(unsure = true))
        check("продолжи", Resume)
        check("следующий трек", Next)
        check("включи следующую песню", Next)
        check("переключи", Next)
        check("предыдущая песня", Previous)
        check("что играет", WhatPlays)
        check("как называется эта песня", WhatPlays)
        check("что это за трек", WhatPlays)
    }

    @Test fun volume() {
        check("громче", VolumeBy(10))
        check("сделай погромче пожалуйста", VolumeBy(10))
        check("намного тише", VolumeBy(-25))
        check("громче на двадцать", VolumeBy(20))
        check("громкость пятьдесят пять процентов", VolumeTo(55))
        check("громкость на 30%", VolumeTo(30))
        check("сделай громкость сто", VolumeTo(100))
        check("громкость на максимум", VolumeTo(100))
        check("звук на половину", VolumeTo(50))
        check("включи погромче", VolumeBy(10))
        check("громкость", Unknown("громкость"))
    }

    @Test fun playlists() {
        check("вруби мой плейлист", Play(mine))
        check("включи плей лист", Play(mine))
        check("включи любимое", Play(mine))
        check("включи любимые", Play(mine))
        check("вруби плейлист для качалки", Play(gym))
        check("поставь качалку", Play(gym))
        check("включи фонк", Play(phonk))
        check("вруби мой фонк", Play(phonk))
        check("качалка", Play(gym))
        check("включи плейлист в ютубе", Play(gym))
        assertEquals(PlayAnything(null), CommandParser.parse("включи мой плейлист", emptyList()))
    }

    @Test fun search() {
        check("включи музыку", PlayAnything(null))
        check("вруби музыку", PlayAnything(null, unsure = true))
        check("включи кино вспотевшее", Search("кино", Service.SPOTIFY))
        check("включи фонг", Play(phonk))
        check("вруби плэй лист фонд", Play(phonk))
        check("включи музыку в спотифай", PlayAnything(Service.SPOTIFY))
        check("включи музыку с телефона", PlayAnything(Service.FILES))
        check("включи песню звезда по имени солнце", Search("звезда по имени солнце", null))
        check("включи кино группа крови в яндекс музыке", Search("кино группа крови", Service.YANDEX))
        check("поставь линкин парк на ютубе", Search("линкин парк", Service.YTMUSIC))
        check("включи группу кино", Search("кино", null))
        check("включи песню что такое осень", Search("что такое осень", null))
        check("включи мой телефон", Search("мой телефон", null))
        check("погода завтра какая", Unknown("погода завтра какая"))
    }

    @Test fun names() {
        assertTrue(Fuzzy.similarity("Phonk", "фонк") > 0.95)
        assertTrue(Fuzzy.similarity("Rock", "рок") > 0.95)
        assertTrue(Fuzzy.similarity("Chill", "чил") > 0.95)
        assertTrue(Fuzzy.similarity("для сна", "качалка") < 0.5)
    }

    @Test fun ownFiles() {
        val songs = listOf(
            Song(1, "Первая мелодия", "Проверка"), Song(2, "Вторая мелодия", "Проверка"),
            Song(3, "In The End", "Linkin Park"), Song(4, "Numb (Official)", "Linkin Park"), Song(5, "Группа крови", "Кино"),
        )
        fun ids(q: String) = songs.matching(q).map { it.id }
        assertEquals(listOf(2L), ids("вторая мелодия"))
        assertEquals(listOf(3L, 4L), ids("линкин парк"))
        assertEquals(listOf(5L), ids("кино группа крови"))
        assertEquals(emptyList<Long>(), ids("третья симфония"))
    }

    @Test fun links() {
        val s = Links.parse("Послушай: https://open.spotify.com/intl-ru/playlist/37i9dQ?si=abc")!!
        assertEquals(Service.SPOTIFY, s.service)
        assertEquals("spotify:playlist:37i9dQ", s.uri)
        val y = Links.parse("https://music.youtube.com/playlist?list=PL123&si=x")!!
        assertEquals("https://music.youtube.com/watch?list=PL123", y.uri)
        assertEquals("https://music.youtube.com/watch?v=abc&list=PL1", Links.parse("https://youtu.be/abc?list=PL1")!!.uri)
        val ya = Links.parse("https://music.yandex.ru/users/brat/playlists/3?utm_medium=copy_link")!!
        assertEquals("yandexmusic://users/brat/playlists/3/?play=true", ya.open.first())
        assertNull(Links.parse("https://example.com/playlist/1"))
        assertNull(Links.parse("просто текст"))
    }
}

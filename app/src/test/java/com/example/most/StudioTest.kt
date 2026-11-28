package com.example.most

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 🎛️ Wideopodcast 1/1 z telefonu — czysty Kotlin, bez Androida (most/Studio.kt).
 *
 * Najważniejszy test w tym pliku to `ciszaGdyKatedraNieSlucha`: miks powstaje
 * w przeglądarce Katedry, więc bez niej telefon NIE MA prawa pokazać „● LIVE".
 */
@Suppress("UNCHECKED_CAST")
class StudioTest {

    private fun stan(json: String) = StanStudia.zJson(Json.parsuj(json) as Map<String, Any?>)

    @Test fun czytaPelnyStanZMostu() {
        val s = stan(
            """
            {"katedraSlucha":true,"sluchaczy":1,"odSekund":3,
             "stan":{"live":true,"nagrywa":false,"scena":"QUAD","program":"CAM_4_WEBBY",
                     "rezyser":"AUTO","mikrofon":true,"recSekundy":0,
                     "kamery":["CAM_4_WEBBY"],"kanaly":["YouTube Live","Twitch"],"komunikat":"● NA ANTENIE"},
             "kanaly":[{"id":"yt","nazwa":"YouTube Live","url":"rtmp://a/live2","wlaczony":true,"kluczMaska":"••••-1234","gotowy":true},
                       {"id":"kick","nazwa":"Kick","url":"rtmps://x/app","wlaczony":false,"kluczMaska":"••••-9999","gotowy":true}],
             "ffmpeg":true,"pokoj":{"kod":"K7M2QP","goscie":1}}
            """.trimIndent(),
        )
        assertTrue(s.katedraSlucha)
        assertTrue(s.obraz!!.live)
        assertEquals("QUAD", s.obraz!!.scena)
        assertEquals(listOf("CAM_4_WEBBY"), s.obraz!!.kamery)
        assertEquals("K7M2QP", s.pokoj)
        assertEquals(1, s.gosciWPokoju)
        assertEquals("● NA ANTENIE", s.opis())

        // Wyłączony Kick nie jest kanałem czynnym — „NA ANTENĘ" nie może go obiecywać.
        assertEquals(listOf("YouTube Live"), s.kanalyCzynne.map { it.nazwa })
        assertEquals("••••-1234", s.kanaly[0].kluczMaska)
    }

    @Test fun ciszaGdyKatedraNieSlucha() {
        val s = stan("""{"katedraSlucha":false,"sluchaczy":0,"stan":null,"kanaly":[],"ffmpeg":true,"pokoj":null}""")
        assertFalse(s.katedraSlucha)
        assertNull(s.obraz)
        assertNull(s.pokoj)
        assertTrue(s.opis().contains("otwórz Hub"))
    }

    @Test fun brakFfmpegWygrywaZKazdymInnymOpisem() {
        val s = stan("""{"katedraSlucha":true,"sluchaczy":1,"stan":{"live":true},"kanaly":[],"ffmpeg":false}""")
        assertTrue(s.opis().contains("ffmpeg"))
    }

    @Test fun pustyStanZnosiSieBezWyjatku() {
        val s = stan("""{}""")
        assertFalse(s.katedraSlucha)
        assertNull(s.obraz)
        assertEquals(0, s.sluchaczy)
        assertTrue(s.kanaly.isEmpty())
    }

    @Test fun poleceniaMajaKsztaltKtorySprawdzaMost() {
        assertEquals("""{"polecenie":"start-transmisje"}""", PolecenieStudia.StartTransmisje.doJson())
        assertEquals("""{"polecenie":"scena","wartosc":"PIP"}""", PolecenieStudia.Scena("PIP").doJson())
        assertEquals("""{"polecenie":"program","wartosc":"ORB"}""", PolecenieStudia.Program("ORB").doJson())
        // Mikrofon jedzie jako słowo, nie jako logika — tak go czyta most.
        assertEquals("""{"polecenie":"mikrofon","wartosc":"wylacz"}""", PolecenieStudia.Mikrofon(false).doJson())
        assertEquals("""{"polecenie":"orb","tekst":"Co to jest 0.00G?"}""", PolecenieStudia.Orb("Co to jest 0.00G?").doJson())
    }

    @Test fun nagranieBezTytuluNieWysylaPustegoPola() {
        assertEquals("""{"polecenie":"start-nagranie","mp4":false}""", PolecenieStudia.StartNagranie().doJson())
        assertEquals("""{"polecenie":"start-nagranie","mp4":false}""", PolecenieStudia.StartNagranie(tytul = "   ").doJson())
        assertEquals(
            """{"polecenie":"start-nagranie","mp4":true,"tytul":"Odcinek 7"}""",
            PolecenieStudia.StartNagranie(tytul = "Odcinek 7", mp4 = true).doJson(),
        )
    }

    @Test fun cudzyslowWPytaniuDoOrbaNieRozbijaJsona() {
        val json = PolecenieStudia.Orb("""powiedz "tak" i \ koniec""").doJson()
        val m = Json.parsuj(json) as Map<String, Any?>
        assertEquals("""powiedz "tak" i \ koniec""", m["tekst"])
    }

    @Test fun adresGosciaIdzieNaStroneMostuZKodemPokoju() {
        assertEquals("https://x.trycloudflare.com/gosc/?pokoj=K7M2QP", adresGoscia("https://x.trycloudflare.com/", "K7M2QP"))
        assertEquals(
            "https://x.trycloudflare.com/gosc/?pokoj=K7M2QP&nazwa=Pixel+8",
            adresGoscia("https://x.trycloudflare.com", "K7M2QP", "Pixel 8"),
        )
        // Pusta nazwa nie dokłada pustego parametru.
        assertEquals("https://x.y/gosc/?pokoj=AB12CD", adresGoscia("https://x.y", "AB12CD", "  "))
    }
}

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

    @Test fun czytaKameryKatedryZMeldunku() {
        val s = stan(
            """
            {"katedraSlucha":true,"sluchaczy":1,
             "stan":{"live":false,"kamery":["CAM_4_WEBBY"],
                     "urzadzenia":[{"id":"abc123","nazwa":"Pixel 9 (Windows Virtual Camera)"},
                                   {"id":"def456","nazwa":"USB2.0 HD UVC WebCam"}],
                     "gniazda":[{"gniazdo":"CAM_1_SONY_4K","urzadzenie":"abc123","czynne":false},
                                {"gniazdo":"CAM_4_WEBBY","urzadzenie":"","czynne":true}]},
             "kanaly":[],"ffmpeg":true}
            """.trimIndent(),
        )
        val o = s.obraz!!
        assertEquals(2, o.urzadzenia.size)
        assertEquals("Pixel 9 (Windows Virtual Camera)", o.nazwaWGniezdzie("CAM_1_SONY_4K"))
        // Puste urządzenie to prawidłowy wybór, nie brak danych.
        assertEquals("— domyślne urządzenie —", o.nazwaWGniezdzie("CAM_4_WEBBY"))
        assertEquals("abc123", o.wGniezdzie("CAM_1_SONY_4K"))
    }

    @Test fun nieznaneIdNieUdajeNazwyKamery() {
        val s = stan(
            """
            {"katedraSlucha":true,"stan":{"live":false,"urzadzenia":[],
             "gniazda":[{"gniazdo":"CAM_2_PHONE_A","urzadzenie":"duch","czynne":false}]},"ffmpeg":true}
            """.trimIndent(),
        )
        // Kamera odpięta po meldunku: NIE zmyślamy nazwy, mówimy wprost.
        assertEquals("urządzenie spoza listy", s.obraz!!.nazwaWGniezdzie("CAM_2_PHONE_A"))
    }

    @Test fun starszyHubBezListyKamerNieWywracaEkranu() {
        val s = stan("""{"katedraSlucha":true,"stan":{"live":true},"kanaly":[],"ffmpeg":true}""")
        assertTrue(s.obraz!!.urzadzenia.isEmpty())
        assertTrue(s.obraz!!.gniazda.isEmpty())
        assertEquals("— domyślne urządzenie —", s.obraz!!.nazwaWGniezdzie("CAM_1_SONY_4K"))
    }

    @Test fun pustaListaGniazdZnaczyStaraKarteHuba() {
        // Nowy Hub melduje gniazda ZAWSZE — brak listy to nie "nic nie wpięto",
        // tylko "ta karta jest sprzed tej funkcji". Ekran mówi wtedy co innego.
        val stary = stan("""{"katedraSlucha":true,"stan":{"live":false},"ffmpeg":true}""")
        assertFalse(stary.obraz!!.hubZnaGniazda)

        val nowy = stan(
            """
            {"katedraSlucha":true,"stan":{"live":false,"urzadzenia":[],
             "gniazda":[{"gniazdo":"CAM_1_SONY_4K","urzadzenie":"","czynne":false}]},"ffmpeg":true}
            """.trimIndent(),
        )
        assertTrue(nowy.obraz!!.hubZnaGniazda)
    }

    @Test fun polecenieKameryNiesieGniazdoIUrzadzenieZawsze() {
        assertEquals(
            """{"polecenie":"kamera","gniazdo":"CAM_1_SONY_4K","urzadzenie":"abc123"}""",
            PolecenieStudia.Kamera("CAM_1_SONY_4K", "abc123").doJson(),
        )
        // Puste pole MUSI pojechać — to znaczy „wróć do domyślnego urządzenia".
        assertEquals(
            """{"polecenie":"kamera","gniazdo":"CAM_4_WEBBY","urzadzenie":""}""",
            PolecenieStudia.Kamera("CAM_4_WEBBY", "").doJson(),
        )
    }

    @Test fun gniazdaKamerNieZawierajaOrba() {
        // ORB to rysunek na kanwie, nie urządzenie — nie da się w niego nic wsadzić.
        assertFalse(GNIAZDA_KAMER.any { it.first == "ORB" })
        assertEquals(4, GNIAZDA_KAMER.size)
    }

    @Test fun czytaRozmoweZOrbem() {
        val s = stan(
            """
            {"katedraSlucha":true,"stan":{"live":false,
             "orb":{"pytanie":"Jestes....","odpowiedz":"Jestem AI Orbem.","pracuje":false,"mozg":"CLOUD"}},
             "ffmpeg":true}
            """.trimIndent(),
        )
        val orb = s.obraz!!.orb!!
        assertEquals("Jestem AI Orbem.", orb.odpowiedz)
        assertEquals("CLOUD", orb.mozg)
        assertFalse(orb.pracuje)
    }

    @Test fun starszaKartaHubaNieMaRozmowyZOrbem() {
        // null to NIE "ORB milczy", tylko "ta karta jeszcze tego nie melduje".
        val s = stan("""{"katedraSlucha":true,"stan":{"live":false},"ffmpeg":true}""")
        assertNull(s.obraz!!.orb)
    }

    @Test fun mozgOrbaJedzieJakoSlowoZZamknietejListy() {
        assertEquals("""{"polecenie":"orb-mozg","wartosc":"CLOUD"}""", PolecenieStudia.OrbMozg("CLOUD").doJson())
        assertEquals("""{"polecenie":"orb-mozg","wartosc":"LOCAL"}""", PolecenieStudia.OrbMozg("LOCAL").doJson())
    }

    @Test fun czytaMikrofonyKatedry() {
        val s = stan(
            """
            {"katedraSlucha":true,"stan":{"live":false,
             "mikrofony":[{"id":"m1","nazwa":"RODE Wireless GO"},{"id":"m2","nazwa":"Mikrofon laptopa"}],
             "mikrofonUrzadzenie":"m1"},
             "ffmpeg":true}
            """.trimIndent(),
        )
        assertEquals(2, s.obraz!!.mikrofony.size)
        assertEquals("RODE Wireless GO", s.obraz!!.nazwaMikrofonu())
    }

    @Test fun pustyMikrofonZnaczyDzwiekZGniazdaKamery() {
        val s = stan("""{"katedraSlucha":true,"stan":{"live":false,"mikrofony":[]},"ffmpeg":true}""")
        assertEquals("— dźwięk z gniazda kamery —", s.obraz!!.nazwaMikrofonu())
    }

    @Test fun odpietyMikrofonNieUdajeNazwy() {
        val s = stan(
            """{"katedraSlucha":true,"stan":{"live":false,"mikrofony":[],"mikrofonUrzadzenie":"duch"},"ffmpeg":true}""",
        )
        assertEquals("mikrofon spoza listy", s.obraz!!.nazwaMikrofonu())
    }

    @Test fun polecenieMikrofonuNiesieUrzadzenieZawsze() {
        assertEquals(
            """{"polecenie":"mikrofon-urzadzenie","urzadzenie":"m1"}""",
            PolecenieStudia.MikrofonUrzadzenie("m1").doJson(),
        )
        // Puste = „wróć do dźwięku z kamery" — prawidłowy wybór, musi pojechać.
        assertEquals(
            """{"polecenie":"mikrofon-urzadzenie","urzadzenie":""}""",
            PolecenieStudia.MikrofonUrzadzenie("").doJson(),
        )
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

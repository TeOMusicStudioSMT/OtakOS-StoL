package com.example.most

import java.net.URLEncoder

/**
 * 🎛️ Wideopodcast 1/1 z telefonu — pilot studia i telefon jako kamera.
 *
 * ╔══════════════════════════════════════════════════════════════════════════╗
 * ║ FAKT, KTÓRY TRZEBA ZNAĆ, ZANIM SIĘ TU COKOLWIEK ZMIENI:                  ║
 * ║                                                                          ║
 * ║ MIKS POWSTAJE W PRZEGLĄDARCE KATEDRY — obraz na `<canvas>`, dźwięk       ║
 * ║ w AudioContext tej karty. Telefon NIE uruchamia transmisji; wysyła       ║
 * ║ polecenie do mostu, a most przekazuje je tej karcie. Gdy Hub jest        ║
 * ║ zamknięty, `katedraSlucha` = false i ekran ma powiedzieć to WPROST,      ║
 * ║ zamiast pokazywać przycisk, za którym nic nie stoi.                      ║
 * ╚══════════════════════════════════════════════════════════════════════════╝
 *
 * Przez Kwantowy Tunel idą stąd wyłącznie malutkie JSON-y. Ani jeden bajt wideo:
 *  · na antenę strumień leci z ffmpeg Katedry prosto na YouTube/Twitch/Kick,
 *  · na dysk — prosto do pliku w `_Nagrane_Podcasty`,
 *  · z telefonu-kamery obraz idzie po WebRTC **bezpośrednio po sieci lokalnej**
 *    (tunelem idzie sam uścisk dłoni — patrz `services/GoscStudioService.js`).
 */

/** Jeden kanał nadawania. Klucz NIGDY nie przychodzi jawnie — tylko `kluczMaska`. */
data class KanalStudia(
    val id: String,
    val nazwa: String,
    val url: String,
    val wlaczony: Boolean,
    val kluczMaska: String,
    val gotowy: Boolean,
) {
    /** Kanał, który realnie pójdzie na antenę: włączony I z kluczem na Moście. */
    val czynny: Boolean get() = wlaczony && gotowy

    companion object {
        fun zJson(m: Map<String, Any?>): KanalStudia? {
            val id = m.napis("id") ?: return null
            return KanalStudia(
                id = id,
                nazwa = m.napis("nazwa") ?: id,
                url = m.napis("url").orEmpty(),
                wlaczony = m.logika("wlaczony") ?: false,
                kluczMaska = m.napis("kluczMaska").orEmpty(),
                gotowy = m.logika("gotowy") ?: false,
            )
        }
    }
}

/**
 * Kamera, którą widzi przeglądarka Katedry (webcam, grabber HDMI, kamera
 * wirtualna Imaging Edge czy telefonu). Telefon NIE MA jak ich zobaczyć sam —
 * ta lista przychodzi w meldunku z Huba i tylko stamtąd.
 */
data class UrzadzenieKamery(val id: String, val nazwa: String) {
    companion object {
        fun zJson(m: Map<String, Any?>): UrzadzenieKamery? {
            val id = m.napis("id") ?: return null
            return UrzadzenieKamery(id = id, nazwa = m.napis("nazwa")?.takeIf { it.isNotBlank() } ?: id)
        }
    }
}

/** Co siedzi w gnieździe CAM_1..CAM_4 i czy to gniazdo w ogóle gra. */
data class GniazdoKamery(val gniazdo: String, val urzadzenie: String, val czynne: Boolean) {
    companion object {
        fun zJson(m: Map<String, Any?>): GniazdoKamery? {
            val g = m.napis("gniazdo") ?: return null
            return GniazdoKamery(
                gniazdo = g,
                urzadzenie = m.napis("urzadzenie").orEmpty(),
                czynne = m.logika("czynne") ?: false,
            )
        }
    }
}

/**
 * Rozmowa z Gościem ORBA. Pytanie z telefonu szło do Katedry, a odpowiedź
 * zostawała na jej ekranie — telefon nie dostawał NIC i wyglądało to na brak
 * połączenia (Suweren 2026-11-28: „nie ma połączenia z orbem"). Teraz wraca.
 */
data class RozmowaOrba(
    val pytanie: String,
    val odpowiedz: String,
    val pracuje: Boolean,
    /** LOCAL = model w Katedrze, CLOUD = Gemini kluczem mostu. Klucz zostaje w moście. */
    val mozg: String,
) {
    companion object {
        fun zJson(m: Map<String, Any?>) = RozmowaOrba(
            pytanie = m.napis("pytanie").orEmpty(),
            odpowiedz = m.napis("odpowiedz").orEmpty(),
            pracuje = m.logika("pracuje") ?: false,
            mozg = m.napis("mozg") ?: "LOCAL",
        )
    }
}

/** To, co REALNIE dzieje się w studiu — meldunek z przeglądarki Katedry. */
data class ObrazStudia(
    val live: Boolean,
    val nagrywa: Boolean,
    val scena: String?,
    val program: String?,
    val rezyser: String?,
    val mikrofon: Boolean,
    val recSekundy: Int,
    val kamery: List<String>,
    val kanaly: List<String>,
    val komunikat: String,
    /** Kamery widziane przez Katedrę. Pusto = starszy Hub albo brak zgody na kamerę. */
    val urzadzenia: List<UrzadzenieKamery> = emptyList(),
    /**
     * Mikrofony widziane przez Katedrę. Na antenę idzie ZAWSZE jeden —
     * dwa naraz to pogłos i sprzężenie (Suweren 2026-11-28).
     */
    val mikrofony: List<UrzadzenieKamery> = emptyList(),
    /** Pusty napis = dźwięk doczepiony do gniazda kamery (zachowanie sprzed wyboru). */
    val mikrofonUrzadzenie: String = "",
    val gniazda: List<GniazdoKamery> = emptyList(),
    /** null = starsza karta Huba, która jeszcze nie melduje rozmowy z ORBEM. */
    val orb: RozmowaOrba? = null,
) {
    /**
     * Czy karta Huba chodzi na kodzie, który w ogóle ZNA gniazda kamer.
     *
     * Nowy Hub melduje `gniazda` ZAWSZE — wszystkie cztery, choćby puste.
     * Pusta lista znaczy więc nie „nic nie wpięto", tylko „ta karta jest
     * sprzed tej funkcji". To rozróżnienie decyduje, co powiedzieć Suwerenowi:
     * „odśwież kartę" czy „sprawdź zgodę na kamerę" — dwie różne roboty.
     */
    val hubZnaGniazda: Boolean get() = gniazda.isNotEmpty()

    /** Nazwa mikrofonu na antenie; nieznane id NIE udaje nazwy. */
    fun nazwaMikrofonu(): String = when {
        mikrofonUrzadzenie.isBlank() -> "— dźwięk z gniazda kamery —"
        else -> mikrofony.firstOrNull { it.id == mikrofonUrzadzenie }?.nazwa ?: "mikrofon spoza listy"
    }

    /** Co siedzi w tym gnieździe — pusty napis znaczy „domyślne urządzenie". */
    fun wGniezdzie(gniazdo: String): String = gniazda.firstOrNull { it.gniazdo == gniazdo }?.urzadzenie.orEmpty()

    /** Nazwa do pokazania przy gnieździe; nieznane id nie udaje nazwy. */
    fun nazwaWGniezdzie(gniazdo: String): String {
        val id = wGniezdzie(gniazdo)
        if (id.isBlank()) return "— domyślne urządzenie —"
        return urzadzenia.firstOrNull { it.id == id }?.nazwa ?: "urządzenie spoza listy"
    }

    companion object {
        @Suppress("UNCHECKED_CAST")
        fun zJson(m: Map<String, Any?>) = ObrazStudia(
            live = m.logika("live") ?: false,
            nagrywa = m.logika("nagrywa") ?: false,
            scena = m.napis("scena"),
            program = m.napis("program"),
            rezyser = m.napis("rezyser"),
            mikrofon = m.logika("mikrofon") ?: true,
            recSekundy = (m.liczba("recSekundy") ?: 0.0).toInt(),
            kamery = m.lista("kamery").mapNotNull { it as? String },
            kanaly = m.lista("kanaly").mapNotNull { it as? String },
            komunikat = m.napis("komunikat").orEmpty(),
            urzadzenia = m.lista("urzadzenia").mapNotNull { (it as? Map<String, Any?>)?.let(UrzadzenieKamery::zJson) },
            mikrofony = m.lista("mikrofony").mapNotNull { (it as? Map<String, Any?>)?.let(UrzadzenieKamery::zJson) },
            mikrofonUrzadzenie = m.napis("mikrofonUrzadzenie").orEmpty(),
            gniazda = m.lista("gniazda").mapNotNull { (it as? Map<String, Any?>)?.let(GniazdoKamery::zJson) },
            orb = m.obiekt("orb")?.let(RozmowaOrba::zJson),
        )
    }
}

/**
 * Stan pilota widziany z telefonu.
 * `obraz == null` przy `katedraSlucha == false` to NIE błąd — to uczciwa cisza:
 * most nie widzi kanwy, więc bez żywej przeglądarki nie ma czego meldować.
 */
data class StanStudia(
    val katedraSlucha: Boolean,
    val sluchaczy: Int,
    val obraz: ObrazStudia?,
    val odSekund: Int?,
    val kanaly: List<KanalStudia>,
    val ffmpeg: Boolean,
    /** Kod pokoju gościa (telefon jako kamera) — null, gdy Katedra żadnego nie objęła. */
    val pokoj: String?,
    val gosciWPokoju: Int,
) {
    val kanalyCzynne: List<KanalStudia> get() = kanaly.filter { it.czynny }

    /** Jedno zdanie prawdy dla nagłówka ekranu. */
    fun opis(): String = when {
        !ffmpeg -> "Most nie ma ffmpeg — transmisja i konwersja nie ruszą."
        !katedraSlucha -> "Katedra nie słucha — otwórz Hub i zakładkę Wideopodcast 1/1."
        obraz == null -> "Katedra podłączona, ale jeszcze nie zameldowała stanu."
        obraz.live && obraz.nagrywa -> "● NA ANTENIE i ● NAGRYWA"
        obraz.live -> "● NA ANTENIE"
        obraz.nagrywa -> "● NAGRYWA"
        else -> "Studio gotowe, cisza na antenie."
    }

    companion object {
        @Suppress("UNCHECKED_CAST")
        fun zJson(m: Map<String, Any?>): StanStudia {
            val pokoj = m.obiekt("pokoj")
            return StanStudia(
                katedraSlucha = m.logika("katedraSlucha") ?: false,
                sluchaczy = (m.liczba("sluchaczy") ?: 0.0).toInt(),
                obraz = m.obiekt("stan")?.let(ObrazStudia::zJson),
                odSekund = m.liczba("odSekund")?.toInt(),
                kanaly = m.lista("kanaly").mapNotNull { (it as? Map<String, Any?>)?.let(KanalStudia::zJson) },
                ffmpeg = m.logika("ffmpeg") ?: false,
                pokoj = pokoj?.napis("kod"),
                gosciWPokoju = (pokoj?.liczba("goscie") ?: 0.0).toInt(),
            )
        }
    }
}

/**
 * Polecenie pilota. Nazwy MUSZĄ zgadzać się z `POLECENIA` w
 * `services/PilotStudiaService.js` — most odrzuca wszystko spoza swojej listy.
 */
sealed class PolecenieStudia(val nazwa: String) {
    object StartTransmisje : PolecenieStudia("start-transmisje")
    object StopTransmisje : PolecenieStudia("stop-transmisje")
    data class StartNagranie(val tytul: String? = null, val mp4: Boolean = false) : PolecenieStudia("start-nagranie")
    object StopNagranie : PolecenieStudia("stop-nagranie")
    data class Scena(val wartosc: String) : PolecenieStudia("scena")
    data class Program(val wartosc: String) : PolecenieStudia("program")
    data class Rezyser(val wartosc: String) : PolecenieStudia("rezyser")
    data class Mikrofon(val wlaczony: Boolean) : PolecenieStudia("mikrofon")
    data class Orb(val tekst: String) : PolecenieStudia("orb")

    /**
     * Wsadza urządzenie w gniazdo kamery przy maszynie Katedry.
     * Puste `urzadzenie` = „wróć do domyślnego" i jest prawidłowym wyborem,
     * dlatego pole leci ZAWSZE, także puste.
     */
    data class Kamera(val gniazdo: String, val urzadzenie: String) : PolecenieStudia("kamera")

    /** Czym ma myśleć ORB: LOCAL (model Katedry) albo CLOUD (Gemini z klucza mostu). */
    data class OrbMozg(val wartosc: String) : PolecenieStudia("orb-mozg")

    /** Który mikrofon idzie na antenę. Puste = dźwięk z gniazda kamery. */
    data class MikrofonUrzadzenie(val urzadzenie: String) : PolecenieStudia("mikrofon-urzadzenie")

    fun doJson(): String = when (this) {
        is StartNagranie -> buildString {
            append("""{"polecenie":${jsonNapis(nazwa)},"mp4":$mp4""")
            tytul?.takeIf { it.isNotBlank() }?.let { append(""","tytul":${jsonNapis(it)}""") }
            append('}')
        }
        is Scena -> """{"polecenie":${jsonNapis(nazwa)},"wartosc":${jsonNapis(wartosc)}}"""
        is Program -> """{"polecenie":${jsonNapis(nazwa)},"wartosc":${jsonNapis(wartosc)}}"""
        is Rezyser -> """{"polecenie":${jsonNapis(nazwa)},"wartosc":${jsonNapis(wartosc)}}"""
        is Mikrofon -> """{"polecenie":${jsonNapis(nazwa)},"wartosc":${jsonNapis(if (wlaczony) "wlacz" else "wylacz")}}"""
        is Orb -> """{"polecenie":${jsonNapis(nazwa)},"tekst":${jsonNapis(tekst)}}"""
        is Kamera -> """{"polecenie":${jsonNapis(nazwa)},"gniazdo":${jsonNapis(gniazdo)},"urzadzenie":${jsonNapis(urzadzenie)}}"""
        is OrbMozg -> """{"polecenie":${jsonNapis(nazwa)},"wartosc":${jsonNapis(wartosc)}}"""
        is MikrofonUrzadzenie -> """{"polecenie":${jsonNapis(nazwa)},"urzadzenie":${jsonNapis(urzadzenie)}}"""
        else -> """{"polecenie":${jsonNapis(nazwa)}}"""
    }
}

/** Układy obrazu i źródła programowe — te same, które zna PodcastCore. */
val SCENY_STUDIA = listOf("PROGRAM" to "Program", "QUAD" to "Quad", "PIP" to "PiP")
val ZRODLA_STUDIA = listOf(
    "CAM_1_SONY_4K" to "CAM 1",
    "CAM_2_PHONE_A" to "CAM 2",
    "CAM_3_PHONE_B" to "CAM 3",
    "CAM_4_WEBBY" to "CAM 4",
    "ORB" to "ORB",
)

/** Gniazda, w które da się wsadzić urządzenie. ORB go nie ma — to nie kamera. */
val GNIAZDA_KAMER = ZRODLA_STUDIA.filter { it.first != "ORB" }

/**
 * Adres strony gościa (telefon jako kamera): `<most>/gosc/?pokoj=KOD`.
 *
 * ⚠️ MUSI iść przez Kwantowy Tunel (https). `getUserMedia` działa wyłącznie
 * w bezpiecznym kontekście — pod `http://192.168.x.x:3001` przeglądarka odda
 * odmowę bez pytania. Sam obraz i tak poleci potem po sieci lokalnej, bo WebRTC
 * dogaduje się bezpośrednio; tunelem idzie tylko uścisk dłoni.
 */
fun adresGoscia(adres: String, pokoj: String, nazwa: String? = null): String =
    "${adres.trimEnd('/')}/gosc/?pokoj=${URLEncoder.encode(pokoj, "UTF-8")}" +
        (nazwa?.takeIf { it.isNotBlank() }?.let { "&nazwa=${URLEncoder.encode(it, "UTF-8")}" } ?: "")

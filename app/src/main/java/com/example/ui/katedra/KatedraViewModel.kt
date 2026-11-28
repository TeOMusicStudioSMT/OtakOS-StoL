package com.example.ui.katedra

import android.app.Application
import android.os.Build
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.most.LinkParowania
import com.example.most.MostKlient
import com.example.most.NowyProjekt
import com.example.most.Odnajdywanie
import com.example.most.ZrodloAdresu
import com.example.most.PolecenieStudia
import com.example.most.ProjektStada
import com.example.most.StanStada
import com.example.most.StanStudia
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.net.HttpURLConnection
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Okno na własną Katedrę: parowanie z mostem i obserwacja stada TeOgochi.
 * Jedyna zmiana, jaką StoL może zlecić, to nowy wspólny projekt stada — resztę decyzji
 * (silniki, ponawianie zleceń, odłączanie urządzeń) most zostawia przy Katedrze.
 */
data class KatedraUiState(
    val sparowany: Boolean = false,
    val adres: String? = null,
    /** Skąd jest adres w użyciu: parowanie albo rejestr otakos.wtf (po zmianie tunelu). */
    val zrodlo: ZrodloAdresu? = null,
    /** Nick Katedry z wizytówki — po nim StoL ją odnajduje; null = stare parowanie albo Katedra bez wizytówki. */
    val nick: String? = null,
    /** 🔄 Trwa pytanie rejestru o adres Katedry. */
    val szukam: Boolean = false,
    /** Wynik ostatniego odnajdywania, jednym zdaniem. */
    val odnajdywanie: String? = null,
    val stan: StanStada? = null,
    val blad: String? = null,
    val pracuje: Boolean = false,
    /** Kiedy (ms) ostatnio udało się odczytać most. */
    val odczytano: Long? = null,
    /** Strumień z mostu jest otwarty — zdarzenia przychodzą na żywo. */
    val naZywo: Boolean = false,
    /** Wspólne projekty stada, najnowsze pierwsze (z mostu). */
    val projekty: List<ProjektStada> = emptyList(),
    /** Formularz projektu czeka na odpowiedź mostu. */
    val zakladanie: Boolean = false,
    val bladProjektu: String? = null,

    // ─── 🎛️ Wideopodcast 1/1 ────────────────────────────────────────────────
    /** Co realnie dzieje się w studiu; null = jeszcze nie pytaliśmy albo most milczy. */
    val studio: StanStudia? = null,
    val studioWczytuje: Boolean = false,
    val studioBlad: String? = null,
)

class KatedraViewModel(application: Application) : AndroidViewModel(application) {
    private val store = PolaczenieStore(application)
    private val _ui = MutableStateFlow(KatedraUiState())
    val ui: StateFlow<KatedraUiState> = _ui.asStateFlow()
    private var obserwacja: Job? = null
    @Volatile private var polaczenie: HttpURLConnection? = null
    private var odswiezanieProjektow: Job? = null

    /** Kiedy (ms) ostatnio pytaliśmy rejestr sami — przy zerwanym strumieniu nie częściej niż co minutę. */
    @Volatile private var ostatnieSzukanie = 0L
    @Volatile private var szukanieTrwa = false
    /** Tożsamość starego parowania dociągamy raz na uruchomienie, gdy adres jeszcze żyje. */
    @Volatile private var tozsamoscSprawdzona = false

    init {
        store.wczytaj()?.let { _ui.value = KatedraUiState(sparowany = true, adres = it.adres, zrodlo = it.zrodlo, nick = it.tozsamosc?.nick) }
    }

    /** Link z QR / schowka / intencji `otakos-stol://paruj?…`. */
    fun sparuj(tekstLinku: String) {
        val link = LinkParowania.zTekstu(tekstLinku)
        if (link == null) {
            _ui.value = _ui.value.copy(blad = "To nie jest link parowania StoL. Wygeneruj go w Katedrze: Dashboard → karta „StoL”.")
            return
        }
        _ui.value = _ui.value.copy(pracuje = true, blad = null)
        viewModelScope.launch {
            val nazwa = "${Build.MANUFACTURER} ${Build.MODEL}".trim().take(40)
            val wynik = withContext(Dispatchers.IO) { MostKlient(link.adres, link.klucz).paruj(link.kod, nazwa) }
            when (wynik) {
                is MostKlient.Wynik.Ok -> {
                    // Nick i klucz wizytówki — żeby odnaleźć Katedrę, gdy tunel zmieni adres. Brak wizytówki nie psuje parowania.
                    val tozsamosc = withContext(Dispatchers.IO) { MostKlient(link.adres, link.klucz).wizytowka() }
                        .let { (it as? MostKlient.Wynik.Ok)?.wartosc }
                    store.zapisz(Polaczenie(link.adres, link.klucz, wynik.wartosc, tozsamosc, ZrodloAdresu.PAROWANIE))
                    tozsamoscSprawdzona = true
                    _ui.value = KatedraUiState(
                        sparowany = true, adres = link.adres, zrodlo = ZrodloAdresu.PAROWANIE, nick = tozsamosc?.nick, pracuje = true,
                        odnajdywanie = if (tozsamosc == null) "Katedra nie ma jeszcze wizytówki (nicka) — gdy tunel zmieni adres, trzeba będzie sparować ponownie." else null,
                    )
                    zacznijObserwacje()
                }
                is MostKlient.Wynik.Blad -> {
                    _ui.value = _ui.value.copy(pracuje = false, blad = wynik.opis)
                }
            }
        }
    }

    fun odswiez() {
        val p = store.wczytaj() ?: return
        viewModelScope.launch {
            _ui.value = _ui.value.copy(pracuje = true)
            val wynik = withContext(Dispatchers.IO) { MostKlient(p.adres, p.klucz).stan(p.token) }
            _ui.value = when (wynik) {
                is MostKlient.Wynik.Ok -> _ui.value.copy(stan = wynik.wartosc, blad = null, pracuje = false, odczytano = System.currentTimeMillis())
                is MostKlient.Wynik.Blad -> {
                    if (wynik.rozparowany) {
                        store.zapomnij()
                        KatedraUiState(blad = wynik.opis)
                    } else _ui.value.copy(blad = wynik.opis, pracuje = false)   // stary stan zostaje, z ostrzeżeniem
                }
            }
            if (wynik is MostKlient.Wynik.Blad && wynik.milczy) znajdzKatedre()
        }
    }

    /**
     * 🔄 Znajdź Katedrę: rejestr otakos.wtf → adres po nicku → wizytówka z tym samym nickiem i kluczem → zapis.
     * Klucz Straży i token zostają te same. Po zmianie adresu strumień rusza od nowa pod nowym adresem.
     */
    fun znajdzKatedre() {
        viewModelScope.launch(Dispatchers.IO) {
            if (szukajNowegoAdresu() && obserwacja?.isActive == true) {
                zatrzymajObserwacje()
                zacznijObserwacje()
            }
        }
    }

    /** Pyta rejestr; true = zapisany nowy, sprawdzony adres. Wołać z wątku w tle. */
    private fun szukajNowegoAdresu(): Boolean {
        if (szukanieTrwa) return false
        val p = store.wczytaj() ?: return false
        szukanieTrwa = true
        ostatnieSzukanie = System.currentTimeMillis()
        _ui.update { it.copy(szukam = true) }
        try {
            return when (val w = Odnajdywanie.znajdz(p.tozsamosc, p.adres)) {
                is Odnajdywanie.Wynik.Znaleziony -> {
                    if (w.zmieniony) {
                        store.zapisz(p.copy(adres = w.adres, zrodlo = ZrodloAdresu.REJESTR))
                        _ui.update { it.copy(adres = w.adres, zrodlo = ZrodloAdresu.REJESTR, odnajdywanie = "Nowy adres z rejestru, sprawdzony wizytówką „${p.tozsamosc?.nick}”.") }
                    } else {
                        _ui.update { it.copy(odnajdywanie = "Rejestr podaje ten sam adres — Katedra się melduje, więc chwilowo nie odpowiada. Spróbuję jeszcze raz.") }
                    }
                    w.zmieniony
                }
                is Odnajdywanie.Wynik.Nie -> {
                    _ui.update { it.copy(odnajdywanie = w.opis) }
                    false
                }
            }
        } finally {
            szukanieTrwa = false
            _ui.update { it.copy(szukam = false) }
        }
    }

    /** Stare parowanie (bez nicka) przy żywym adresie: dociągnij nick i klucz wizytówki z TEJ Katedry. */
    private fun uzupelnijTozsamosc() {
        if (tozsamoscSprawdzona) return
        tozsamoscSprawdzona = true
        viewModelScope.launch(Dispatchers.IO) {
            val p = store.wczytaj() ?: return@launch
            if (p.tozsamosc != null) return@launch
            val w = MostKlient(p.adres, p.klucz).wizytowka()
            if (w is MostKlient.Wynik.Ok) {
                store.zapisz(p.copy(tozsamosc = w.wartosc))
                _ui.update { it.copy(nick = w.wartosc.nick) }
            }
        }
    }

    /**
     * Strumień stada (SSE), dopóki ekran Katedry jest widoczny. Zamiast odpytywania co 20 s:
     * most sam przysyła stan i każde zdarzenie. Zerwane połączenie wznawiamy z rosnącą
     * przerwą (2 s → 30 s); odłączenie w Katedrze kończy obserwację i każe sparować od nowa.
     */
    fun zacznijObserwacje() {
        if (obserwacja?.isActive == true) return
        obserwacja = viewModelScope.launch(Dispatchers.IO) {
            var przerwa = 2_000L
            while (isActive) {
                val p = store.wczytaj() ?: break
                val wynik = MostKlient(p.adres, p.klucz).strumien(
                    token = p.token,
                    naStan = { s ->
                        if (!_ui.value.naZywo) { wczytajProjekty(); uzupelnijTozsamosc() }   // po (ponownym) połączeniu — mogło się coś zmienić
                        przerwa = 2_000L
                        _ui.update { it.copy(stan = s, blad = null, pracuje = false, naZywo = true, odczytano = System.currentTimeMillis()) }
                    },
                    naZdarzenie = { z ->
                        _ui.update { u -> u.copy(stan = u.stan?.zZdarzeniem(z), odczytano = System.currentTimeMillis()) }
                        if (z.rodzaj == "projekt") wczytajProjekty(poMs = 800)   // kilka kroków naraz → jedno pytanie
                    },
                    czyDalej = { isActive },
                    naPolaczenie = { polaczenie = it },
                )
                polaczenie = null
                if (!isActive) break
                if (wynik is MostKlient.Wynik.Blad && wynik.rozparowany) {
                    store.zapomnij()
                    _ui.value = KatedraUiState(blad = wynik.opis)
                    break
                }
                // Adres milczy (tunel zgasł / zmienił adres) → zapytaj rejestr, nie częściej niż co minutę.
                if (wynik is MostKlient.Wynik.Blad && wynik.milczy && System.currentTimeMillis() - ostatnieSzukanie > 60_000L) {
                    if (szukajNowegoAdresu()) { przerwa = 2_000L; continue }   // nowy adres — od razu pod niego
                }
                val opis = (wynik as? MostKlient.Wynik.Blad)?.opis ?: "Most zamknął strumień."
                _ui.update { it.copy(naZywo = false, pracuje = false, blad = "$opis Łączę ponownie za ${przerwa / 1000} s…") }
                delay(przerwa)
                przerwa = (przerwa * 2).coerceAtMost(30_000L)
            }
        }
    }

    fun zatrzymajObserwacje() {
        obserwacja?.cancel(); obserwacja = null
        polaczenie?.disconnect(); polaczenie = null   // przerywa blokujące readLine od razu
        _ui.update { it.copy(naZywo = false) }
    }

    /** Lista projektów z mostu. `poMs` zbiera serię zdarzeń „projekt" w jedno pytanie. */
    fun wczytajProjekty(poMs: Long = 0) {
        odswiezanieProjektow?.cancel()
        odswiezanieProjektow = viewModelScope.launch(Dispatchers.IO) {
            if (poMs > 0) delay(poMs)
            val p = store.wczytaj() ?: return@launch
            when (val w = MostKlient(p.adres, p.klucz).projekty(p.token)) {
                is MostKlient.Wynik.Ok -> _ui.update { it.copy(projekty = w.wartosc) }
                is MostKlient.Wynik.Blad -> if (w.rozparowany) rozparowanyPrzez(w.opis)   // inne błędy: zostaje stara lista, strumień i tak mówi o łączności
            }
        }
    }

    /**
     * Załóż wspólny projekt stada. Po sukcesie lista się odświeża, a `poSukcesie` zamyka formularz;
     * przy błędzie formularz zostaje z wpisanym tekstem i zdaniem od mostu.
     */
    fun zalozProjekt(projekt: NowyProjekt, poSukcesie: () -> Unit) {
        val p = store.wczytaj() ?: return
        _ui.update { it.copy(zakladanie = true, bladProjektu = null) }
        viewModelScope.launch {
            val w = withContext(Dispatchers.IO) { MostKlient(p.adres, p.klucz).zalozProjekt(p.token, projekt) }
            when (w) {
                is MostKlient.Wynik.Ok -> {
                    _ui.update { u -> u.copy(zakladanie = false, projekty = listOf(w.wartosc) + u.projekty.filter { it.id != w.wartosc.id }) }
                    poSukcesie()
                    wczytajProjekty(poMs = 1_500)
                }
                is MostKlient.Wynik.Blad ->
                    if (w.rozparowany) rozparowanyPrzez(w.opis)
                    else _ui.update { it.copy(zakladanie = false, bladProjektu = w.opis) }
            }
        }
    }

    fun wyczyscBladProjektu() = _ui.update { it.copy(bladProjektu = null) }

    private fun rozparowanyPrzez(opis: String) {
        zatrzymajObserwacje()
        store.zapomnij()
        _ui.value = KatedraUiState(blad = opis)
    }

    /** Adres świata klocków dla WebView — albo null, gdy telefon nie jest sparowany. */
    fun adresSwiata(): String? = store.wczytaj()?.let { com.example.most.adresSwiata(it.adres, it.klucz, it.token, com.example.ui.tlumacz.TlumaczStoL.jezyk) }

    /** Adres Kwantowego Stołu Narad dla WebView (zakładka Agenci) — albo null, gdy telefon nie jest sparowany. */
    fun adresStoluNarad(): String? = store.wczytaj()?.let { com.example.most.adresStoluNarad(it.adres, it.klucz, it.token) }

    // ═══════════════════════════════════════════════════════════════════════════
    //  🎛️ WIDEOPODCAST 1/1 — pilot studia i telefon jako kamera
    // ═══════════════════════════════════════════════════════════════════════════

    /** Pyta most, co REALNIE leci. Most nie widzi kanwy — oddaje meldunek przeglądarki Katedry. */
    fun wczytajStudio() {
        val p = store.wczytaj() ?: return
        _ui.update { it.copy(studioWczytuje = true, studioBlad = null) }
        viewModelScope.launch {
            val w = withContext(Dispatchers.IO) { MostKlient(p.adres, p.klucz).studioStan(p.token) }
            when (w) {
                is MostKlient.Wynik.Ok -> _ui.update { it.copy(studioWczytuje = false, studio = w.wartosc, studioBlad = null) }
                is MostKlient.Wynik.Blad ->
                    if (w.rozparowany) rozparowanyPrzez(w.opis)
                    else _ui.update { it.copy(studioWczytuje = false, studioBlad = w.opis) }
            }
        }
    }

    /**
     * Wysyła polecenie pilota, po czym PYTA MOST O STAN — nie zakłada, że poszło.
     * Krótka zwłoka, bo przeglądarka musi zdążyć wykonać polecenie i zameldować wynik;
     * bez niej ekran pokazałby stan sprzed polecenia i wyglądałby na zepsuty.
     */
    fun studioPolecenie(polecenie: PolecenieStudia) {
        val p = store.wczytaj() ?: return
        _ui.update { it.copy(studioWczytuje = true, studioBlad = null) }
        viewModelScope.launch {
            val w = withContext(Dispatchers.IO) { MostKlient(p.adres, p.klucz).studioPolecenie(p.token, polecenie) }
            if (w is MostKlient.Wynik.Blad) {
                if (w.rozparowany) { rozparowanyPrzez(w.opis); return@launch }
                _ui.update { it.copy(studioWczytuje = false, studioBlad = w.opis) }
            }
            delay(700)
            wczytajStudio()
        }
    }

    /**
     * Adres strony gościa (telefon jako kamera) dla kodu pokoju z mostu.
     * null, gdy telefon nie jest sparowany albo Katedra nie objęła żadnego pokoju —
     * wtedy ekran mówi to wprost, zamiast otwierać pustą stronę.
     */
    fun adresGoscia(): String? {
        val p = store.wczytaj() ?: return null
        val pokoj = _ui.value.studio?.pokoj ?: return null
        return com.example.most.adresGoscia(p.adres, pokoj, Build.MODEL)
    }

    fun rozparuj() {
        zatrzymajObserwacje()
        store.zapomnij()
        _ui.value = KatedraUiState()
    }
}

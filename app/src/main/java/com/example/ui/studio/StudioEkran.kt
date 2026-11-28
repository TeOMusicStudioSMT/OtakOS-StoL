package com.example.ui.studio

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.most.GNIAZDA_KAMER
import com.example.most.PolecenieStudia
import com.example.most.SCENY_STUDIA
import com.example.most.StanStudia
import com.example.most.ZRODLA_STUDIA
import com.example.ui.tlumacz.tl

/**
 * 🎛️ Pilot Wideopodcastu 1/1.
 *
 * ⚠️ UCZCIWOŚĆ EKRANU — to jest tu najważniejsze: miks powstaje w PRZEGLĄDARCE
 * Katedry, nie w telefonie i nie w moście. Gdy Hub jest zamknięty, wszystkie
 * przyciski są wygaszone, a na górze stoi zdanie „otwórz Hub" — zamiast zielonego
 * START, który i tak nic by nie zrobił.
 */
@Composable
fun StudioEkran(
    stan: StanStudia?,
    wczytuje: Boolean,
    blad: String?,
    adresGoscia: String?,
    onPolecenie: (PolecenieStudia) -> Unit,
    onOdswiez: () -> Unit,
    onKamera: () -> Unit,
    onWroc: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val obraz = stan?.obraz
    // Sterować wolno tylko wtedy, gdy po drugiej stronie NAPRAWDĘ ktoś słucha.
    val steruje = stan?.katedraSlucha == true

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        TextButton(onClick = onWroc, modifier = Modifier.padding(top = 6.dp)) { Text(tl("← Katedra")) }

        Text(tl("🎙️ Wideopodcast 1/1"), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(
            stan?.opis() ?: if (wczytuje) tl("Pukam do mostu…") else tl("Brak odpowiedzi mostu."),
            fontSize = 13.sp,
            color = when {
                obraz?.live == true -> Color(0xFFDC2626)
                obraz?.nagrywa == true -> Color(0xFFD97706)
                steruje -> Color(0xFF16A34A)
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
        blad?.let { Text("⚠️ $it", fontSize = 12.sp, color = Color(0xFFDC2626)) }

        if (stan != null && !steruje) {
            Card(colors = CardDefaults.cardColors(containerColor = Color(0x22D97706))) {
                Text(
                    tl("Most nie ma połączenia z żadną kartą Katedry. Obraz i dźwięk miksuje przeglądarka — bez otwartego Huba nie ma czego nadać ani nagrać."),
                    fontSize = 12.sp, modifier = Modifier.padding(12.dp),
                )
            }
        }

        // ── Antena i nagranie ────────────────────────────────────────────────
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val naAntenie = obraz?.live == true
            Button(
                onClick = { onPolecenie(if (naAntenie) PolecenieStudia.StopTransmisje else PolecenieStudia.StartTransmisje) },
                enabled = steruje && (naAntenie || stan?.kanalyCzynne?.isNotEmpty() == true),
                colors = ButtonDefaults.buttonColors(containerColor = if (naAntenie) Color(0xFFDC2626) else MaterialTheme.colorScheme.primary),
                modifier = Modifier.weight(1f),
            ) { Text(if (naAntenie) tl("■ ZEJDŹ Z ANTENY") else tl("▶ NA ANTENĘ")) }

            val nagrywa = obraz?.nagrywa == true
            Button(
                onClick = { onPolecenie(if (nagrywa) PolecenieStudia.StopNagranie else PolecenieStudia.StartNagranie(mp4 = false)) },
                enabled = steruje,
                colors = ButtonDefaults.buttonColors(containerColor = if (nagrywa) Color(0xFFD97706) else MaterialTheme.colorScheme.secondary),
                modifier = Modifier.weight(1f),
            ) { Text(if (nagrywa) tl("■ STOP ") + zegar(obraz?.recSekundy ?: 0) else tl("● NAGRYWAJ")) }
        }

        // Co pójdzie na antenę — bez tego „NA ANTENĘ" byłoby ruletką.
        Text(
            when {
                stan == null -> ""
                stan.kanalyCzynne.isEmpty() -> tl("Żaden kanał nie jest gotowy — włącz kanał i wklej klucz przy maszynie Katedry.")
                else -> tl("Kanały") + ": " + stan.kanalyCzynne.joinToString(" + ") { it.nazwa }
            },
            fontSize = 12.sp,
            color = if (stan?.kanalyCzynne?.isEmpty() == true) Color(0xFFD97706) else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (stan?.ffmpeg == false) {
            Text(tl("⚠️ Most nie ma ffmpeg — transmisja nie ruszy."), fontSize = 12.sp, color = Color(0xFFDC2626))
        }

        // ── Scena ────────────────────────────────────────────────────────────
        Text(tl("Układ obrazu"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SCENY_STUDIA.forEach { (id, etykieta) ->
                FilterChip(
                    selected = obraz?.scena == id,
                    onClick = { onPolecenie(PolecenieStudia.Scena(id)) },
                    enabled = steruje,
                    label = { Text(tl(etykieta), fontSize = 12.sp) },
                )
            }
        }

        // ── Źródło programowe ────────────────────────────────────────────────
        Text(tl("Na antenę idzie"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ZRODLA_STUDIA.forEach { (id, etykieta) ->
                // Kamera, której Katedra nie ma włączonej, nie da obrazu — mówimy to wprost.
                val zywa = id == "ORB" || obraz?.kamery?.contains(id) == true
                FilterChip(
                    selected = obraz?.program == id,
                    onClick = { onPolecenie(PolecenieStudia.Program(id)) },
                    enabled = steruje && zywa,
                    label = { Text(if (zywa) etykieta else "$etykieta ·", fontSize = 12.sp) },
                )
            }
        }
        if (obraz != null && obraz.kamery.isEmpty()) {
            Text(tl("Żadna kamera nie jest włączona w Katedrze."), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        // ── Kamery w gniazdach ───────────────────────────────────────────────
        // Suweren (2026-11-28): „chodzi bym umiał te wszystkie aparaty obsługiwać
        // poprzez Stół". Telefon nie widzi USB ani kamer wirtualnych maszyny
        // Katedry — listę przysyła Hub w meldunku, a wybór wraca poleceniem
        // `kamera`. Obraz z aparatu NIE przechodzi przez telefon ani przez tunel.
        Text(tl("🎛️ Kamery w gniazdach"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        val urzadzenia = obraz?.urzadzenia.orEmpty()
        if (obraz != null && urzadzenia.isEmpty()) {
            Text(
                if (obraz.hubZnaGniazda) {
                    tl("Katedra nie widzi żadnej kamery — sprawdź, czy Hub ma zgodę na kamerę.")
                } else {
                    // Najczęstszy przypadek po aktualizacji: karta Huba wisi otwarta
                    // na starym kodzie. Mówimy DOKŁADNIE, co zrobić.
                    tl("Karta Huba chodzi na starszym kodzie — odśwież ją na maszynie Katedry (Ctrl+Shift+R).")
                },
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        var otwarteGniazdo by rememberSaveable { mutableStateOf<String?>(null) }
        GNIAZDA_KAMER.forEach { (gniazdo, etykieta) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val gra = obraz?.kamery?.contains(gniazdo) == true
                Text(
                    if (gra) "● $etykieta" else "○ $etykieta",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (gra) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Box {
                    TextButton(
                        onClick = { otwarteGniazdo = gniazdo },
                        enabled = steruje && urzadzenia.isNotEmpty(),
                    ) { Text(obraz?.nazwaWGniezdzie(gniazdo) ?: tl("—"), fontSize = 12.sp) }
                    DropdownMenu(expanded = otwarteGniazdo == gniazdo, onDismissRequest = { otwarteGniazdo = null }) {
                        DropdownMenuItem(
                            text = { Text(tl("— domyślne urządzenie —")) },
                            onClick = {
                                onPolecenie(PolecenieStudia.Kamera(gniazdo, ""))
                                otwarteGniazdo = null
                            },
                        )
                        urzadzenia.forEach { u ->
                            DropdownMenuItem(
                                text = { Text(u.nazwa) },
                                onClick = {
                                    onPolecenie(PolecenieStudia.Kamera(gniazdo, u.id))
                                    otwarteGniazdo = null
                                },
                            )
                        }
                    }
                }
            }
        }

        // ── Mikrofon na antenie ──────────────────────────────────────────────
        // Suweren (2026-11-28): „by miec opcje wyboru jaki mikrofon ma działac…
        // bo jak wszystkie zaczną, to będziemy mieć pogłos i sprzężenie".
        // Na magistrali stoi JEDEN — ten wybrany tutaj.
        Text(tl("🎤 Mikrofon na antenie"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        val mikrofony = obraz?.mikrofony.orEmpty()
        var otwartyMikrofon by rememberSaveable { mutableStateOf(false) }
        Box {
            OutlinedButton(onClick = { otwartyMikrofon = true }, enabled = steruje && mikrofony.isNotEmpty()) {
                Text(obraz?.nazwaMikrofonu() ?: tl("—"), fontSize = 12.sp)
            }
            DropdownMenu(expanded = otwartyMikrofon, onDismissRequest = { otwartyMikrofon = false }) {
                DropdownMenuItem(
                    text = { Text(tl("— dźwięk z gniazda kamery —")) },
                    onClick = { onPolecenie(PolecenieStudia.MikrofonUrzadzenie("")); otwartyMikrofon = false },
                )
                mikrofony.forEach { m ->
                    DropdownMenuItem(
                        text = { Text(m.nazwa) },
                        onClick = { onPolecenie(PolecenieStudia.MikrofonUrzadzenie(m.id)); otwartyMikrofon = false },
                    )
                }
            }
        }
        if (obraz != null && mikrofony.isEmpty()) {
            Text(
                tl("Katedra nie przysłała listy mikrofonów — odśwież kartę Huba na maszynie."),
                fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // ── Reżyser i mikrofon ───────────────────────────────────────────────
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val auto = obraz?.rezyser != "MANUAL"
            OutlinedButton(onClick = { onPolecenie(PolecenieStudia.Rezyser(if (auto) "MANUAL" else "AUTO")) }, enabled = steruje) {
                Text(if (auto) tl("🎬 reżyser: AUTO") else tl("🎬 reżyser: RĘCZNIE"))
            }
            val mikrofon = obraz?.mikrofon != false
            OutlinedButton(onClick = { onPolecenie(PolecenieStudia.Mikrofon(!mikrofon)) }, enabled = steruje) {
                Text(if (mikrofon) tl("🎤 mikrofon gra") else tl("🔇 mikrofon wyciszony"))
            }
        }

        // ── Gość ORBA ────────────────────────────────────────────────────────
        var pytanie by rememberSaveable { mutableStateOf("") }
        OutlinedTextField(
            value = pytanie,
            onValueChange = { pytanie = it },
            label = { Text(tl("Pytanie do Gościa ORBA")) },
            singleLine = false,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = { onPolecenie(PolecenieStudia.Orb(pytanie.trim())); pytanie = "" },
            enabled = steruje && pytanie.isNotBlank(),
        ) { Text(tl("🔮 Zapytaj ORBA")) }

        // ── Czym myśli ORB i co odpowiedział ─────────────────────────────────
        // Suweren (2026-11-28): „nie ma połączenia z orbem… a o to w tym chodzi,
        // by też z nim rozmawiać". Pytanie szło, odpowiedź zostawała w Katedrze.
        val orb = obraz?.orb
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tl("Myśli:"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            listOf("LOCAL" to tl("🏠 Katedra"), "CLOUD" to tl("☁️ Gemini")).forEach { (id, etykieta) ->
                FilterChip(
                    selected = orb?.mozg == id,
                    onClick = { onPolecenie(PolecenieStudia.OrbMozg(id)) },
                    enabled = steruje,
                    label = { Text(etykieta, fontSize = 12.sp) },
                )
            }
        }
        when {
            orb == null && obraz != null ->
                Text(
                    tl("Karta Huba jeszcze nie melduje rozmowy z ORBEM — odśwież ją na maszynie Katedry."),
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            orb?.pracuje == true ->
                // Model lokalny myśli po kilkanaście sekund — cisza bez tej linii
                // wygląda jak zawieszenie, a to normalna praca.
                Text(tl("🔮 ORB myśli…"), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
            orb != null && orb.odpowiedz.isNotBlank() -> {
                if (orb.pytanie.isNotBlank()) {
                    Text(tl("Pytanie:") + " " + orb.pytanie, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(orb.odpowiedz, fontSize = 13.sp)
            }
        }

        // ── Telefon jako kamera ──────────────────────────────────────────────
        Text(tl("📱 Ten telefon jako kamera"), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        Text(
            when {
                stan?.pokoj == null -> tl("Katedra nie objęła jeszcze pokoju gości. Otwórz w Hubie Panel Podłączeń i stwórz pokój.")
                else -> tl("Pokój") + " ${stan.pokoj} · " + tl("gości w pokoju") + ": ${stan.gosciWPokoju}"
            },
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            tl("Obraz z telefonu idzie po WebRTC wprost do Katedry w tej samej sieci — przez Kwantowy Tunel leci tylko uścisk dłoni, nie wideo."),
            fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = onKamera, enabled = adresGoscia != null) { Text(tl("📷 Wejdź jako CAM 2 / CAM 3")) }

        // ── Stopka ───────────────────────────────────────────────────────────
        obraz?.komunikat?.takeIf { it.isNotBlank() }?.let {
            Text(it, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onOdswiez, enabled = !wczytuje) {
                Text(if (wczytuje) tl("🔄 Pytam…") else tl("🔄 Odśwież"))
            }
            stan?.odSekund?.let {
                Text(tl("meldunek sprzed") + " ${it}s", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 14.dp))
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun zegar(sekundy: Int): String = "%d:%02d".format(sekundy / 60, sekundy % 60)

/**
 * 📷 Telefon jako kamera — strona gościa Katedry (`/gosc/`) w WebView.
 *
 * Trzy rzeczy, bez których to NIE DZIAŁA, i wszystkie trzy są tu załatwione:
 *  1. Android musi dać apce `CAMERA` i `RECORD_AUDIO` (pytamy o nie przed wejściem),
 *  2. WebView musi PRZEKAZAĆ te uprawnienia stronie (`onPermissionRequest`) — bez tego
 *     `getUserMedia` dostaje odmowę w ciszy i strona wygląda na zepsutą,
 *  3. adres musi być https z Kwantowego Tunelu (bezpieczny kontekst) — adres składa
 *     `adresGoscia()` z adresu parowania.
 *
 * Zgodę oddajemy TYLKO stronie z mostu Suwerena i TYLKO na kamerę i mikrofon.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun KameraGoscia(adres: String, onWroc: () -> Unit, modifier: Modifier = Modifier) {
    val kontekst = LocalContext.current
    val maZgode = {
        ContextCompat.checkSelfPermission(kontekst, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED &&
            ContextCompat.checkSelfPermission(kontekst, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    var zgoda by remember { mutableStateOf(maZgode()) }
    val pytaj = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        zgoda = maZgode()
    }

    Column(modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onWroc) { Text(tl("← Pilot")) }
        }
        if (!zgoda) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    tl("Żeby telefon był kamerą studia, Android musi dać tej apce dostęp do kamery i mikrofonu. Obraz nie trafia do chmury — idzie wprost do Twojej Katedry w tej samej sieci."),
                    fontSize = 13.sp,
                )
                Button(onClick = {
                    pytaj.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                }) { Text(tl("Zezwól na kamerę i mikrofon")) }
            }
        } else {
            AndroidView(
                modifier = Modifier.fillMaxWidth().weight(1f),
                factory = { ctx ->
                    WebView(ctx).apply {
                        isNestedScrollingEnabled = false
                        // ⚠️ EKRAN NIE MOŻE ZGASNĄĆ. Android usypia stronę razem z ekranem,
                        // a wtedy ścieżka kamery WebRTC zamiera i studio traci obraz
                        // (Suweren 2026-11-28: „rozłącza się… jak się włączy wygaszacz ekranu").
                        // Obrót telefonu załatwia `configChanges` w manifeście — bez tego Android
                        // przebudowywał Aktywność, a z nią CAŁY ten WebView razem z połączeniem.
                        keepScreenOn = true
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mediaPlaybackRequiresUserGesture = false
                        webViewClient = WebViewClient()
                        webChromeClient = object : WebChromeClient() {
                            override fun onPermissionRequest(request: PermissionRequest) {
                                // Tylko kamera i mikrofon, tylko tej stronie. Czegokolwiek innego
                                // (np. PROTECTED_MEDIA_ID) świadomie NIE dajemy.
                                val wolno = request.resources.filter {
                                    it == PermissionRequest.RESOURCE_VIDEO_CAPTURE || it == PermissionRequest.RESOURCE_AUDIO_CAPTURE
                                }.toTypedArray()
                                if (wolno.isEmpty()) request.deny() else request.grant(wolno)
                            }
                        }
                        loadUrl(adres)
                    }
                },
                onRelease = { it.destroy() },
            )
        }
    }
}

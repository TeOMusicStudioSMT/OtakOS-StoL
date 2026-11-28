package com.example.ui.katedra

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.example.ui.studio.KameraGoscia
import com.example.ui.studio.StudioEkran
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.most.Gatunek
import com.example.most.ileTemu
import com.example.ui.tlumacz.WyborJezyka
import com.example.ui.tlumacz.tl

/**
 * 🏛️ Katedra na żywo — co robią TeOgochi Twojej lokalnej Katedry.
 *
 * Obserwacja plus jedna decyzja: nowy wspólny projekt stada (natywny formularz).
 * Wszystko na tym ekranie pochodzi z mostu (migawka stada z Domu TeOgochi, fakty
 * z szyny zdarzeń, projekty). Gdy agent milczy, ekran mówi „cisza" — nie zmyśla.
 */
@Composable
fun KatedraView(viewModel: KatedraViewModel, modifier: Modifier = Modifier) {
    val ui by viewModel.ui.collectAsState()

    DisposableEffect(Unit) {
        viewModel.zacznijObserwacje()
        onDispose { viewModel.zatrzymajObserwacje() }
    }

    if (!ui.sparowany) {
        Parowanie(blad = ui.blad, pracuje = ui.pracuje, onSparuj = viewModel::sparuj, modifier = modifier)
        return
    }

    // Sparowany telefon wita klockami (jak Świat w Hubie); „← Lista stada" prowadzi do kart i projektów.
    var swiat by rememberSaveable { mutableStateOf(viewModel.adresSwiata()) }
    var formularz by remember { mutableStateOf(false) }
    // 🎛️ Pilot Wideopodcastu 1/1 i telefon jako kamera (ui/studio/StudioEkran.kt).
    var studio by rememberSaveable { mutableStateOf(false) }
    var kamera by rememberSaveable { mutableStateOf(false) }
    if (formularz) {
        val zamknij = { formularz = false; viewModel.wyczyscBladProjektu() }
        BackHandler(enabled = !ui.zakladanie) { zamknij() }
        FormularzProjektu(
            wyklute = ui.stan?.wyklute.orEmpty(),
            zakladanie = ui.zakladanie,
            blad = ui.bladProjektu,
            onZaloz = { viewModel.zalozProjekt(it) { formularz = false } },
            onAnuluj = zamknij,
            modifier = modifier,
        )
        return
    }
    if (studio) {
        // Pytamy most przy wejściu, a potem co 5 s — stan studia zmienia Suweren przy
        // maszynie równie często, co telefon, więc ekran nie może zastygnąć na pierwszym
        // odczycie. Meldunek mostu starzeje się po 25 s, więc 5 s trzyma go świeżym.
        LaunchedEffect(Unit) {
            while (true) {
                viewModel.wczytajStudio()
                kotlinx.coroutines.delay(5_000)
            }
        }
        BackHandler { if (kamera) kamera = false else studio = false }
        val adresKamery = viewModel.adresGoscia()
        if (kamera && adresKamery != null) {
            KameraGoscia(adresKamery, onWroc = { kamera = false }, modifier = modifier)
            return
        }
        StudioEkran(
            stan = ui.studio,
            wczytuje = ui.studioWczytuje,
            blad = ui.studioBlad,
            adresGoscia = adresKamery,
            onPolecenie = { viewModel.studioPolecenie(it) },
            onOdswiez = { viewModel.wczytajStudio() },
            onKamera = { kamera = true },
            onWroc = { studio = false },
            modifier = modifier,
        )
        return
    }

    swiat?.let { adres ->
        BackHandler { swiat = null }
        Column(modifier.fillMaxSize()) {
            TextButton(onClick = { swiat = null }, modifier = Modifier.padding(horizontal = 8.dp)) { Text(tl("← Lista stada")) }
            // weight, nie fillMaxSize: pod przyciskiem zostaje tyle, ile jest — inaczej WebView wystaje
            // pod dolny pasek, a dół szuflady katalogu (i pasek filmu) ląduje poza ekranem.
            SwiatKlockow(adres, Modifier.fillMaxWidth().weight(1f))
        }
        return
    }

    val stan = ui.stan
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tl("Katedra na żywo"), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        if (ui.naZywo) tl("● na żywo") else tl("○ łączę…"),
                        fontSize = 12.sp,
                        color = if (ui.naZywo) Color(0xFF16A34A) else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    buildString {
                        append(ui.nick ?: ui.adres?.removePrefix("https://") ?: "")
                        stan?.urzadzenie?.let { append(" · ten telefon: $it") }
                    },
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                val wiek = stan?.wiekMigawkiSekund
                Text(
                    when {
                        stan == null && ui.pracuje -> "Pukam do mostu…"
                        wiek == null -> stan?.powod ?: "Katedra jeszcze nic nie opublikowała."
                        else -> "Migawka stada: ${ileTemu(wiek)}" + if (wiek > 3600) " — otwórz Dom TeOgochi w Katedrze, żeby odświeżyć" else ""
                    },
                    fontSize = 12.sp,
                    color = if (wiek != null && wiek > 3600) Color(0xFFD97706) else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ui.blad?.let { Text("⚠️ $it", fontSize = 12.sp, color = Color(0xFFDC2626)) }
                // Adres w użyciu i skąd: parowanie albo rejestr otakos.wtf (tunel zmienił adres — most/Odnajdywanie.kt).
                Text(
                    tl("Adres w użyciu") + ": " + (ui.adres ?: "—") + " · " + tl(ui.zrodlo?.opis ?: "z parowania") +
                        (ui.nick?.let { " · Katedra „$it”" } ?: (" · " + tl("bez nicka (stare parowanie)"))),
                    fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                ui.odnajdywanie?.let { Text("🔄 $it", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    OutlinedButton(onClick = { swiat = viewModel.adresSwiata() }) {
                        Text(tl("🧱 Świat klocków"))
                    }
                    OutlinedButton(onClick = { studio = true }) {
                        Text(tl("🎙️ Wideopodcast 1/1"))
                    }
                    OutlinedButton(onClick = { viewModel.znajdzKatedre() }, enabled = !ui.szukam) {
                        Text(if (ui.szukam) tl("🔄 Szukam…") else tl("🔄 Znajdź Katedrę"))
                    }
                }
                WyborJezyka(Modifier.padding(top = 2.dp))
            }
        }

        val wyklute = stan?.wyklute.orEmpty()
        val jaja = stan?.gatunki.orEmpty().filter { !it.wyklute }
        items(wyklute, key = { it.id }) { KartaTeogochi(it) }

        if (jaja.isNotEmpty()) {
            item {
                Text(
                    "W jajach (${jaja.size}): " + jaja.joinToString(" ") { "${it.forma} ${it.imie}" },
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            }
        }

        item {
            Column(Modifier.padding(top = 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tl("🧩 Wspólne projekty"), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { formularz = true }, enabled = wyklute.size >= 2) { Text(tl("＋ Nowy projekt")) }
                }
                if (wyklute.size < 2) {
                    Text(tl("Wspólny projekt potrzebuje co najmniej dwóch wyklutych TeOgochi."), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (ui.projekty.isEmpty()) {
            item { Text(tl("Jeszcze żadnego projektu."), fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(ui.projekty.take(8), key = { "projekt-${it.id}" }) { KartaProjektu(it) }

        val aktywnosc = stan?.aktywnosc.orEmpty().take(12)
        if (aktywnosc.isNotEmpty()) {
            item { Text(tl("Ostatnie ślady na szynie"), fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp)) }
            items(aktywnosc, key = { "${it.kto}-${it.ts}" }) { a ->
                Text("• ${a.kto}: ${a.tresc ?: a.rodzaj ?: "…"}", fontSize = 13.sp)
            }
        }

        item {
            TextButton(onClick = viewModel::rozparuj, modifier = Modifier.padding(vertical = 16.dp)) {
                Text(tl("Odłącz ten telefon od Katedry"))
            }
        }
    }
}

/**
 * Świat klocków z mostu (/swiat/) w WebView — ta sama scena co w Hubie: płytki TeOgochi,
 * klocki z prawdziwych dzieł, katalog po stuknięciu; rano sam pokazuje Powitanie Dnia (film od stada).
 * JavaScript jest potrzebny scenie;
 * strona pochodzi wyłącznie z mostu Suwerena (adres z parowania), nie z internetu.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SwiatKlockow(adres: String, modifier: Modifier = Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                // Suweren (2026-09-27): panel TeOgochi w świecie „zamrożony" — nie przewijał się.
                // Ta sama strona w Chromium z dotykiem przewija szufladę poprawnie, więc podejrzany jest
                // gospodarz: Compose opakowuje widok w AndroidViewHolder, który przejmuje zagnieżdżone
                // przewijanie. Strona świata sama przewija swoje panele — Compose nie ma tu nic do roboty.
                isNestedScrollingEnabled = false
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                // Strona pochodzi z mostu Suwerena (adres z parowania); Powitanie Dnia gra na starcie z muzyką.
                settings.mediaPlaybackRequiresUserGesture = false
                webViewClient = WebViewClient()   // linki (np. „otwórz apkę") zostają w środku, nie w obcej przeglądarce
                loadUrl(adres)
            }
        },
        onRelease = { it.destroy() },
    )
}

/**
 * 🪑 Kwantowy Stół Narad z mostu (`/stol/`) w zakładce Agenci: Rada (Jason, Adamus, Bella, BoB, Kronikarz, Jadziunia, Oddi),
 * pamięć Stołu (/api/stol/pamiec) i zlecenie kampanii Jasonowi. Ta sama strona co przy Katedrze — nic nie jest liczone w telefonie.
 */
@Composable
fun StolNaradWeb(adres: String?, onWroc: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) {
        OutlinedButton(onClick = onWroc, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { Text(tl("← Agenci")) }
        if (adres == null) Text(tl("Telefon nie jest sparowany z Katedrą — sparuj go w zakładce Katedra."), modifier = Modifier.padding(16.dp))
        else SwiatKlockow(adres, Modifier.fillMaxWidth().weight(1f))
    }
}

@Composable
private fun KartaTeogochi(g: Gatunek) {
    val kolor = remember(g.kolor) { kolorZHex(g.kolor) }
    Card(
        modifier = Modifier.fillMaxWidth().border(1.dp, kolor.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = kolor.copy(alpha = 0.08f)),
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(48.dp).background(kolor.copy(alpha = 0.18f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Text(g.forma, fontSize = 26.sp) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(g.imie, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Spacer(Modifier.width(8.dp))
                    Text("${g.etap} · ${g.xp} XP", fontSize = 12.sp, color = kolor)
                }
                Text(g.dziedzina, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(4.dp))
                Text(
                    g.robi ?: "cisza — brak śladu na szynie",
                    fontSize = 13.sp,
                    color = if (g.robi != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Parowanie(blad: String?, pracuje: Boolean, onSparuj: (String) -> Unit, modifier: Modifier = Modifier) {
    var link by remember { mutableStateOf("") }
    // Suweren (2026-09-27): „dajmy StoL-owi możliwość aparatu". Aparat telefonu otwiera QR w sobie
    // (albo w przeglądarce), nie w StoL-u — więc StoL skanuje sam. ZXing działa offline, bez usług
    // Google; o zgodę na aparat pyta jego ekran skanowania. Odczytany link idzie prosto do parowania.
    val skaner = rememberLauncherForActivityResult(ScanContract()) { wynik ->
        wynik.contents?.let { odczyt -> link = odczyt; onSparuj(odczyt) }
    }
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        Text(tl("Połącz StoL z Katedrą"), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(
            "W Katedrze na komputerze otwórz Dashboard → karta „StoL” → „Paruj telefon” i zeskanuj QR przyciskiem niżej. " +
                "Możesz też skopiować link i wkleić go tutaj. Kod działa 5 minut i tylko raz.",
            fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = {
                skaner.launch(
                    ScanOptions()
                        .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
                        .setPrompt("Nakieruj na QR z karty StoL w Katedrze")
                        .setBeepEnabled(false)
                        .setOrientationLocked(false),
                )
            },
            enabled = !pracuje,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(tl("📷 Skanuj QR z Katedry"), fontSize = 16.sp) }
        Text(tl("albo wklej link:"), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = link,
            onValueChange = { link = it },
            label = { Text(tl("link parowania z Katedry")) },
            singleLine = false,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedButton(onClick = { onSparuj(link) }, enabled = !pracuje && link.isNotBlank(), modifier = Modifier.fillMaxWidth()) {
            Text(if (pracuje) tl("Paruję…") else tl("Sparuj"))
        }
        blad?.let { Text("⚠️ $it", fontSize = 13.sp, color = Color(0xFFDC2626)) }
        WyborJezyka()
        Text(
            tl("StoL patrzy na stado i może zlecić mu nowy wspólny projekt — nic więcej w Katedrze nie zmienia. Odłączyć telefon można tu albo w Katedrze."),
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun kolorZHex(hex: String): Color = try {
    Color(android.graphics.Color.parseColor(hex))
} catch (_: IllegalArgumentException) {
    Color(0xFF94A3B8)
}

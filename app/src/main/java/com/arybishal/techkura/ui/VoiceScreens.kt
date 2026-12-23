package com.arybishal.techkura.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.arybishal.techkura.data.*
import kotlinx.coroutines.launch

private fun kindOf(prefs: Prefs): VoiceEngineKind =
    runCatching { VoiceEngineKind.valueOf(prefs.voiceKind) }
        .getOrDefault(VoiceEngineKind.GOOGLE)

/** Voice picker: sample all three, download offline packs, pick one. */
@Composable
fun VoicesScreen(state: AppState) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var chosen by remember { mutableStateOf(kindOf(state.prefs)) }
    var speakerId by remember { mutableIntStateOf(state.prefs.kokoroSpeakerId) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var downloading by remember { mutableStateOf<VoiceEngineKind?>(null) }
    var downloadPct by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) { VoicePlayer.initGoogle(context) }
    DisposableEffect(Unit) { onDispose { VoicePlayer.stop() } }

    fun sample(kind: VoiceEngineKind) {
        VoicePlayer.speak(
            context, kind, VoiceCatalog.speaker(speakerId),
            listOf(SpeechChunk(0, VoiceCatalog.SAMPLE_TEXT)), state.prefs.listenSpeed)
    }
    fun use(kind: VoiceEngineKind) {
        chosen = kind; state.prefs.voiceKind = kind.name
        state.toast = "Voice set: " + when (kind) {
            VoiceEngineKind.GOOGLE -> "Google Indian English"
            VoiceEngineKind.KOKORO -> "Kokoro " + VoiceCatalog.speaker(speakerId).name
            VoiceEngineKind.PIPER -> "Piper Alan (British)"
        }
    }

    @Composable
    fun voiceCard(
        kind: VoiceEngineKind, title: String, sub: String,
        pack: VoiceCatalog.Pack?, extra: @Composable () -> Unit = {},
    ) {
        val installed = pack == null ||
            remember(refreshTick) { VoicePlayer.packInstalled(context, pack) }
        val isChosen = chosen == kind
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp)).background(Color.White).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Speaker, null, tint = TK.Navy, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = TK.Ink)
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                }
                if (isChosen) Box(Modifier.clip(RoundedCornerShape(6.dp))
                    .background(TK.Green).padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Text("IN USE", color = Color.White,
                        style = MaterialTheme.typography.labelSmall)
                }
            }
            extra()
            Spacer(Modifier.height(12.dp))
            when {
                pack != null && !VoicePlayer.abiSupported ->
                    Text("Not supported on this device type. Google voice works here.",
                        color = TK.Red, style = MaterialTheme.typography.bodySmall)
                pack != null && downloading == kind -> {
                    if (downloadPct >= 0) {
                        LinearProgressIndicator(progress = { downloadPct / 100f },
                            modifier = Modifier.fillMaxWidth(), color = TK.Navy)
                        Spacer(Modifier.height(6.dp))
                        Text("Downloading voice pack… $downloadPct% " +
                            "(${VoiceCatalog.mb(pack.downloadBytes)} total, Wi-Fi recommended)",
                            style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                    } else {
                        LinearProgressIndicator(Modifier.fillMaxWidth(), color = TK.Navy)
                        Spacer(Modifier.height(6.dp))
                        Text("Installing voice pack…",
                            style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                    }
                }
                pack != null && !installed -> {
                    Button(onClick = {
                        downloading = kind; downloadPct = 0
                        scope.launch {
                            val err = VoicePlayer.downloadPack(context, pack) { downloadPct = it }
                            downloading = null; refreshTick++
                            if (err != null) Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                            else state.toast = "Voice pack installed — tap Sample"
                        }
                    }, colors = ButtonDefaults.buttonColors(containerColor = TK.Navy),
                        shape = RoundedCornerShape(8.dp)) {
                        Text("Download voice pack · ${VoiceCatalog.mb(pack.downloadBytes)}")
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("One-time download, then works fully offline.",
                        style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                }
                else -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { sample(kind) },
                            shape = RoundedCornerShape(8.dp)) {
                            Icon(Icons.Play, null, tint = TK.Navy,
                                modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sample", color = TK.Navy)
                        }
                        if (!isChosen) Button(onClick = { use(kind) },
                            colors = ButtonDefaults.buttonColors(containerColor = TK.Navy),
                            shape = RoundedCornerShape(8.dp)) { Text("Use this voice") }
                        if (pack != null) TextButton(onClick = {
                            VoicePlayer.deletePack(context, pack); refreshTick++
                            if (chosen == kind) use(VoiceEngineKind.GOOGLE)
                            state.toast = "Voice pack deleted"
                        }) { Text("Delete pack", color = TK.Red) }
                    }
                    if (pack != null) {
                        Spacer(Modifier.height(6.dp))
                        Text("Installed · " + VoiceCatalog.mb(
                            remember(refreshTick) { VoicePlayer.packSizeBytes(context, pack) }) +
                            " on device · works offline",
                            style = MaterialTheme.typography.bodySmall, color = TK.Green)
                    }
                }
            }
        }
    }

    Column(Modifier.fillMaxSize().background(TK.Bg).verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().background(Color.White)
            .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { state.popOverlay() }) {
                Icon(Icons.Back, "Back", tint = TK.Ink)
            }
            Text("Listen Voices", style = MaterialTheme.typography.titleLarge, color = TK.Ink)
        }
        Hairline()
        Text("Tap Sample on each voice, then Use this voice for the one you like. " +
            "It reads articles from the Listen button in the reader.",
            style = MaterialTheme.typography.bodyMedium, color = TK.Muted,
            modifier = Modifier.padding(16.dp))
        if (VoicePlayer.state == VoicePlayState.PLAYING ||
            VoicePlayer.state == VoicePlayState.LOADING) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(color = TK.Navy, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text("Playing sample…", color = TK.Muted,
                    style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { VoicePlayer.stop() }) { Text("Stop", color = TK.Red) }
            }
        }
        VoicePlayer.message?.let {
            Text(it, color = TK.Red, style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
        }

        voiceCard(VoiceEngineKind.GOOGLE, "1 · Google Indian English",
            "System voice · ${VoicePlayer.googleVoiceLabel} · no app download", null) {
            if (!VoicePlayer.googleHasIndian) {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = {
                    if (!VoicePlayer.openGoogleVoiceDownload(context))
                        Toast.makeText(context,
                            "Open phone Settings > Text-to-speech to download the Indian voice",
                            Toast.LENGTH_LONG).show()
                }, shape = RoundedCornerShape(8.dp)) {
                    Text("Download Indian voice", color = TK.Navy)
                }
            }
        }
        voiceCard(VoiceEngineKind.KOKORO, "2 · Kokoro-82M (offline)",
            "Natural studio voice · pack ${VoiceCatalog.mb(VoiceCatalog.kokoroPack.downloadBytes)} download",
            VoiceCatalog.kokoroPack) {
            Spacer(Modifier.height(12.dp))
            Text("Speaker", style = MaterialTheme.typography.labelSmall, color = TK.Muted)
            VoiceCatalog.kokoroSpeakers.forEach { sp ->
                val sel = speakerId == sp.id
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .background(if (sel) TK.ChipBg else Color.White)
                    .clickable {
                        speakerId = sp.id; state.prefs.kokoroSpeakerId = sp.id
                    }.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(sp.name, style = MaterialTheme.typography.titleSmall, color = TK.Ink)
                        Text(sp.accent, style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                    }
                    if (sel) Icon(Icons.Check, null, tint = TK.Red)
                }
            }
        }
        voiceCard(VoiceEngineKind.PIPER, "3 · Piper Alan (offline)",
            "British English male · pack ${VoiceCatalog.mb(VoiceCatalog.piperPack.downloadBytes)} download · " +
                "Piper has no Indian voice",
            VoiceCatalog.piperPack)
        Spacer(Modifier.height(10.dp))
        Text("Kokoro and Piper run fully on this device after the one-time pack " +
            "download — no internet needed to listen. Google voice uses your " +
            "phone's text-to-speech engine.",
            style = MaterialTheme.typography.bodySmall, color = TK.Muted,
            modifier = Modifier.padding(horizontal = 16.dp))
        Spacer(Modifier.height(30.dp))
    }
}

/** Reader Listen bar: play/pause/stop, speed, voice picker entry. */
@Composable
fun ListenBar(state: AppState, title: String, paragraphs: List<String>) {
    val context = LocalContext.current
    var speed by remember { mutableFloatStateOf(state.prefs.listenSpeed) }
    val kind = kindOf(state.prefs)
    val pack = VoiceCatalog.pack(kind)
    val packReady = pack == null || VoicePlayer.packInstalled(context, pack)
    DisposableEffect(Unit) { onDispose { VoicePlayer.stop() } }

    Column(Modifier.fillMaxWidth().background(TK.ChipBg)
        .padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            when (VoicePlayer.state) {
                VoicePlayState.PLAYING, VoicePlayState.LOADING -> {
                    Button(onClick = { VoicePlayer.togglePause() },
                        colors = ButtonDefaults.buttonColors(containerColor = TK.Navy),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(52.dp)) {
                        Icon(Icons.Pause, null, tint = Color.White,
                            modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp)); Text("Pause")
                    }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = { VoicePlayer.stop() },
                        shape = RoundedCornerShape(8.dp)) {
                        Icon(Icons.Stop, null, tint = TK.Red, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp)); Text("Stop", color = TK.Red)
                    }
                }
                VoicePlayState.PAUSED -> {
                    Button(onClick = { VoicePlayer.togglePause() },
                        colors = ButtonDefaults.buttonColors(containerColor = TK.Navy),
                        shape = RoundedCornerShape(8.dp)) {
                        Icon(Icons.Play, null, tint = Color.White,
                            modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp)); Text("Resume")
                    }
                    Spacer(Modifier.width(8.dp))
                    OutlinedButton(onClick = { VoicePlayer.stop() },
                        shape = RoundedCornerShape(8.dp)) { Text("Stop", color = TK.Red) }
                }
                else -> {
                    Button(onClick = {
                        if (!packReady) state.push(Overlay.Voices)
                        else VoicePlayer.speak(context, kind,
                            VoiceCatalog.speaker(state.prefs.kokoroSpeakerId),
                            SpeechText.chunk(paragraphs, title), speed)
                    }, colors = ButtonDefaults.buttonColors(containerColor = TK.Red),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f).height(52.dp)) {
                        Icon(Icons.Play, null, tint = Color.White,
                            modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (packReady) "Listen to this news"
                            else "Listen to this news \u2014 get voice",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { state.push(Overlay.Voices) }) {
                Text("Voices", color = TK.Navy, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Speed", style = MaterialTheme.typography.labelSmall, color = TK.Muted)
            listOf(0.75f, 1f, 1.25f, 1.5f).forEach { s ->
                val sel = speed == s
                Box(Modifier.clip(RoundedCornerShape(14.dp))
                    .background(if (sel) TK.Navy else Color.White)
                    .clickable { speed = s; state.prefs.listenSpeed = s }
                    .padding(horizontal = 11.dp, vertical = 5.dp)) {
                    Text("${s}x", color = if (sel) Color.White else TK.Ink,
                        style = MaterialTheme.typography.labelMedium)
                }
            }
            Spacer(Modifier.weight(1f))
            Text(when (kind) {
                VoiceEngineKind.GOOGLE -> "Google Indian"
                VoiceEngineKind.KOKORO -> "Kokoro"
                VoiceEngineKind.PIPER -> "Piper Alan"
            }, style = MaterialTheme.typography.labelSmall, color = TK.Muted)
        }
        if (VoicePlayer.state == VoicePlayState.LOADING) {
            Spacer(Modifier.height(6.dp))
            Text("Preparing voice…", style = MaterialTheme.typography.bodySmall, color = TK.Muted)
        }
        VoicePlayer.message?.let {
            Spacer(Modifier.height(6.dp))
            Text(it, style = MaterialTheme.typography.bodySmall, color = TK.Red)
        }
    }
}

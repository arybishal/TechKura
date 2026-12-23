package com.arybishal.techkura.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.arybishal.techkura.data.*

private fun kindOf(prefs: Prefs): VoiceEngineKind =
    VoiceSelection.parse(prefs.voiceKind)

/** Voice picker: sample all three, download offline packs, pick one. */
@Composable
fun VoicesScreen(state: AppState) {
    val context = LocalContext.current
    var chosen by remember { mutableStateOf(kindOf(state.prefs)) }
    var speakerId by remember { mutableIntStateOf(state.prefs.kokoroSpeakerId) }
    var refreshTick by remember { mutableIntStateOf(0) }
    // Download state lives in VoicePlayer so leaving this screen
    // does not cancel the pack download.
    val downloading = VoicePlayer.downloadingKind
    val downloadPct = VoicePlayer.downloadPct

    LaunchedEffect(Unit) {
        VoicePlayer.selectedKind = chosen
        VoicePlayer.initGoogle(context)
        if (VoicePlayer.lastPackError == null &&
            state.prefs.voiceLastError.isNotBlank())
            VoicePlayer.lastPackError = state.prefs.voiceLastError
    }
    DisposableEffect(Unit) { onDispose { VoicePlayer.stop() } }

    fun sample(kind: VoiceEngineKind) {
        VoicePlayer.speak(
            context, kind, VoiceCatalog.speaker(speakerId),
            listOf(SpeechChunk(0, VoiceCatalog.SAMPLE_TEXT)), state.prefs.listenSpeed)
    }
    fun use(kind: VoiceEngineKind) {
        chosen = kind
        state.prefs.voiceKind = kind.name
        VoicePlayer.selectedKind = kind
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
        val selectable = VoiceSelection.canSelect(kind, installed, VoicePlayer.abiSupported)
        val isChosen = chosen == kind
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isChosen) TK.ChipBg else Color.White)
            .border(if (isChosen) 2.dp else 1.dp,
                if (isChosen) TK.Green else TK.ChipBg, RoundedCornerShape(12.dp))
            .then(if (selectable && !isChosen)
                Modifier.clickable { use(kind) } else Modifier)
            .padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Speaker, null, tint = TK.Navy, modifier = Modifier.size(26.dp))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(title, style = MaterialTheme.typography.titleMedium, color = TK.Ink)
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                }
                if (isChosen) Box(Modifier.clip(RoundedCornerShape(6.dp))
                    .background(TK.Green).padding(horizontal = 8.dp, vertical = 4.dp)) {
                    Text("SELECTED", color = Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold, maxLines = 1)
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
                        VoicePlayer.startDownload(context, pack) { err ->
                            refreshTick++
                            if (err != null) Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                            else {
                                // Auto-select the just-downloaded voice.
                                use(VoiceSelection.afterDownload(kind))
                                state.toast = "Voice pack installed and selected — tap Sample"
                            }
                        }
                    }, colors = ButtonDefaults.buttonColors(containerColor = TK.Navy),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text("Download voice pack · ${VoiceCatalog.mb(pack.downloadBytes)}",
                            maxLines = 1)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("One-time download, then selected automatically and works fully offline.",
                        style = MaterialTheme.typography.bodySmall, color = TK.Muted)
                }
                else -> {
                    // Stacked full-width actions: a single Row squeezed
                    // Sample + Use + Delete off narrow screens (v1.4.0 bug).
                    Button(onClick = { if (!isChosen) use(kind) },
                        enabled = !isChosen,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = TK.Navy,
                            disabledContainerColor = TK.Green,
                            disabledContentColor = Color.White),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        if (isChosen) {
                            Icon(Icons.Check, null, tint = Color.White,
                                modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(if (isChosen) "Selected — this voice reads your news"
                            else "Use this voice", maxLines = 1)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { sample(kind) },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).height(44.dp)) {
                            Icon(Icons.Play, null, tint = TK.Navy,
                                modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Sample", color = TK.Navy, maxLines = 1)
                        }
                        if (pack != null) OutlinedButton(onClick = {
                            VoicePlayer.deletePack(context, pack); refreshTick++
                            val next = VoiceSelection.afterDelete(kind, chosen)
                            if (next != chosen) use(next)
                            state.toast = "Voice pack deleted"
                        }, shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f).height(44.dp)) {
                            Text("Delete pack", color = TK.Red, maxLines = 1)
                        }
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
        Text("Tap a voice card or Use this voice to select it. " +
            "The selected voice reads articles from the Listen button.",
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
        VoicePlayer.lastPackError?.let {
            Text("Last voice error: $it", color = TK.Red,
                style = MaterialTheme.typography.bodySmall,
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
                        // Picking a speaker also selects Kokoro if ready.
                        if (VoicePlayer.packInstalled(context, VoiceCatalog.kokoroPack) &&
                            chosen != VoiceEngineKind.KOKORO) use(VoiceEngineKind.KOKORO)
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

/** Reader Listen bar: full-width Listen, play/pause/stop, speed, voices. */
@Composable
fun ListenBar(state: AppState, title: String, paragraphs: List<String>) {
    val context = LocalContext.current
    var speed by remember { mutableFloatStateOf(state.prefs.listenSpeed) }
    // Observable selection: never a stale default after picking a voice.
    LaunchedEffect(Unit) { VoicePlayer.selectedKind = kindOf(state.prefs) }
    val kind = VoicePlayer.selectedKind
    val pack = VoiceCatalog.pack(kind)
    val packReady = VoiceSelection.listenKind(
        kind, pack == null || VoicePlayer.packInstalled(context, pack),
        VoicePlayer.abiSupported) != null
    DisposableEffect(Unit) { onDispose { VoicePlayer.stop() } }

    Column(Modifier.fillMaxWidth().background(TK.ChipBg)
        .padding(horizontal = 14.dp, vertical = 10.dp)) {
        when (VoicePlayer.state) {
            VoicePlayState.PLAYING, VoicePlayState.LOADING -> Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { VoicePlayer.togglePause() },
                    colors = ButtonDefaults.buttonColors(containerColor = TK.Navy),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).height(52.dp)) {
                    Icon(Icons.Pause, null, tint = Color.White,
                        modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp)); Text("Pause", maxLines = 1)
                }
                OutlinedButton(onClick = { VoicePlayer.stop() },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).height(52.dp)) {
                    Icon(Icons.Stop, null, tint = TK.Red, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp)); Text("Stop", color = TK.Red, maxLines = 1)
                }
            }
            VoicePlayState.PAUSED -> Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { VoicePlayer.togglePause() },
                    colors = ButtonDefaults.buttonColors(containerColor = TK.Navy),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).height(52.dp)) {
                    Icon(Icons.Play, null, tint = Color.White,
                        modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp)); Text("Resume", maxLines = 1)
                }
                OutlinedButton(onClick = { VoicePlayer.stop() },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).height(52.dp)) {
                    Text("Stop", color = TK.Red, maxLines = 1)
                }
            }
            else -> Button(onClick = {
                    if (!packReady) state.push(Overlay.Voices)
                    else VoicePlayer.speak(context, kind,
                        VoiceCatalog.speaker(state.prefs.kokoroSpeakerId),
                        SpeechText.chunk(paragraphs, title), speed)
                }, colors = ButtonDefaults.buttonColors(containerColor = TK.Red),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().height(54.dp)) {
                Icon(Icons.Play, null, tint = Color.White,
                    modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (packReady) "Listen to this news"
                    else "Listen — voice pack needed",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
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
                        style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { state.push(Overlay.Voices) },
                contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text("Voices · " + when (kind) {
                    VoiceEngineKind.GOOGLE -> "Google Indian"
                    VoiceEngineKind.KOKORO -> "Kokoro"
                    VoiceEngineKind.PIPER -> "Piper Alan"
                }, color = TK.Navy, fontWeight = FontWeight.Bold, maxLines = 1)
            }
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

package com.arybishal.techkura.data

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.StatFs
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.BufferedInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Playback + voice-pack management. Every native call is guarded:
 * a sherpa-onnx load/generate failure surfaces as an honest error and
 * the Google voice stays available — never a crash, incl. on x86_64
 * emulators (LDPlayer) where x86_64 libs are bundled, and on other
 * ABIs where Kokoro/Piper are disabled with a message.
 */
object VoicePlayer {
    var state by mutableStateOf(VoicePlayState.IDLE)
    var currentParagraph by mutableIntStateOf(-2)
    var message by mutableStateOf<String?>(null)
    var activeKind by mutableStateOf(VoiceEngineKind.GOOGLE)
    /** Currently selected voice, observable so reader + picker never go stale. */
    var selectedKind by mutableStateOf(VoiceEngineKind.GOOGLE)
    /** Pack currently downloading/installing (survives leaving Voices). */
    var downloadingKind by mutableStateOf<VoiceEngineKind?>(null)
    var downloadPct by mutableIntStateOf(0)
    /** Last pack download/install error, shown in Voices for diagnosis. */
    var lastPackError by mutableStateOf<String?>(null)
    /** Fired on play/pause/stop so ListenService can sync its
     *  media session + notification (background playback). */
    @Volatile var onPlaybackChanged: ((VoicePlayState, String) -> Unit)? = null
    @Volatile var currentTitle: String = "TechKura article"
    private fun notifyPlayback() {
        try { onPlaybackChanged?.invoke(state, currentTitle) } catch (_: Throwable) { }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null
    @Volatile private var token = 0
    @Volatile private var paused = false
    private var googleTts: TextToSpeech? = null
    @Volatile private var googleReady = false
    var googleVoiceLabel by mutableStateOf("Checking Google voice…")
    var googleHasIndian by mutableStateOf(false)
    private var track: AudioTrack? = null

    // Cached sherpa engine (one at a time; recreated on pack/speaker change)
    private var sherpaKey: String? = null
    private var sherpaTts: Any? = null // com.k2fsa.sherpa.onnx.OfflineTts, via reflection-free cast below

    val abiSupported: Boolean
        get() = Build.SUPPORTED_ABIS.any { it == "arm64-v8a" || it == "x86_64" }

    // ---------- pack files ----------
    fun packDir(context: Context, pack: VoiceCatalog.Pack): File =
        File(File(context.filesDir, "voices"), pack.dirName)

    fun packInstalled(context: Context, pack: VoiceCatalog.Pack): Boolean {
        val dir = packDir(context, pack)
        // Required files are the truth (verified against the real
        // tarballs); the marker is a belt-and-braces record.
        return pack.requiredFiles.all { File(dir, it).let { f -> f.exists() && f.length() > 0 } }
    }

    fun packSizeBytes(context: Context, pack: VoiceCatalog.Pack): Long =
        packDir(context, pack).walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun deletePack(context: Context, pack: VoiceCatalog.Pack) {
        stop()
        if (sherpaKey?.startsWith(pack.dirName) == true) releaseSherpa()
        packDir(context, pack).deleteRecursively()
        File(File(context.filesDir, "voices"), pack.dirName + ".tar.bz2.part").delete()
    }

    private fun freeBytes(dir: File): Long = try {
        StatFs(dir.absolutePath).availableBytes
    } catch (_: Throwable) { Long.MAX_VALUE }

    /**
     * Download + extract a voice pack. Runs on VoicePlayer's own scope
     * (leaving the Voices screen does not cancel it), streams to a .part
     * file with HTTP Range resume, extracts streaming (low memory) to a
     * temp dir, verifies required files, then renames into place.
     * NEVER crashes the app: every failure incl. Error/OOM is caught,
     * recorded in lastPackError and reported via onDone(error).
     * onDone(null) = installed + verified.
     */
    fun startDownload(
        context: Context, pack: VoiceCatalog.Pack, onDone: (String?) -> Unit,
    ) {
        if (downloadingKind != null) return
        downloadingKind = pack.kind; downloadPct = 0; lastPackError = null
        val appContext = context.applicationContext
        scope.launch {
            val err = try {
                downloadPack(appContext, pack) { pct ->
                    downloadPct = pct
                }
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                "Voice pack failed: ${t.javaClass.simpleName}: ${t.message ?: ""}".trim()
            }
            downloadingKind = null
            if (err != null) {
                lastPackError = err
                runCatching { Prefs(appContext).voiceLastError = err }
            } else {
                runCatching { Prefs(appContext).voiceLastError = "" }
            }
            withContext(Dispatchers.Main) { onDone(err) }
        }
    }

    private suspend fun downloadPack(
        context: Context, pack: VoiceCatalog.Pack, onProgress: (Int) -> Unit,
    ): String? = withContext(Dispatchers.IO) {
        val voicesRoot = File(context.filesDir, "voices").apply { mkdirs() }
        val partFile = File(voicesRoot, pack.dirName + ".tar.bz2.part")
        val tmpDir = File(voicesRoot, pack.dirName + ".tmp")
        try {
            if (packInstalled(context, pack)) return@withContext null
            // Free-space check: download + extracted pack + margin.
            val already = if (partFile.exists()) partFile.length() else 0L
            val need = VoicePackLogic.spaceNeeded(pack.downloadBytes, already)
            if (freeBytes(voicesRoot) < need) {
                return@withContext "Not enough free space for this voice pack " +
                    "(needs about ${VoiceCatalog.mb(need)} free). Free some space and retry."
            }
            if (already > pack.downloadBytes) partFile.delete()
            if (!partFile.exists() || partFile.length() < pack.downloadBytes) {
                val err = fetchPack(pack, partFile, onProgress)
                if (err != null) return@withContext err // .part kept for resume
            }
            if (partFile.length() != pack.downloadBytes) {
                // Corrupt/truncated archive: drop it so retry is clean.
                val got = partFile.length(); partFile.delete()
                return@withContext "Download incomplete ($got of ${pack.downloadBytes} bytes). " +
                    "Check internet and retry."
            }
            // SHA-256 integrity (v2.3.0): verify against the published
            // hash when present, else against the hash recorded on
            // first install; a mismatch deletes the archive, never extracts.
            val digest = java.security.MessageDigest.getInstance("SHA-256")
            partFile.inputStream().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    digest.update(buf, 0, n)
                }
            }
            val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
            val recordedSha = try {
                File(packDir(context, pack), ".installed").takeIf { it.exists() }
                    ?.readLines()?.firstOrNull { it.startsWith("sha256=") }
                    ?.removePrefix("sha256=")?.trim()
            } catch (_: Exception) { null }
            val expectedSha = pack.sha256 ?: recordedSha
            if (!VoicePackLogic.hashMatches(expectedSha, actualSha)) {
                partFile.delete()
                return@withContext "Voice pack failed its SHA-256 check " +
                    "(file corrupted or changed). Please download again."
            }
            withContext(Dispatchers.Main) { onProgress(-1) }
            tmpDir.deleteRecursively(); tmpDir.mkdirs()
            // Streaming extract (low memory), strip top folder, path-safe.
            BufferedInputStream(partFile.inputStream(), 64 * 1024).use { raw ->
                TarArchiveInputStream(BZip2CompressorInputStream(raw)).use { tar ->
                    var entry = tar.nextEntry
                    while (entry != null) {
                        val rel = entry.name.substringAfter('/', "")
                        if (rel.isNotBlank() && !rel.contains("..")) {
                            val target = File(tmpDir, rel)
                            when {
                                entry.isDirectory -> target.mkdirs()
                                entry.isSymbolicLink -> {
                                    target.parentFile?.mkdirs()
                                    val linkTarget = File(target.parentFile, entry.linkName)
                                    runCatching {
                                        if (linkTarget.exists()) linkTarget.copyTo(target, true)
                                        else android.system.Os.symlink(
                                            entry.linkName, target.absolutePath)
                                    }
                                }
                                else -> {
                                    target.parentFile?.mkdirs()
                                    target.outputStream().use { out ->
                                        val buf = ByteArray(64 * 1024)
                                        while (true) {
                                            val n = tar.read(buf)
                                            if (n < 0) break
                                            out.write(buf, 0, n)
                                        }
                                    }
                                }
                            }
                        }
                        entry = tar.nextEntry
                    }
                }
            }
            val missing = pack.requiredFiles.filter {
                File(tmpDir, it).let { f -> !f.exists() || f.length() == 0L }
            }
            if (missing.isNotEmpty()) {
                tmpDir.deleteRecursively(); partFile.delete()
                return@withContext "Voice pack incomplete (missing ${missing.first()}). " +
                    "Please download again."
            }
            File(tmpDir, ".installed").writeText(
                "pack=${pack.dirName}\nbytes=${pack.downloadBytes}\nsha256=$actualSha\n")
            val dest = packDir(context, pack)
            dest.deleteRecursively()
            if (!tmpDir.renameTo(dest)) {
                tmpDir.copyRecursively(dest, overwrite = true)
                tmpDir.deleteRecursively()
            }
            partFile.delete()
            if (!packInstalled(context, pack)) {
                return@withContext "Voice pack installed but could not be verified. " +
                    "Please download again."
            }
            null
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            // Includes Error/OOM/NoClassDefFoundError: never close the app.
            runCatching { tmpDir.deleteRecursively() }
            if (t is OutOfMemoryError) {
                "Not enough memory to install this voice pack. " +
                    "Close other apps and retry."
            } else {
                "Voice pack failed: ${t.javaClass.simpleName}" +
                    (t.message?.let { ": $it" } ?: "") + ". Please retry."
            }
        }
    }

    /** Stream the archive to partFile, resuming with Range when possible. */
    private suspend fun fetchPack(
        pack: VoiceCatalog.Pack, partFile: File, onProgress: (Int) -> Unit,
    ): String? {
        var resumeFrom = if (partFile.exists()) partFile.length() else 0L
        if (resumeFrom >= pack.downloadBytes) resumeFrom = 0
        var url = URL(pack.url)
        var conn: HttpURLConnection
        var hops = 0
        while (true) {
            conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 20000; readTimeout = 60000
                setRequestProperty("User-Agent", "TechKura")
                if (resumeFrom > 0) setRequestProperty("Range", "bytes=$resumeFrom-")
                instanceFollowRedirects = false
            }
            val code = conn.responseCode
            if (code in 301..308) {
                val loc = conn.getHeaderField("Location")
                    ?: return "Download failed (redirect without location)."
                conn.disconnect(); url = URL(url, loc)
                if (++hops > 6) return "Too many redirects downloading voice pack."
            } else break
        }
        val append = when (conn.responseCode) {
            206 -> resumeFrom > 0
            200 -> false // server ignored Range: restart cleanly
            416 -> { partFile.delete(); return "Download restarted — please tap Download again." }
            else -> return "Download failed (HTTP ${conn.responseCode}). " +
                "Check internet and retry — progress is kept."
        }
        var done = if (append) resumeFrom else 0L
        conn.inputStream.use { input ->
            java.io.FileOutputStream(partFile, append).use { out ->
                val buf = ByteArray(64 * 1024); var lastPct = -1
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    out.write(buf, 0, n); done += n
                    val pct = VoicePackLogic.percent(done, pack.downloadBytes)
                    if (pct != lastPct) {
                        lastPct = pct
                        withContext(Dispatchers.Main) { onProgress(pct) }
                    }
                }
                out.flush()
            }
        }
        return null
    }

    // ---------- Google TTS ----------
    fun initGoogle(context: Context) {
        if (googleTts != null) return
        try {
            googleTts = TextToSpeech(context.applicationContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    googleReady = true
                    applyGoogleVoice()
                } else {
                    googleVoiceLabel = "Google voice unavailable on this device"
                }
            }
        } catch (_: Throwable) {
            googleVoiceLabel = "Google voice unavailable on this device"
        }
    }

    private fun applyGoogleVoice(): String {
        val tts = googleTts ?: return googleVoiceLabel
        return try {
            val voices = tts.voices ?: emptySet()
            val indian = voices.filter {
                it.locale?.language == "en" && it.locale?.country.equals("IN", true)
            }.sortedBy { it.isNetworkConnectionRequired }
            val gb = voices.filter {
                it.locale?.language == "en" && it.locale?.country.equals("GB", true)
            }.sortedBy { it.isNetworkConnectionRequired }
            val us = voices.filter { it.locale?.language == "en" }
                .sortedBy { it.isNetworkConnectionRequired }
            googleHasIndian = indian.isNotEmpty()
            val pick = indian.firstOrNull() ?: gb.firstOrNull() ?: us.firstOrNull()
            if (pick != null) {
                tts.voice = pick
                googleVoiceLabel = when {
                    indian.isNotEmpty() -> "Indian English (en-IN)" +
                        if (pick.isNetworkConnectionRequired) " · online voice" else " · offline"
                    gb.isNotEmpty() -> "British English (en-GB) — Indian voice not installed"
                    else -> "English (${pick.locale}) — Indian voice not installed"
                }
            } else {
                tts.language = Locale("en", "IN")
                googleVoiceLabel = "Indian voice not installed — tap Download voice"
            }
            googleVoiceLabel
        } catch (_: Throwable) {
            googleVoiceLabel = "Google voice error"; googleVoiceLabel
        }
    }

    fun openGoogleVoiceDownload(context: Context): Boolean = try {
        context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true
    } catch (_: Throwable) { false }

    // ---------- sherpa ----------
    private fun releaseSherpa() {
        try { (sherpaTts as? com.k2fsa.sherpa.onnx.OfflineTts)?.release() } catch (_: Throwable) { }
        sherpaTts = null; sherpaKey = null
    }

    private fun sherpaEngine(
        context: Context, kind: VoiceEngineKind, speaker: KokoroSpeaker,
    ): com.k2fsa.sherpa.onnx.OfflineTts {
        val pack = VoiceCatalog.pack(kind)!!
        val key = pack.dirName + ":" + if (kind == VoiceEngineKind.KOKORO) speaker.lang else "piper"
        (sherpaTts as? com.k2fsa.sherpa.onnx.OfflineTts)?.let {
            if (sherpaKey == key) return it
        }
        releaseSherpa()
        val dir = packDir(context, pack)
        val model = when (kind) {
            VoiceEngineKind.KOKORO -> com.k2fsa.sherpa.onnx.OfflineTtsModelConfig(
                kokoro = com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig(
                    model = File(dir, "model.onnx").absolutePath,
                    voices = File(dir, "voices.bin").absolutePath,
                    tokens = File(dir, "tokens.txt").absolutePath,
                    dataDir = File(dir, "espeak-ng-data").absolutePath,
                    lexicon = listOf("lexicon-us-en.txt", "lexicon-gb-en.txt", "lexicon-zh.txt")
                        .map { File(dir, it) }.filter { it.exists() }
                        .joinToString(",") { it.absolutePath },
                    lang = speaker.lang,
                    dictDir = File(dir, "dict").absolutePath,
                ), numThreads = 2, debug = false, provider = "cpu")
            else -> com.k2fsa.sherpa.onnx.OfflineTtsModelConfig(
                vits = com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig(
                    model = File(dir, "en_GB-alan-medium.onnx").absolutePath,
                    tokens = File(dir, "tokens.txt").absolutePath,
                    dataDir = File(dir, "espeak-ng-data").absolutePath,
                ), numThreads = 2, debug = false, provider = "cpu")
        }
        val tts = com.k2fsa.sherpa.onnx.OfflineTts(
            config = com.k2fsa.sherpa.onnx.OfflineTtsConfig(
                model = model, maxNumSentences = 1))
        sherpaTts = tts; sherpaKey = key
        return tts
    }

    // ---------- playback ----------
    fun stop() {
        token++; paused = false
        job?.cancel(); job = null
        try { googleTts?.stop() } catch (_: Throwable) { }
        try { track?.pause(); track?.flush(); track?.release() } catch (_: Throwable) { }
        track = null
        if (state != VoicePlayState.ERROR) state = VoicePlayState.IDLE
        currentParagraph = -2
        notifyPlayback()
    }

    fun togglePause() {
        when (state) {
            VoicePlayState.PLAYING -> {
                paused = true; state = VoicePlayState.PAUSED
                try { googleTts?.stop() } catch (_: Throwable) { }
                try { track?.pause() } catch (_: Throwable) { }
            }
            VoicePlayState.PAUSED -> { paused = false; state = VoicePlayState.PLAYING
                try { track?.play() } catch (_: Throwable) { } }
            else -> { }
        }
        notifyPlayback()
    }

    /**
     * Speak chunks with the chosen engine. onDone fires on natural finish.
     * Pause: Google restarts the current chunk on resume; sherpa pauses
     * the AudioTrack mid-chunk.
     */
    fun speak(
        context: Context, kind: VoiceEngineKind, speaker: KokoroSpeaker,
        chunks: List<SpeechChunk>, speed: Float, title: String = "TechKura article",
    ) {
        currentTitle = title.ifBlank { "TechKura article" }
        stop()
        if (chunks.isEmpty()) { message = "Nothing to read in this article yet."; return }
        activeKind = kind; message = null; paused = false
        state = VoicePlayState.LOADING
        notifyPlayback()
        val my = ++token
        val rate = VoiceStateLogic.clampSpeed(speed)
        job = scope.launch {
            try {
                when (kind) {
                    VoiceEngineKind.GOOGLE -> speakGoogle(context, chunks, rate, my)
                    else -> speakSherpa(context, kind, speaker, chunks, rate, my)
                }
                if (my == token) { state = VoicePlayState.IDLE; currentParagraph = -2; notifyPlayback() }
            } catch (e: Throwable) {
                if (my == token) {
                    state = VoicePlayState.ERROR
                    message = when (kind) {
                        VoiceEngineKind.GOOGLE -> "Google voice failed. Try again or pick another voice."
                        else -> "Offline voice failed (${e.message ?: e.javaClass.simpleName}). " +
                            "Your selected voice was kept — retry, re-download the pack, or pick Google in Voices."
                    }
                    currentParagraph = -2
                    notifyPlayback()
                }
            }
        }
    }

    private suspend fun speakGoogle(
        context: Context, chunks: List<SpeechChunk>, rate: Float, my: Int,
    ) {
        initGoogle(context)
        var waited = 0
        while (!googleReady && waited < 5000 && my == token) { delay(100); waited += 100 }
        val tts = googleTts ?: throw IllegalStateException("no tts")
        if (!googleReady) throw IllegalStateException("tts not ready")
        applyGoogleVoice()
        tts.setSpeechRate(rate)
        var i = 0
        while (i < chunks.size && my == token) {
            while (paused && my == token) delay(150)
            if (my != token) break
            currentParagraph = chunks[i].paragraphIndex
            state = VoicePlayState.PLAYING
            val finished = suspendCancellableCoroutine<Boolean> { cont ->
                tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) { }
                    override fun onDone(id: String?) { if (cont.isActive) cont.resume(true) }
                    @Deprecated("deprecated") override fun onError(id: String?) {
                        if (cont.isActive) cont.resume(false)
                    }
                    override fun onError(id: String?, code: Int) {
                        if (cont.isActive) cont.resume(false)
                    }
                })
                val r = tts.speak(chunks[i].text, TextToSpeech.QUEUE_FLUSH, null, "tk-$my-$i")
                if (r == TextToSpeech.ERROR && cont.isActive) cont.resume(false)
                cont.invokeOnCancellation { try { tts.stop() } catch (_: Throwable) { } }
            }
            if (my != token) break
            if (paused) continue // resume replays current chunk
            if (!finished) throw IllegalStateException("utterance error")
            i++
        }
    }

    private suspend fun speakSherpa(
        context: Context, kind: VoiceEngineKind, speaker: KokoroSpeaker,
        chunks: List<SpeechChunk>, rate: Float, my: Int,
    ) {
        if (!abiSupported) throw IllegalStateException("unsupported ABI")
        val pack = VoiceCatalog.pack(kind)!!
        if (!packInstalled(context, pack)) throw IllegalStateException("pack missing")
        val tts = withContext(Dispatchers.Default) { sherpaEngine(context, kind, speaker) }
        val sid = if (kind == VoiceEngineKind.KOKORO) speaker.id else 0
        // Generate first chunk, then keep one chunk ahead while playing.
        var next = scope.async(Dispatchers.Default) {
            tts.generate(chunks[0].text, sid, rate)
        }
        for (i in chunks.indices) {
            if (my != token) break
            val audio = next.await()
            if (audio.samples.isEmpty() || audio.sampleRate <= 0)
                throw IllegalStateException("voice generated no audio")
            if (i + 1 < chunks.size) {
                val nxt = chunks[i + 1]
                next = scope.async(Dispatchers.Default) { tts.generate(nxt.text, sid, rate) }
            }
            currentParagraph = chunks[i].paragraphIndex
            state = if (paused) VoicePlayState.PAUSED else VoicePlayState.PLAYING
            playSamples(audio.samples, audio.sampleRate, my)
        }
    }

    private suspend fun playSamples(samples: FloatArray, sampleRate: Int, my: Int) {
        if (samples.isEmpty()) return
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                .setSampleRate(sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(maxOf(minBuf, samples.size * 4))
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = t
        try {
            if (!paused) t.play()
            var off = 0
            while (off < samples.size && my == token) {
                while (paused && my == token) delay(120)
                if (my != token) break
                val n = t.write(samples, off, minOf(8192, samples.size - off),
                    AudioTrack.WRITE_BLOCKING)
                if (n < 0) break
                off += n
            }
            // Wait for the tail to actually play out.
            while (my == token && !paused &&
                t.playbackHeadPosition < samples.size) delay(60)
            while (paused && my == token) delay(120)
        } finally {
            try { t.pause(); t.flush(); t.release() } catch (_: Throwable) { }
            if (track === t) track = null
        }
    }
}

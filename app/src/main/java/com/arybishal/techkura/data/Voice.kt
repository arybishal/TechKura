package com.arybishal.techkura.data

/**
 * Listen voices (v1.4.0): three engines, user samples and picks.
 *  1. Google TTS en-IN — system voice, no download in app.
 *  2. Kokoro-82M — offline pack downloaded in app (~350 MB), speakers
 *     hf_alpha (Hindi voice reading English: Indian-accent attempt),
 *     af_heart (American), bf_emma (British).
 *  3. Piper en_GB-alan — offline pack (~67 MB), British male. Piper has
 *     no Indian-English voice; labelled honestly.
 * Models are NOT bundled; APK only carries the sherpa-onnx runtime.
 */
enum class VoiceEngineKind { GOOGLE, KOKORO, PIPER }

data class KokoroSpeaker(val id: Int, val name: String, val accent: String, val lang: String)

object VoiceCatalog {
    const val SAMPLE_TEXT =
        "Welcome to TechKura. This is a sample of how the news will sound " +
            "when you tap Listen on any article."

    val kokoroSpeakers = listOf(
        KokoroSpeaker(31, "Alpha (hf_alpha)", "Hindi voice reading English — Indian-accent attempt", "en-us"),
        KokoroSpeaker(3, "Heart (af_heart)", "American English, female, very clear", "en-us"),
        KokoroSpeaker(21, "Emma (bf_emma)", "British English, female, very clear", "en-gb"),
    )

    fun speaker(id: Int): KokoroSpeaker =
        kokoroSpeakers.firstOrNull { it.id == id } ?: kokoroSpeakers[0]

    data class Pack(
        val kind: VoiceEngineKind,
        val dirName: String,
        val url: String,
        val downloadBytes: Long,
        val requiredFiles: List<String>,
        /** Upstream SHA-256 when published; null = upstream publishes
         *  none, so first install records the hash (trust-on-first-use)
         *  and every later install/repair must match it. */
        val sha256: String? = null,
    )

    // Verified 2026-12-23 via HEAD on k2-fsa/sherpa-onnx tts-models:
    // kokoro-multi-lang-v1_0.tar.bz2 = 349,886,476 bytes
    // vits-piper-en_GB-alan-medium.tar.bz2 = 67,220,121 bytes
    val kokoroPack = Pack(
        VoiceEngineKind.KOKORO, "kokoro-multi-lang-v1_0",
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/" +
            "kokoro-multi-lang-v1_0.tar.bz2",
        349_886_476L,
        listOf("model.onnx", "voices.bin", "tokens.txt",
            "espeak-ng-data/phondata", "lexicon-us-en.txt", "lexicon-gb-en.txt"),
    )
    val piperPack = Pack(
        VoiceEngineKind.PIPER, "vits-piper-en_GB-alan-medium",
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/" +
            "vits-piper-en_GB-alan-medium.tar.bz2",
        67_220_121L,
        listOf("en_GB-alan-medium.onnx", "tokens.txt", "espeak-ng-data/phondata"),
    )

    fun pack(kind: VoiceEngineKind): Pack? = when (kind) {
        VoiceEngineKind.KOKORO -> kokoroPack
        VoiceEngineKind.PIPER -> piperPack
        VoiceEngineKind.GOOGLE -> null
    }

    fun mb(bytes: Long): String = "%.0f MB".format(bytes / 1048576.0)
}

/** One speakable unit, tied to its paragraph for highlighting. */
data class SpeechChunk(val paragraphIndex: Int, val text: String)

object SpeechText {
    /** Strip reader markers ([img]…, ## heading, • bullet) for speech. */
    fun clean(paragraph: String): String = paragraph
        .removePrefix("## ")
        .removePrefix("• ")
        .replace(Regex("\\s+"), " ")
        .trim()

    fun isSpeakable(paragraph: String): Boolean =
        !paragraph.startsWith("[img]") && clean(paragraph).length >= 2

    /**
     * Split paragraphs into sentence chunks (max ~220 chars) so playback
     * can pause/resume and highlight the current paragraph. Headings are
     * spoken as their own chunk.
     */
    fun chunk(paragraphs: List<String>, title: String? = null): List<SpeechChunk> {
        val out = mutableListOf<SpeechChunk>()
        if (!title.isNullOrBlank()) out += SpeechChunk(-1, clean(title))
        paragraphs.forEachIndexed { idx, para ->
            if (!isSpeakable(para)) return@forEachIndexed
            val text = clean(para)
            // Sentence split keeping terminators; abbreviations like
            // "U.S." may split early — harmless for speech.
            val sentences = Regex("(?<=[.!?])\\s+(?=[A-Z0-9\"“])")
                .split(text).map { it.trim() }.filter { it.isNotEmpty() }
            var buf = StringBuilder()
            fun flush() {
                if (buf.isNotEmpty()) { out += SpeechChunk(idx, buf.toString()); buf = StringBuilder() }
            }
            for (s in sentences.ifEmpty { listOf(text) }) {
                if (s.length > 260) {
                    flush()
                    // Very long sentence: split on commas/semicolons.
                    var part = StringBuilder()
                    for (piece in s.split(Regex("(?<=[,;:])\\s+"))) {
                        if (part.length + piece.length > 220 && part.isNotEmpty()) {
                            out += SpeechChunk(idx, part.toString()); part = StringBuilder()
                        }
                        if (part.isNotEmpty()) part.append(' ')
                        part.append(piece)
                    }
                    if (part.isNotEmpty()) out += SpeechChunk(idx, part.toString())
                } else if (buf.length + s.length > 220 && buf.isNotEmpty()) {
                    flush(); buf.append(s)
                } else {
                    if (buf.isNotEmpty()) buf.append(' ')
                    buf.append(s)
                }
            }
            flush()
        }
        return out
    }
}

enum class VoicePlayState { IDLE, LOADING, PLAYING, PAUSED, ERROR }

/** Pure state transitions, unit-tested. */
object VoiceStateLogic {
    fun afterToggle(state: VoicePlayState): VoicePlayState = when (state) {
        VoicePlayState.PLAYING -> VoicePlayState.PAUSED
        VoicePlayState.PAUSED -> VoicePlayState.PLAYING
        else -> state
    }

    fun canUse(kind: VoiceEngineKind, packInstalled: Boolean, abiSupported: Boolean): Boolean =
        kind == VoiceEngineKind.GOOGLE || (packInstalled && abiSupported)

    fun clampSpeed(speed: Float): Float = speed.coerceIn(0.75f, 1.5f)
}

/** Pure voice-selection rules, unit-tested (v1.4.1 select bug fix). */
object VoiceSelection {
    fun parse(stored: String?): VoiceEngineKind =
        VoiceEngineKind.values().firstOrNull { it.name == stored }
            ?: VoiceEngineKind.GOOGLE

    /** A downloaded pack can always be selected; Google always can. */
    fun canSelect(kind: VoiceEngineKind, packInstalled: Boolean,
                  abiSupported: Boolean): Boolean =
        VoiceStateLogic.canUse(kind, packInstalled, abiSupported)

    /** Download finishing auto-selects that voice. */
    fun afterDownload(kind: VoiceEngineKind): VoiceEngineKind = kind

    /** Deleting the selected pack falls back to Google, explicitly. */
    fun afterDelete(deleted: VoiceEngineKind, current: VoiceEngineKind): VoiceEngineKind =
        if (deleted == current) VoiceEngineKind.GOOGLE else current

    /**
     * Listen must use the selected voice. If its pack vanished, report
     * unavailable (null) instead of silently reading with the default.
     */
    fun listenKind(selected: VoiceEngineKind, packInstalled: Boolean,
                   abiSupported: Boolean): VoiceEngineKind? =
        if (canSelect(selected, packInstalled, abiSupported)) selected else null
}

/** Pure pack download/install rules, unit-tested (v1.4.2 crash fix). */
object VoicePackLogic {
    /** SHA-256 hex of [bytes] (pure, unit-tested). */
    fun sha256Hex(bytes: ByteArray): String =
        java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    fun hashMatches(expected: String?, actual: String): Boolean =
        expected.isNullOrBlank() || expected.equals(actual, ignoreCase = true)
    fun percent(done: Long, total: Long): Int =
        if (total <= 0) 0 else (done * 100 / total).toInt().coerceIn(0, 99)

    /** Free bytes needed: remaining download + extracted pack + margin. */
    fun spaceNeeded(downloadBytes: Long, alreadyDownloaded: Long): Long =
        (downloadBytes - alreadyDownloaded).coerceAtLeast(0) +
            downloadBytes * 3 / 2 + 50L * 1024 * 1024

    /** Resume only a partial file smaller than the full archive. */
    fun resumeFrom(partBytes: Long, downloadBytes: Long): Long =
        if (partBytes in 1 until downloadBytes) partBytes else 0L
}

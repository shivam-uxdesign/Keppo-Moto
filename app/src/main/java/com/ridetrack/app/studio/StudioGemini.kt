package com.ridetrack.app.studio

import com.ridetrack.app.ui.format.Units
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.ridetrack.app.transcribe.AppCheckSetup
import com.ridetrack.app.transcribe.FirebaseTranscriber
import com.ridetrack.app.transcribe.GeminiQuota
import com.ridetrack.app.transcribe.RemoteModel
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.roundToLong

/** A story Gemini found in the ride: one idea, told by these bits. */
data class Story(val name: String, val ids: List<String>)

/** What Gemini decided as the Reel's director. */
data class Direction(
    val title: String?,
    val postCaption: String?,
    val hookId: String?,
    val punch: Map<String, Float>,
    /** A few words for the first frame, readable with the sound off. */
    val hookLine: String? = null,
    /** The rider's sign-off, to close the Reel; null if they didn't say one. */
    val endingId: String? = null,
    val stories: List<Story> = emptyList(),
)

/** What a coach tip lets the rider do with one tap. */
enum class TipAction { TITLE_ON_HOOK, SHORTER, VOICE_OVER, OTHER_RIDES, STORY }

/** One "make the next one better" tip; [nextRide] tips go on the shot list for the next ride. */
data class Tip(val text: String, val action: TipAction? = null, val nextRide: Boolean = false)

/**
 * Studio's Gemini calls, through the app's Firebase project (no key for riders):
 * timed captions for a clip (only its sound is sent), and the director (text only).
 */
class StudioGemini(private val preferred: () -> String?, private val onWorking: (String) -> Unit) {

    /** The clip's speech as timed lines; empty when nothing clear was said. */
    suspend fun captions(audio: File, mime: String = "audio/mp4"): List<CaptionLine> {
        val bytes = audio.readBytes()
        // Hearing words needs no big model: the lite ones first (cheaper, a bigger free allowance).
        val text = call(json = true, models = HEAR_MODELS, timeoutMs = timeoutFor(bytes.size.toLong())) { m ->
            m.generateContent(content { inlineData(bytes, mime); text(StudioText.CAPTIONS_PROMPT) }).text.orEmpty()
        }
        return StudioText.parseLines(text) ?: emptyList()
    }

    /** Picks the hook, scores each bit, names the Reel and writes the post caption. */
    suspend fun direct(rideName: String, stats: String, bits: List<Bit>): Direction? {
        val prompt = StudioText.directorPrompt(rideName, stats, bits)
        val text = call(json = true) { m -> m.generateContent(prompt).text.orEmpty() }
        return StudioText.parseDirection(text, bits.map { it.id }.toSet())
    }

    /**
     * Captions for several clips in one request (the free tier allows few requests a day): each
     * clip's lines, in the same order; null for a clip Gemini skipped, empty for no speech.
     */
    suspend fun captionsBatch(audios: List<File>, models: List<String> = HEAR_MODELS, singing: Boolean = false, slow: Boolean = false): List<List<CaptionLine>?> = hear(audios, models, singing, slow).map { it?.lines }

    /** What was said in each clip, and the sounds heard in it (scream, laugh…), in one request. */
    data class Heard(val lines: List<CaptionLine>, val sounds: List<String>)

    /**
     * [singing]: asked again after Gemini refused to write a song's words (RECITATION, the rider
     * singing along): the song becomes "♪ singing" and the rest is written as usual.
     * [slow]: asked again after one clip alone took too long: twice the time.
     */
    suspend fun hear(audios: List<File>, models: List<String> = HEAR_MODELS, singing: Boolean = false, slow: Boolean = false): List<Heard?> {
        if (audios.isEmpty()) return emptyList()
        val parts = audios.map { it.readBytes() }
        // The cleaned voice goes as WAV (CleanVoiceFile); a clip's own sound as AAC.
        val mimes = audios.map { if (it.extension == "wav") "audio/wav" else "audio/mp4" }
        val wait = timeoutFor(parts.sumOf { it.size.toLong() }).let { if (slow) it * 2 else it }
        val text = call(json = true, models = models, timeoutMs = wait) { m ->
            m.generateContent(
                content {
                    parts.forEachIndexed { i, bytes ->
                        text("Clip ${i + 1}:")
                        inlineData(bytes, mimes[i])
                    }
                    text(StudioText.batchPrompt(parts.size) + if (singing) "\n$SINGING_RULE" else "")
                },
            ).text.orEmpty()
        }
        val sounds = StudioText.parseSounds(text, audios.size)
        return StudioText.parseBatch(text, audios.size).mapIndexed { i, l -> l?.let { Heard(it, sounds.getOrNull(i).orEmpty()) } }
    }

    /** Storyboard: one chat turn, JSON back (see StoryboardEngine). */
    /** Ask across all rides: the ask read into a search (JSON, see [AskPrompt]). One text request. */
    suspend fun askFilter(prompt: String): String =
        call(json = true, temperature = 0.2f) { m -> m.generateContent(prompt).text.orEmpty() }

    /** A ride's notes for Keppo Journal (JSON, see RideNotes): one small text request, lite models first. */
    suspend fun rideNotes(prompt: String): String =
        call(json = true, models = FirebaseTranscriber.LITE + FirebaseTranscriber.MODELS, temperature = 0.3f) { m -> m.generateContent(prompt).text.orEmpty() }

    suspend fun storyboard(prompt: String): String =
        call(json = true, temperature = 0.7f, timeoutMs = 150_000) { m -> m.generateContent(prompt).text.orEmpty() }

    /** A voice note, as text the rider can check before sending. */
    suspend fun voiceNote(audio: ByteArray, mime: String = "audio/wav"): String {
        val text = call(json = false, models = FirebaseTranscriber.LITE + FirebaseTranscriber.MODELS, timeoutMs = timeoutFor(audio.size.toLong())) { m ->
            m.generateContent(content { inlineData(audio, mime); text("Write down exactly what is said in this voice note. ${SpeechLanguage.RULE} Reply with only the words.") }).text.orEmpty()
        }
        return text.trim().trim('"')
    }

    /** Scripts for [prompt] (a content plan, one piece, or a rewrite); text only, clips by their keys. */
    suspend fun scripts(prompt: String, footage: List<Footage>, onAnswer: (String) -> Unit = {}, onUnreadable: (String) -> Unit = {}): List<Script> {
        // Several scripts are a long answer (up to 15 with Show all): give it three minutes.
        val text = call(json = true, temperature = 0.7f, timeoutMs = 180_000) { m -> m.generateContent(prompt).text.orEmpty() }
        onAnswer(text)
        return ScriptWriter.parsePieces(text, footage).also { if (it.isEmpty()) onUnreadable(text) }
    }

    /** A style from the rider's words ("night ride, neon, punchy, big yellow captions"); null if the answer couldn't be read. */
    suspend fun styleFromWords(words: String, id: String): StudioStyle? {
        val text = call(json = true, temperature = 0.6f) { m -> m.generateContent(StyleJson.wordsPrompt(words)).text.orEmpty() }
        return StyleJson.fromGemini(text, id)
    }

    /** A style that approximates a reference video's look and pace, from a few of its frames (JPEG). */
    suspend fun styleFromFrames(frames: List<ByteArray>, id: String): StudioStyle? {
        val text = call(json = true, temperature = 0.4f, timeoutMs = timeoutFor(frames.sumOf { it.size.toLong() }, base = 120_000)) { m ->
            m.generateContent(
                content {
                    frames.forEach { inlineData(it, "image/jpeg") }
                    text(StyleJson.REFERENCE_PROMPT)
                },
            ).text.orEmpty()
        }
        return StyleJson.fromGemini(text, id)
    }

    /** What can be seen in each clip, from two frames of each (one request for several clips). */
    suspend fun seen(frames: List<List<ByteArray>>): List<List<String>>? {
        val text = call(json = true, models = FirebaseTranscriber.LITE + FirebaseTranscriber.MODELS, timeoutMs = timeoutFor(frames.sumOf { f -> f.sumOf { it.size.toLong() } }, base = 90_000)) { m ->
            m.generateContent(
                content {
                    frames.forEachIndexed { i, fs ->
                        text("Clip ${i + 1}:")
                        fs.forEach { inlineData(it, "image/jpeg") }
                    }
                    text(ClipSearch.seenPrompt(frames.size))
                },
            ).text.orEmpty()
        }
        return ClipSearch.parseSeen(text, frames.size)
    }

    /** Instagram caption and YouTube title and description for a made video. */
    suspend fun postTexts(title: String, about: String, caption: String): PostTexts? {
        val text = call(json = true, temperature = 0.6f) { m -> m.generateContent(Posting.postPrompt(title, about, caption)).text.orEmpty() }
        return Posting.parsePost(text)
    }

    /** The edit's caption lines in another language, same count and order; null if it couldn't be read. */
    suspend fun translate(lines: List<String>, lang: String): List<String>? {
        val text = call(json = true) { m -> m.generateContent(Posting.translatePrompt(lines, lang)).text.orEmpty() }
        return Posting.parseTranslation(text, lines.size)
    }

    /** Whether the first 3 seconds (three frames, JPEG) would stop the scroll. */
    suspend fun hookCheck(frames: List<ByteArray>, hookLine: String): HookCheck? {
        val text = call(json = true, timeoutMs = 90_000) { m ->
            m.generateContent(
                content {
                    frames.forEach { inlineData(it, "image/jpeg") }
                    text(Posting.hookPrompt(hookLine))
                },
            ).text.orEmpty()
        }
        return Posting.parseHook(text)
    }

    /** A plain answer that needs today's facts: Gemini searches Google first (e.g. the petrol price in a city). */
    suspend fun searched(prompt: String): String =
        call(json = false, temperature = 0f, tools = listOf(com.google.firebase.ai.type.Tool.googleSearch())) { m -> m.generateContent(prompt).text.orEmpty() }

    /** Funny lines for caption clips, by key (one request for many). */
    suspend fun jokes(prompt: String): Map<String, List<String>> {
        val text = call(json = true, temperature = 0.9f) { m -> m.generateContent(prompt).text.orEmpty() }
        return ScriptWriter.parseJokes(text)
    }

    /** English for [lines] (Hinglish captions), by position; null for lines that need none. */
    suspend fun english(lines: List<String>): List<String?> {
        if (lines.isEmpty()) return emptyList()
        val text = call(json = true, models = FirebaseTranscriber.LITE + FirebaseTranscriber.MODELS) { m -> m.generateContent(StudioText.englishPrompt(lines)).text.orEmpty() }
        return StudioText.parseEnglish(text, lines.size) ?: List(lines.size) { null }
    }

    /** Tips for the next Reel, from a plain description of this one (text only). */
    suspend fun coach(summary: String): List<Tip> {
        val text = call(json = true) { m -> m.generateContent(StudioText.coachPrompt(summary)).text.orEmpty() }
        return StudioText.parseTips(text)
    }

    /** Tries the model that last worked, then the known names, then Remote Config's. */
    private suspend fun call(
        json: Boolean,
        models: List<String> = FirebaseTranscriber.MODELS,
        temperature: Float = 0.2f,
        timeoutMs: Long = REQUEST_TIMEOUT_MS,
        tools: List<com.google.firebase.ai.type.Tool>? = null,
        block: suspend (GenerativeModel) -> String,
    ): String {
        val main = models === FirebaseTranscriber.MODELS
        // A lite model remembered from before (captions used to set it) doesn't jump ahead for scripts.
        val queue = ArrayDeque(modelOrder(models, if (main) preferred()?.takeIf { it !in FirebaseTranscriber.LITE } else null))
        val tried = HashSet<String>()
        var remoteTried = false
        var last: Exception? = null
        var busy: FirebaseTranscriber.Busy? = null
        var refreshed = false
        val hiccups = HashSet<String>()
        while (true) {
            val name = queue.removeFirstOrNull() ?: if (!remoteTried) {
                remoteTried = true
                RemoteModel.get()?.takeIf { it !in tried } ?: continue
            } else {
                break
            }
            if (!tried.add(name)) continue
            // Over its free limit (Google said until when): don't spend a request finding out again.
            if (GeminiQuota.blocked(name)) {
                val left = ((GeminiQuota.freeAt(listOf(name)) ?: 0L) - System.currentTimeMillis()).coerceAtLeast(1_000) / 1000
                busy = busy ?: FirebaseTranscriber.Busy("Quota exceeded for metric: free_tier_requests, model: $name. Please retry in ${left}s.")
                continue
            }
            val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
                modelName = name,
                generationConfig = generationConfig {
                    this.temperature = temperature
                    if (json) responseMimeType = "application/json"
                },
                tools = tools,
            )
            try {
                // Sent again through dropped connections; a hung request would leave Studio waiting forever.
                val reply = steady(timeoutMs) { block(model) }
                // Only the main list's answer is remembered: a lite model hearing captions mustn't
                // become the one that writes scripts.
                return reply.also { if (main) onWorking(name) }
            } catch (e: QuotaExceededException) {
                // Each model has its own free allowance: remember this one is spent, try the next.
                GeminiQuota.block(name, e.message)
                busy = FirebaseTranscriber.Busy(e.message)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // Not reachable at all (no internet, a blocked address): other models won't help.
                if (com.ridetrack.app.transcribe.GeminiNet.isUnreachable(e)) throw e as? com.ridetrack.app.transcribe.GeminiUnreachable ?: com.ridetrack.app.transcribe.GeminiUnreachable(false, e)
                // Rejected pass: get a fresh one and try this model again, once.
                if (AppCheckSetup.isRejected(e) && !refreshed) {
                    refreshed = true
                    // The pass is fetched over the same shaky connection: once more when the internet is back.
                    if (AppCheckSetup.refresh() || (com.ridetrack.app.transcribe.GeminiNet.awaitOnline(60_000) && AppCheckSetup.refresh())) {
                        tried.remove(name); queue.addFirst(name); continue
                    }
                }
                // Gemini's side is briefly overloaded: this model once more a few seconds later, then the next.
                if (isServerHiccup(e) && !FirebaseTranscriber.isMissingModel(e)) {
                    last = e
                    if (hiccups.add(name)) { kotlinx.coroutines.delay(4_000); tried.remove(name); queue.addFirst(name) }
                    continue
                }
                if (!FirebaseTranscriber.isMissingModel(e)) throw e
                last = e
                FirebaseTranscriber.suggestedModel(e, name)?.takeIf { it !in tried }?.let { queue.addFirst(it) }
            }
        }
        throw busy ?: last ?: IllegalStateException("no Gemini model")
    }
}

/**
 * Sends one Gemini request through a shaky connection (mobile data while moving: a tower or 4G/5G
 * switch, a moment with no signal, a slow address lookup). When the request is cut off on the way,
 * it waits a little, then for Android to say the internet works again (up to [offlineMs]), and sends
 * it again: up to [waitsMs].size times. A reply slower than [timeoutMs] isn't sent again here (the
 * caller sends less instead); it ends as [GeminiUnreachable] with timedOut, as does a connection
 * that never comes back. Gemini's own answers (a refusal, a spent quota) pass straight through.
 */
internal suspend fun <T : Any> steady(
    timeoutMs: Long,
    waitsMs: List<Long> = DROP_WAITS_MS,
    offlineMs: Long = OFFLINE_WAIT_MS,
    block: suspend () -> T,
): T {
    var drops = 0
    while (true) {
        try {
            return kotlinx.coroutines.withTimeoutOrNull(timeoutMs) { block() }
                ?: throw com.ridetrack.app.transcribe.GeminiUnreachable(timedOut = true, java.io.IOException("Gemini didn't answer within ${timeoutMs / 1000} s"))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: com.ridetrack.app.transcribe.GeminiUnreachable) {
            throw e
        } catch (e: Exception) {
            if (!com.ridetrack.app.transcribe.GeminiNet.isDropped(e)) throw e
            if (drops == waitsMs.size) throw com.ridetrack.app.transcribe.GeminiUnreachable(false, e)
            kotlinx.coroutines.delay(waitsMs[drops++])
            if (!com.ridetrack.app.transcribe.GeminiNet.awaitOnline(offlineMs)) throw com.ridetrack.app.transcribe.GeminiUnreachable(false, e)
            com.ridetrack.app.transcribe.GeminiNet.drops.incrementAndGet()
        }
    }
}

/** Added to the prompt after a RECITATION refusal: the rider's singing as a marker, never the lyrics. */
internal const val SINGING_RULE = "When someone sings a song, never write its lyrics: write that part as one line, \"♪ singing\", with its start and end. Write everything spoken as usual."

/** How long to give a request that sends [bytes] of sound or pictures: a minute, plus time to upload them slowly (about 24 kB/s, weak mobile data), up to 5 minutes. */
internal fun timeoutFor(bytes: Long, base: Long = REQUEST_TIMEOUT_MS): Long =
    (base + bytes * 4 / 3 / 24).coerceAtMost(MAX_TIMEOUT_MS)

/** Gemini's side is briefly overloaded or failed (HTTP 500/503): worth one more try a few seconds later. */
internal fun isServerHiccup(e: Throwable): Boolean {
    val t = generateSequence(e) { it.cause }.take(4).joinToString(" ") { it.message.orEmpty() }
    return Regex("\\b(500|502|503|504)\\b|overloaded|UNAVAILABLE|INTERNAL|try again later", RegexOption.IGNORE_CASE).containsMatchIn(t)
}

/** After a cut-off request: 2, 5, 10, 20 and 30 s, each followed by waiting for the internet. */
private val DROP_WAITS_MS = listOf(2_000L, 5_000L, 10_000L, 20_000L, 30_000L)

/** How long to wait for the internet to come back before giving up on a request. */
private const val OFFLINE_WAIT_MS = 3 * 60_000L

private const val MAX_TIMEOUT_MS = 5 * 60_000L

private const val REQUEST_TIMEOUT_MS = 60_000L

/**
 * How Gemini writes what riders say, the same for transcripts and captions: in the language they
 * spoke, never translated. Hindi and Hinglish stay in English letters, as riders text them.
 */
object SpeechLanguage {
    const val RULE = "Write what the rider says in the language they speak, exactly as spoken, without translating. " +
        "Use the script that language is normally typed in on a phone, except Hindi: Hindi, and Hindi mixed with English (Hinglish), " +
        "is always written in English letters the way people text it (for example \"bhai ye road mast hai\"), never in Devanagari."
}

/** Prompts, and reading Gemini's replies (pure, unit-tested). */
object StudioText {
    val CAPTIONS_PROMPT = """
        This is the sound of a motorcycle helmet camera. Transcribe what the rider says, as timed caption lines.
        ${SpeechLanguage.RULE}
        Ignore wind, engine, horn and traffic noise. Split speech into short lines of at most 8 words, at natural pauses.
        Also write the rider's reactions and drawn-out sounds as they sound ("Tooooo", "Aaaahh", "Fhit!", "Nooo"), each as its own line.
        When a line isn't in English, add "en": what it means in short, natural English (for subtitles); leave "en" out for English lines and sounds.
        Add "key": the one word of the line that matters most (a number, a strong word), exactly as written in "text"; leave it out when no word stands out.
        Reply with JSON only: {"lines":[{"start":1.2,"end":3.4,"text":"...","en":"...","key":"..."}]} with start and end in seconds from the
        beginning of the recording. If there is no clear speech, reply {"lines":[]}.
    """.trimIndent()

    fun batchPrompt(n: Int): String = """
        These are $n clips of sound from a motorcycle helmet camera, labelled Clip 1 to Clip $n. For EACH clip, transcribe
        what the rider says as timed caption lines, with start and end in seconds from the beginning of THAT clip.
        ${SpeechLanguage.RULE}
        Ignore wind, engine, horn and traffic noise. Split speech into short lines of at most 8 words, at natural pauses.
        Also write the rider's reactions and drawn-out sounds as they sound ("Tooooo", "Aaaahh", "Fhit!", "Nooo"), each as its own line.
        When a line isn't in English, add "en": what it means in short, natural English (for subtitles); leave "en" out for English lines and sounds.
        Add "key": the one word of the line that matters most (a number, a strong word), exactly as written in "text"; leave it out when no word stands out.
        Also list the sounds you clearly hear in each clip, only from: ${StudioText.SOUNDS.joinToString(", ")} (leave out the constant wind and engine).
        Reply with JSON only: {"clips":[{"clip":1,"lines":[{"start":1.2,"end":3.4,"text":"...","en":"...","key":"..."}],"sounds":["laugh"]}]} with one entry per clip;
        a clip with no clear speech has "lines":[], and one with none of those sounds has "sounds":[].
    """.trimIndent()

    /** English for Hinglish caption lines that have none yet (clips read before subtitles), in one text request. */
    fun englishPrompt(lines: List<String>): String = buildString {
        appendLine("These are caption lines a motorcycle rider said, in their own language (Hindi is written in English letters).")
        appendLine("For each line, write what it means in short, natural English, for subtitles. A line already in English, or a sound (\"Aaaah\", \"Tooooo\"), gets \"\".")
        lines.forEachIndexed { i, l -> appendLine("${i + 1}. ${l.replace("\n", " ")}") }
        append("Reply with JSON only: {\"en\":[\"...\"]} with exactly ${lines.size} entries, in the same order.")
    }

    /** The English lines from [reply], by position ("" or missing = none); null when unreadable. */
    fun parseEnglish(reply: String, n: Int): List<String?>? = runCatching {
        val a = JSONObject(jsonPart(reply)).getJSONArray("en")
        (0 until n).map { i -> a.optString(i).trim().takeIf { it.isNotEmpty() && it != "null" } }
    }.getOrNull()

    /** The sounds Gemini may name in a clip (MomentKeywords turns them into keywords). */
    val SOUNDS = listOf("scream", "shout", "laugh", "sneeze", "cough", "singing", "whistle", "horn", "siren", "rain", "dog")

    /** Each clip's sounds from a batch reply (only names in [SOUNDS]); empty where none or missing. */
    fun parseSounds(reply: String, n: Int): List<List<String>> {
        val out = MutableList(n) { emptyList<String>() }
        runCatching {
            val arr = JSONObject(jsonPart(reply)).optJSONArray("clips") ?: return out
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val k = (o.optInt("clip", i + 1) - 1).takeIf { it in 0 until n } ?: continue
                val a = o.optJSONArray("sounds") ?: continue
                out[k] = (0 until a.length()).map { a.optString(it).trim().lowercase() }.filter { it in SOUNDS }.distinct()
            }
        }
        return out
    }

    /** Each clip's lines from a batch reply, by position; null where the clip is missing. */
    fun parseBatch(reply: String, n: Int): List<List<CaptionLine>?> {
        val out = MutableList<List<CaptionLine>?>(n) { null }
        runCatching {
            val arr = JSONObject(jsonPart(reply)).optJSONArray("clips") ?: return out
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val k = (o.optInt("clip", i + 1) - 1).takeIf { it in 0 until n } ?: continue
                out[k] = parseLines(o.toString())
            }
        }
        return out
    }

    fun directorPrompt(rideName: String, stats: String, bits: List<Bit>): String = buildString {
        appendLine("You are editing a 30–60 second Instagram Reel of a motorcycle ride: \"$rideName\" ($stats).")
        appendLine("These are the usable moments, in ride order. Each has an id, the time, the speed, and what the rider said (may be empty):")
        bits.forEach { b ->
            val said = b.lines.joinToString(" ") { it.text }.replace("\"", "'")
            appendLine("- id ${b.id} · ${Units.kmhText(b.speedKmh)} · ${(b.outMs - b.inMs) / 1000} s · \"$said\"")
        }
        appendLine("Instagram rewards Reels that hold viewers in the first 3 seconds, are watched to the end, and get sent to friends.")
        appendLine("Score every moment 0–10 for how well it would hold a viewer (funny, energetic, relatable or a good line scores high; a blooper is great).")
        appendLine("Pick the best opening moment (the hook). Write a hook line for the first frame: max 6 words, readable with the sound off,")
        appendLine("in the rider's language (Hinglish in English letters is fine), a tease or a question, not a summary.")
        appendLine("Find up to 3 stories: each is ONE idea (a running joke, a problem, a feeling) told by 2–6 of the moments, in ride order.")
        appendLine("If the rider says a sign-off or closing line, give its id as the ending.")
        appendLine("Give the Reel a short title (max 4 words) and write a short post caption")
        appendLine("(1–2 lines in the rider's voice, Hinglish in English letters is fine, then 3–5 hashtags). At most one emoji.")
        append("Reply with JSON only: {\"title\":\"...\",\"caption\":\"...\",\"hook\":\"id\",\"hookLine\":\"...\",\"ending\":\"id or empty\",")
        append("\"stories\":[{\"name\":\"the hydration debate\",\"ids\":[\"id\"]}],\"scores\":{\"id\":7}}")
    }

    /** Timed lines from Gemini's reply (ms), or null if it isn't the expected JSON. */
    fun parseLines(reply: String): List<CaptionLine>? = runCatching {
        val arr = JSONObject(jsonPart(reply)).optJSONArray("lines") ?: JSONArray()
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val text = o.optString("text").trim().trim('"')
            val a = seconds(o.opt("start"))
            val b = seconds(o.opt("end"))
            val en = o.optString("en").trim().trim('"').takeIf { it.isNotEmpty() && it != "null" && !it.equals(text, ignoreCase = true) }
            // The key word must be one of the line's words.
            val key = o.optString("key").trim().trim('"').takeIf { k -> k.isNotEmpty() && k != "null" && text.split(Regex("\\s+")).any { it.trim(',', '.', '!', '?').equals(k.trim(',', '.', '!', '?'), ignoreCase = true) } }
            if (text.isEmpty() || a == null || b == null || b <= a) null else CaptionLine((a * 1000).roundToLong(), (b * 1000).roundToLong(), text, en, key)
        }.sortedBy { it.startMs }
    }.getOrNull()

    fun parseDirection(reply: String, ids: Set<String>): Direction? = runCatching {
        val o = JSONObject(jsonPart(reply))
        val scores = o.optJSONObject("scores")
        val punch = HashMap<String, Float>()
        scores?.keys()?.forEach { k -> if (k in ids) punch[k] = scores.optDouble(k, Double.NaN).toFloat().takeIf { !it.isNaN() }?.coerceIn(0f, 10f) ?: return@forEach }
        val stories = o.optJSONArray("stories")?.let { arr ->
            (0 until arr.length()).mapNotNull { i ->
                val st = arr.optJSONObject(i) ?: return@mapNotNull null
                val sid = st.optJSONArray("ids")?.let { a -> (0 until a.length()).map { a.optString(it) }.filter { it in ids } }.orEmpty()
                val name = st.optString("name").trim()
                if (sid.size < 2 || name.isEmpty()) null else Story(name.take(60), sid)
            }
        }.orEmpty().take(3)
        Direction(
            title = o.optString("title").trim().takeIf { it.isNotEmpty() }?.take(40),
            postCaption = o.optString("caption").trim().takeIf { it.isNotEmpty() },
            hookId = o.optString("hook").trim().takeIf { it in ids },
            punch = punch,
            hookLine = o.optString("hookLine").trim().trim('"').takeIf { it.isNotEmpty() }?.split(Regex("\\s+"))?.take(8)?.joinToString(" "),
            endingId = o.optString("ending").trim().takeIf { it in ids },
            stories = stories,
        )
    }.getOrNull()

    fun coachPrompt(summary: String): String = buildString {
        appendLine("You are a social media manager for a motorcycle rider who posts Instagram Reels (motovlogs, in their own language).")
        appendLine("Here is the Reel the app just made from their ride:")
        appendLine(summary)
        appendLine("What wins on Reels: a hook in the first 3 seconds; text on screen (most watch muted); one idea per Reel; finishing and")
        appendLine("rewatching (short, looping endings); moments people send to friends (funny, relatable); variety of shots every 2–3 s; raw and real.")
        appendLine("Give 3 to 5 short, specific tips (max 25 words each) on what would have made THIS Reel better or what to film on the next ride.")
        appendLine("Be concrete and friendly; quote their words when useful. Mark tips about filming on the next ride with nextRide true.")
        appendLine("When a tip can be done in the app now, set action to one of: title_on_hook, shorter, voice_over, other_rides, story; else none.")
        append("Reply with JSON only: {\"tips\":[{\"text\":\"...\",\"action\":\"none\",\"nextRide\":false}]}")
    }

    fun parseTips(reply: String): List<Tip> = runCatching {
        val arr = JSONObject(jsonPart(reply)).optJSONArray("tips") ?: JSONArray()
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val text = o.optString("text").trim()
            if (text.isEmpty()) return@mapNotNull null
            val action = when (o.optString("action").trim().lowercase()) {
                "title_on_hook" -> TipAction.TITLE_ON_HOOK
                "shorter" -> TipAction.SHORTER
                "voice_over" -> TipAction.VOICE_OVER
                "other_rides" -> TipAction.OTHER_RIDES
                "story" -> TipAction.STORY
                else -> null
            }
            Tip(text.take(200), action, o.optBoolean("nextRide", false))
        }.take(5)
    }.getOrDefault(emptyList())

    /** "12.5", 12.5 or "0:12.5" → seconds. */
    private fun seconds(v: Any?): Double? = when (v) {
        is Number -> v.toDouble()
        is String -> v.trim().let { s ->
            if (':' in s) s.split(':').fold(0.0) { acc, p -> acc * 60 + (p.toDoubleOrNull() ?: return null) } else s.toDoubleOrNull()
        }
        else -> null
    }

    /** The JSON object inside a reply that may be wrapped in ``` fences. */
    private fun jsonPart(reply: String): String {
        val a = reply.indexOf('{')
        val b = reply.lastIndexOf('}')
        return if (a >= 0 && b > a) reply.substring(a, b + 1) else reply
    }

    // ---- saved captions --------------------------------------------------------------------

    /** Captions saved next to the clip; a saved empty list means "no speech", so it isn't asked again. */
    fun linesFile(clip: File) = File(clip.parentFile, "${clip.name}.lines.json")

    fun save(clip: File, lines: List<CaptionLine>) {
        val arr = JSONArray()
        lines.forEach { l -> arr.put(JSONObject().put("start", l.startMs / 1000.0).put("end", l.endMs / 1000.0).put("text", l.text).apply { l.en?.let { put("en", it) }; l.key?.let { put("key", it) } }) }
        linesFile(clip).writeText(JSONObject().put("lines", arr).toString())
    }

    fun load(clip: File): List<CaptionLine>? = linesFile(clip).takeIf { it.isFile }?.let { parseLines(it.readText()) }
}

/** The models to try, in order: the one that worked last ([preferred], main list only) first, then [models]. */
internal fun modelOrder(models: List<String>, preferred: String?): List<String> = (listOfNotNull(preferred?.takeIf { it in models }) + models).distinct()

/** Transcription: Flash-Lite first (cheap), then the full models. */
val HEAR_MODELS: List<String> = FirebaseTranscriber.LITE + FirebaseTranscriber.MODELS

/** A clip whose timings didn't fit the rider's voice: asked again with the full Flash models only. */
val FULL_FLASH: List<String> = FirebaseTranscriber.MODELS.filter { "lite" !in it }

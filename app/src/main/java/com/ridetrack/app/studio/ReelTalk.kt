package com.ridetrack.app.studio

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One line of a Reel's (or an idea's) chat. Keppo's replies carry what changed: a version to go back to. */
data class TalkLine(val mine: Boolean, val text: String, val at: Long, val change: String? = null)

/**
 * A chat kept on the phone, so it's there the next time the page opens: a Reel's lives in its
 * folder (copied with it), an idea's under files/studio-idea-chat/ (and shown above its Reel's
 * once it's made). Pure apart from [load] and [save].
 */
object ChatLog {
    const val FILE = "chat.json"
    private const val MAX = 200

    fun ideaFile(filesDir: File, rideId: String, title: String) = File(File(filesDir, "studio-idea-chat"), "$rideId-${key(title)}.json")

    fun key(title: String): String =
        title.lowercase().filter { it.isLetterOrDigit() }.take(32) + "-" + Integer.toHexString(title.hashCode())

    fun write(lines: List<TalkLine>): String = JSONArray().apply {
        lines.takeLast(MAX).forEach { l ->
            put(JSONObject().put("mine", l.mine).put("text", l.text).put("at", l.at).apply { l.change?.let { put("change", it) } })
        }
    }.toString()

    fun read(text: String): List<TalkLine> = runCatching {
        val a = JSONArray(text)
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            TalkLine(o.optBoolean("mine"), o.optString("text"), o.optLong("at"), o.optString("change").takeIf { o.has("change") && it.isNotEmpty() })
        }
    }.getOrDefault(emptyList())

    fun load(file: File): List<TalkLine> = if (file.isFile) read(runCatching { file.readText() }.getOrDefault("")) else emptyList()

    fun save(file: File, lines: List<TalkLine>) {
        runCatching { file.parentFile?.mkdirs(); file.writeAtomically(write(lines)) }
    }
}

/**
 * Shot times the rider set by hand (in the editor, or on the chat page's shot cards) stay where
 * they put them: Studio doesn't widen or snap them, and a change asked in the chat keeps them.
 * Pure, unit-tested.
 */
object HandTrims {
    const val HAND = "hand"
    private const val SAME_MS = 100L

    fun of(script: Script?): List<ScriptShot> = script?.sections.orEmpty().flatMap { it.shots }.filter { HAND in it.locked }

    /** For Gemini: which shots to leave as they are. Empty when there are none. */
    fun note(mine: List<ScriptShot>, keys: Map<String, String>): String =
        if (mine.isEmpty()) "" else " Keep these shots exactly as they are (the rider trimmed them by hand): " +
            mine.joinToString("; ") { "clip ${keys[it.clip] ?: it.clip} from ${secs(it.inMs)} s to ${secs(it.outMs)} s" } + "."

    private fun secs(ms: Long) = "%.1f".format(java.util.Locale.US, ms / 1000.0)

    /**
     * [sc] (Gemini's rewrite) with the hand trims put back: a shot on the same clip that overlaps
     * one takes its times and its lock. How many were kept.
     */
    fun keep(sc: Script, mine: List<ScriptShot>): Pair<Script, Int> {
        if (mine.isEmpty()) return sc to 0
        val left = mine.toMutableList()
        val out = sc.copy(sections = sc.sections.map { sec ->
            sec.copy(shots = sec.shots.map { sh ->
                val m = left.firstOrNull { it.clip == sh.clip && it.inMs < sh.outMs && sh.inMs < it.outMs }
                if (m == null) sh else { left.remove(m); sh.copy(inMs = m.inMs, outMs = m.outMs, locked = sh.locked + HAND) }
            })
        })
        return out to (mine.size - left.size)
    }

    /** Shot [shot] of section [section] starting or ending where the rider said, and locked. */
    fun set(sc: Script, section: Int, shot: Int, inMs: Long? = null, outMs: Long? = null): Script =
        sc.copy(sections = sc.sections.mapIndexed { si, sec ->
            if (si != section) sec else sec.copy(shots = sec.shots.mapIndexed { k, sh ->
                if (k != shot) sh else {
                    val a = inMs ?: sh.inMs
                    val b = outMs ?: sh.outMs
                    if (b - a < 300) sh else sh.copy(inMs = a, outMs = b, locked = sh.locked + HAND)
                }
            })
        })

    private fun same(a: ClipSegment, b: ClipSegment) =
        a.bit.momentId == b.bit.momentId && kotlin.math.abs(a.inMs - b.inMs) <= SAME_MS && kotlin.math.abs(a.durMs - b.durMs) <= SAME_MS

    /**
     * After the editor: the script as the Reel now is, with the clips the rider changed by hand
     * locked (and the earlier hand trims still locked). [script] as it was when nothing was cut.
     */
    fun afterEdit(script: Script?, before: StudioPlan?, after: StudioPlan, title: String): Script? {
        if (before == null) return script
        val changed = after.clips.filter { c -> before.clips.none { same(c, it) } }
        if (changed.isEmpty() && after.clips.size == before.clips.size) return script
        val earlier = of(script)
        val flat = ScriptEdits.fromPlan(after, title)
        val sections = flat.sections.map { sec ->
            sec.copy(shots = sec.shots.map { sh ->
                val mine = changed.any { it.bit.momentId == sh.clip && it.inMs == sh.inMs && it.inMs + it.durMs == sh.outMs } ||
                    earlier.any { it.clip == sh.clip && kotlin.math.abs(it.inMs - sh.inMs) <= SAME_MS && kotlin.math.abs(it.outMs - sh.outMs) <= SAME_MS }
                if (mine) sh.copy(locked = sh.locked + HAND) else sh
            })
        }
        return script?.copy(sections = sections) ?: flat.copy(sections = sections)
    }
}

/**
 * When each word of a caption line starts: the line's time shared out by the words' lengths, then
 * moved onto a real pause in the sound when one is close. Close enough to cut on. Pure, unit-tested.
 */
object WordTimes {
    private const val SNAP_MS = 250L

    data class Word(val text: String, val startMs: Long, val endMs: Long)

    fun of(line: CaptionLine, pauses: List<Long> = emptyList()): List<Word> {
        val words = line.text.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return emptyList()
        val weights = words.map { it.length + 1 }
        val total = weights.sum().toDouble()
        val span = (line.endMs - line.startMs).coerceAtLeast(1)
        var acc = 0
        val starts = words.indices.map { i ->
            val t = line.startMs + (span * acc / total).toLong()
            acc += weights[i]
            if (i == 0) line.startMs else pauses.filter { kotlin.math.abs(it - t) <= SNAP_MS }.minByOrNull { kotlin.math.abs(it - t) } ?: t
        }
        val sorted = starts.runningReduce { prev, t -> maxOf(prev, t) }
        return words.indices.map { i -> Word(words[i], sorted[i], if (i + 1 < words.size) sorted[i + 1] else line.endMs) }
    }
}

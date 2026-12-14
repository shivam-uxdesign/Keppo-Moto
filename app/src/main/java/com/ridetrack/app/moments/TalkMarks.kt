package com.ridetrack.app.moments

import java.io.File

/**
 * Where the rider says they were talking (or singing, or laughing) in a clip, marked by hand in
 * the moment viewer: tap at the start, tap again at the end. Kept next to the clip as
 * `<clip>.talk.csv` (one "startMs,endMs" a line, from the clip's first frame) and sent in the
 * ride export, so the voice check can be scored against what really happened. Pure, apart from
 * [read] and [write].
 */
object TalkMarks {
    data class Span(val startMs: Long, val endMs: Long) {
        val lengthMs: Long get() = endMs - startMs
    }

    /** The marks file of a clip. */
    fun file(clip: File): File = File(clip.parentFile, clip.nameWithoutExtension.removeSuffix(".dual") + ".talk.csv")

    fun parse(text: String): List<Span> = text.lineSequence().mapNotNull { line ->
        val p = line.split(',')
        val s = p.getOrNull(0)?.trim()?.toLongOrNull()
        val e = p.getOrNull(1)?.trim()?.toLongOrNull()
        if (s == null || e == null || e <= s || s < 0) null else Span(s, e)
    }.toList().let(::tidy)

    fun format(spans: List<Span>): String = spans.joinToString("") { "${it.startMs},${it.endMs}\n" }

    /** Adds a span (either order of its ends), joining any it overlaps or touches. A span under 100 ms is dropped. */
    fun add(spans: List<Span>, a: Long, b: Long): List<Span> {
        val s = minOf(a, b).coerceAtLeast(0)
        val e = maxOf(a, b)
        if (e - s < MIN_MS) return tidy(spans)
        return tidy(spans + Span(s, e))
    }

    fun remove(spans: List<Span>, span: Span): List<Span> = spans - span

    /** Sorted, with overlapping or touching spans joined. */
    fun tidy(spans: List<Span>): List<Span> {
        val out = ArrayList<Span>()
        spans.sortedBy { it.startMs }.forEach { sp ->
            val last = out.lastOrNull()
            if (last != null && sp.startMs <= last.endMs) out[out.lastIndex] = Span(last.startMs, maxOf(last.endMs, sp.endMs)) else out += sp
        }
        return out
    }

    /** The talking marked, all told (ms). */
    fun total(spans: List<Span>): Long = spans.sumOf { it.lengthMs }

    fun read(clip: File): List<Span> = runCatching { file(clip).takeIf { it.isFile }?.readText()?.let(::parse) }.getOrNull().orEmpty()

    fun write(clip: File, spans: List<Span>) {
        val f = file(clip)
        if (spans.isEmpty()) f.delete() else f.writeText(format(spans))
    }

    private const val MIN_MS = 100L
}

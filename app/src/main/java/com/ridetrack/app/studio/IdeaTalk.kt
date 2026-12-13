package com.ridetrack.app.studio

import com.ridetrack.app.AppContainer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** One shot as its card shows it: the clip, its frame, the words around it, and whether it's yours. */
data class ShotCard(
    val section: Int,
    val shot: Int,
    val clip: String,
    val file: File?,
    val inMs: Long,
    val outMs: Long,
    /** What's said in and around the shot (3 s either side), word by word. */
    val words: List<WordTimes.Word>,
    /** Trimmed by hand: Studio leaves it where it is. */
    val hand: Boolean,
    /** Where it starts in the Reel (or the idea), to play from. */
    val atMs: Long,
) {
    val durMs: Long get() = outMs - inMs
}

object ShotCards {
    private const val AROUND_MS = 3_000L

    /**
     * The script's shots as cards. [plan] (a made Reel) gives where each plays; without it, shots
     * follow each other. Pure, unit-tested.
     */
    fun of(script: Script, footage: List<Footage>, files: Map<String, File>, plan: StudioPlan? = null): List<ShotCard> {
        val byId = footage.associateBy { it.momentId }
        val starts = plan?.let { p ->
            var t = 0L
            p.segments.map { seg -> (seg to t).also { t += seg.durMs } }.mapNotNull { (seg, at) -> (seg as? ClipSegment)?.let { it to at } }
        }
        var running = 0L
        return script.sections.flatMapIndexed { si, sec ->
            sec.shots.mapIndexedNotNull { k, sh ->
                if (sh.clip.isEmpty()) return@mapIndexedNotNull null
                val f = byId[sh.clip]
                val words = f?.lines.orEmpty()
                    .filter { it.endMs > sh.inMs - AROUND_MS && it.startMs < sh.outMs + AROUND_MS }
                    .flatMap { WordTimes.of(it, f?.pauses.orEmpty()) }
                val at = starts?.firstOrNull { (c, _) -> c.bit.momentId == sh.clip && c.inMs < sh.outMs && sh.inMs < c.inMs + c.durMs }?.second ?: running
                running = at + sh.durMs
                ShotCard(si, k, sh.clip, files[sh.clip], sh.inMs, sh.outMs, words, HandTrims.HAND in sh.locked, at)
            }
        }
    }
}

/**
 * An idea (one of Studio's scripts for a ride, not made yet) talked through before it's made:
 * Gemini changes it as asked, each version kept in its chat; Make this reel makes the latest.
 */
object IdeaTalk {
    private fun scriptFile(c: AppContainer, rideId: String, title: String) =
        File(ChatLog.ideaFile(c.appContext.filesDir, rideId, title).path.removeSuffix(".json") + ".script.json")

    /** The idea as it is now: its latest version from the chat, else Studio's. */
    suspend fun current(c: AppContainer, engine: StudioEngine, rideId: String, title: String): Script? = withContext(Dispatchers.IO) {
        val f = scriptFile(c, rideId, title)
        val mine = if (f.isFile) runCatching { ScriptJson.read(org.json.JSONObject(f.readText())) }.getOrNull() else null
        mine ?: engine.loadPlan()?.firstOrNull { it.title == title }
    }

    private suspend fun keep(c: AppContainer, rideId: String, title: String, sc: Script) = withContext(Dispatchers.IO) {
        runCatching { scriptFile(c, rideId, title).apply { parentFile?.mkdirs() }.writeAtomically(ScriptJson.write(sc).toString()) }
    }

    /** Clip files by moment id, for the cards' frames. */
    fun files(engine: StudioEngine): Map<String, File> = engine.clips.associate { it.id to it.file }

    data class Changed(val script: Script?, val reply: String)

    /** The idea changed as [note] asks (Gemini), hand trims kept, its title kept (so it stays this idea). */
    suspend fun change(c: AppContainer, engine: StudioEngine, rideId: String, title: String, sc: Script, note: String): Changed {
        if (!c.transcripts.available) return Changed(null, "Changing an idea needs Gemini, which isn't in this build.")
        val fs = engine.footage()
        val keys = ScriptWriter.keys(fs)
        val mine = HandTrims.of(sc)
        val got = try {
            engine.gemini().scripts(ScriptWriter.revisePrompt(engine.card?.title ?: title, fs, null, sc, note + HandTrims.note(mine, keys), keys), fs).firstOrNull()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            c.errors.record("Studio idea chat", "Gemini couldn't change the idea", e)
            return Changed(null, if (com.ridetrack.app.transcribe.GeminiNet.isUnreachable(e)) com.ridetrack.app.transcribe.GeminiNet.message(e) else "Gemini couldn't change it now. Try again, or say it another way.")
        } ?: return Changed(null, "Gemini couldn't change it. Try saying it another way.")
        val (kept, n) = HandTrims.keep(got.copy(title = title), mine)
        keep(c, rideId, title, kept)
        val secs = (kept.sections.sumOf { s -> s.shots.sumOf { it.durMs } } / 1000).toInt()
        return Changed(kept, listOfNotNull("Changed", "${kept.sections.sumOf { it.shots.size }} shots · ${secs} s", n.takeIf { it > 0 }?.let { if (it == 1) "your hand trim stays" else "your $it hand trims stay" }).joinToString(" · "))
    }

    /** A shot of the idea starting or ending where the rider tapped, locked there. */
    suspend fun trim(c: AppContainer, rideId: String, title: String, sc: Script, section: Int, shot: Int, inMs: Long?, outMs: Long?): Script? {
        val next = HandTrims.set(sc, section, shot, inMs, outMs)
        if (next == sc) return null
        keep(c, rideId, title, next)
        return next
    }

    /** Makes the idea as it is now, in the background. A line to show. */
    suspend fun make(c: AppContainer, engine: StudioEngine, sc: Script): String {
        val s = StudioState(
            title = engine.card?.title.orEmpty(), options = c.studio.options,
            musicUri = c.studio.music?.first?.let(android.net.Uri::parse), musicName = c.studio.music?.second,
        )
        val pc = engine.pieces(listOf(sc)).firstOrNull() ?: return "It doesn't fit the clips any more"
        val job = engine.job(pc, s) ?: return "Couldn't make it"
        c.reelMaker.enqueue(listOf(job), service = true)
        return "Making it: it'll be in the ride's Reels, with this chat"
    }
}

package com.ridetrack.app.studio

import com.ridetrack.app.AppContainer
import kotlinx.coroutines.CancellationException

/**
 * "Change it": a Reel changed by what the rider asks, in words. The look, what's on the video and
 * the sound are understood on the phone and done at once; whatever else they ask (the cut, the
 * story, its length) goes to Gemini, which rewrites the Reel's script. Then the Reel is made again,
 * in place; the version before goes into its history (as data) to go back to.
 */
object ReelChange {
    /** One thing the phone understood. */
    sealed class Ask(val said: String) {
        class Style(val style: StudioStyle) : Ask("Style “${style.name}”")
        object NextStyle : Ask("Another style")
        object PlainCuts : Ask("Plain cuts")
        class Filter(val filter: RideFilter) : Ask(if (filter == RideFilter.NONE) "No filter" else "Filter: ${filter.label}")
        class Captions(val on: Boolean) : Ask(if (on) "Captions on" else "No captions")
        class Subtitles(val lang: String) : Ask("Captions in $lang")
        class Speed(val show: SpeedShow) : Ask(if (show == SpeedShow.OFF) "No speed" else "Speed: ${show.label}")
        class Redline(val on: Boolean) : Ask(if (on) "Redline light" else "No redline light")
        class Lean(val on: Boolean) : Ask(if (on) "Lean" else "No lean")
        class Stats(val on: Boolean) : Ask(if (on) "Stats card" else "No stats card")
        class TitleCard(val on: Boolean) : Ask(if (on) "Title card" else "No title card")
        class Map(val on: Boolean) : Ask(if (on) "Map" else "No map")
        class Mark(val on: Boolean) : Ask(if (on) "Keppo mark" else "No Keppo mark")
        class Music(val on: Boolean) : Ask(if (on) "Music back" else "No music")
        object EngineOnly : Ask("Only the engine")
        class Louder(val track: TrackKind, val by: Float) : Ask("${if (track == TrackKind.MUSIC) "Music" else "Voice"} ${if (by > 1f) "louder" else "quieter"}")
        object PostText : Ask("New caption and hashtags")
        object OtherIdeas : Ask("Other ideas")
    }

    /** What was asked: what the phone does itself, and the rest (for Gemini; blank when nothing's left). */
    data class Understood(val asks: List<Ask>, val rest: String)

    /**
     * Splits [text] into its parts ("one clip, no cuts and make it Speedtrap") and understands
     * what it can ([styles] by name). Pure, unit-tested.
     */
    fun understand(text: String, styles: List<StudioStyle>): Understood {
        val parts = text.split(Regex(",|;|\\.(?=\\s|$)|\\band\\b|\\bthen\\b|\\balso\\b", RegexOption.IGNORE_CASE)).map { it.trim() }.filter { it.isNotEmpty() }
        val asks = ArrayList<Ask>()
        val rest = ArrayList<String>()
        for (part in parts) {
            val a = one(part.lowercase().replace(Regex("\\s+"), " ").trim().removePrefix("please ").removeSuffix(" please"), styles)
            if (a != null) asks += a else rest += part
        }
        return Understood(asks, rest.joinToString(", "))
    }

    private fun one(p: String, styles: List<StudioStyle>): Ask? {
        fun has(vararg w: String) = w.any { Regex("\\b${Regex.escape(it)}\\b").containsMatchIn(p) }
        val no = has("no", "remove", "hide", "without", "off", "drop", "lose", "take out", "mute")
        // A style by name: "make it Speedtrap", "in my Night neon style", "Speedtrap".
        // Only when it's plainly about a style ("clean up my voice" isn't the Clean style).
        val aboutStyle = has("style", "look") || listOf("make it ", "in ", "use ", "switch to ", "try ", "change to ").any { p.startsWith(it) }
        styles.sortedByDescending { it.name.length }.firstOrNull { st -> st.name.length > 2 && (p == st.name.lowercase() || (aboutStyle && Regex("\\b${Regex.escape(st.name.lowercase())}\\b").containsMatchIn(p))) }?.let { return Ask.Style(it) }
        return when {
            has("another style", "different style", "other style", "new style", "change the style", "change style") -> Ask.NextStyle
            has("no transitions", "plain cuts", "hard cuts", "no effects between", "simple cuts") -> Ask.PlainCuts
            has("no filter", "remove the filter", "remove filter") -> Ask.Filter(RideFilter.NONE)
            RideFilter.entries.firstOrNull { it != RideFilter.NONE && p.contains(it.label.lowercase()) && has("filter", "look", "colour", "color", it.label.lowercase()) } != null ->
                Ask.Filter(RideFilter.entries.first { it != RideFilter.NONE && p.contains(it.label.lowercase()) })
            has("english") && has("caption", "captions", "subtitle", "subtitles") -> Ask.Subtitles("English")
            has("hindi") && has("caption", "captions", "subtitle", "subtitles") -> Ask.Subtitles("Hindi")
            has("caption", "captions", "subtitles", "subtitle") && !has("instagram", "post", "hashtag", "hashtags") -> Ask.Captions(!no)
            has("redline") -> Ask.Redline(!no)
            has("speed", "speedo", "speedometer", "gauge") -> Ask.Speed(
                when {
                    no -> SpeedShow.OFF
                    has("dash") -> SpeedShow.DASH
                    has("gauge", "dial", "speedometer") -> SpeedShow.GAUGE
                    else -> SpeedShow.BADGE
                },
            )
            has("lean", "lean angle") -> Ask.Lean(!no)
            has("stats", "stats card", "numbers at the end") -> Ask.Stats(!no)
            has("title card", "opening card", "intro card") -> Ask.TitleCard(!no)
            has("map", "route") && !has("music") -> Ask.Map(!no)
            has("keppo mark", "watermark", "keppo logo", "made with keppo", "the mark") -> Ask.Mark(!no)
            has("only the engine", "engine only", "only engine", "just the engine", "just engine") -> Ask.EngineOnly
            has("music", "song") && has("louder", "up", "more") -> Ask.Louder(TrackKind.MUSIC, 1.4f)
            has("music", "song") && has("quieter", "softer", "lower", "down", "less") -> Ask.Louder(TrackKind.MUSIC, 0.6f)
            has("music", "song") -> Ask.Music(!no && !has("without"))
            has("voice", "my talking", "my words") && has("louder", "up", "more", "clearer") -> Ask.Louder(TrackKind.CLIPS, 1.3f)
            has("voice") && has("quieter", "softer", "lower", "down", "less") -> Ask.Louder(TrackKind.CLIPS, 0.75f)
            has("hashtag", "hashtags") || (has("caption") && has("instagram", "post")) || has("post text", "new caption") -> Ask.PostText
            has("other ideas", "another idea", "different idea", "show me ideas", "other reels") -> Ask.OtherIdeas
            else -> null
        }
    }

    /**
     * [plan] and [o] with what the phone does itself (everything but captions in another language,
     * new post text and other ideas, which need Gemini or the screen). Pure, unit-tested.
     */
    fun apply(plan: StudioPlan, o: StudioOptions, asks: List<Ask>, styles: List<StudioStyle>, newId: () -> String): Pair<StudioPlan, StudioOptions> {
        var p = plan
        var opts = o
        for (a in asks) {
            when (a) {
                is Ask.Style -> { p = Styles.apply(p, a.style, newId); opts = Styles.options(opts, a.style) }
                Ask.NextStyle -> {
                    val list = styles.sortedByDescending { it.favourite }
                    if (list.isNotEmpty()) {
                        val at = list.indexOfFirst { it.id == opts.styleId || (opts.styleId == null && it.builtIn && it.base == opts.vibe) }
                        val st = list[(at + 1).mod(list.size)]
                        p = Styles.apply(p, st, newId); opts = Styles.options(opts, st)
                    }
                }
                Ask.PlainCuts -> p = ClipTools.transitionAll(p, Transition(TransitionKind.CUT))
                is Ask.Filter -> opts = opts.copy(filter = a.filter)
                is Ask.Captions -> opts = opts.copy(captions = a.on)
                is Ask.Speed, is Ask.Redline, is Ask.Lean, is Ask.Stats, is Ask.TitleCard, is Ask.Map, is Ask.Mark -> {
                    val now = Overlays.of(p, opts)
                    val want = when (a) {
                        is Ask.Speed -> now.copy(speed = a.show)
                        is Ask.Redline -> now.copy(redline = a.on)
                        is Ask.Lean -> now.copy(lean = a.on)
                        is Ask.Stats -> now.copy(stats = a.on)
                        is Ask.TitleCard -> now.copy(title = a.on)
                        is Ask.Map -> now.copy(map = a.on)
                        is Ask.Mark -> now.copy(mark = a.on)
                        else -> now
                    }
                    val (pp, oo) = Overlays.apply(p, opts, want, newId)
                    p = pp; opts = oo
                }
                is Ask.Music -> p = p.copy(mix = p.mix.copy(muted = if (a.on) p.mix.muted - TrackKind.MUSIC else p.mix.muted + TrackKind.MUSIC))
                Ask.EngineOnly -> p = p.copy(
                    mix = if (p.audio.any { it.kind == TrackKind.ENGINE }) p.mix.copy(solo = TrackKind.ENGINE)
                    else p.mix.copy(muted = p.mix.muted + TrackKind.MUSIC + TrackKind.VOICE_OVER, duck = false),
                )
                is Ask.Louder -> p = p.copy(mix = p.mix.copy(volumes = p.mix.volumes + (a.track to (p.mix.volume(a.track) * a.by).coerceIn(0.1f, 1.5f))))
                is Ask.Subtitles, Ask.PostText, Ask.OtherIdeas -> Unit
            }
        }
        return p to opts
    }

    /** What happened, for the reply and the history. */
    data class Result(val reply: String, val reelId: String?, val showIdeas: Boolean = false, val change: String? = null)

    /**
     * Changes Reel [reelId] as [text] asks and makes it again in the background. A posted Reel is
     * duplicated first (what's on Instagram stays as it was). [onStep] hears what's happening.
     */
    suspend fun run(c: AppContainer, reelId: String, text: String, onStep: (String) -> Unit = {}): Result {
        val ask = text.trim()
        var p = c.reels.get(reelId) ?: return Result("That Reel isn't here any more", null)
        val styles = c.styles.styles.value
        val u = understand(ask, styles)
        var copied = false
        if (p.posted) {
            p = c.reels.duplicate(p.id) ?: return Result("Couldn't copy it to change", null)
            copied = true
        }
        var n = 0
        val newId = { "ch${System.currentTimeMillis() % 100_000}-${n++}" }
        var (plan, opts) = apply(p.plan, p.options, u.asks, styles, newId)
        var script = p.script
        var caption = p.postCaption
        val notes = ArrayList<String>()
        val gemini = c.transcripts.available
        // The cut, the story, the length: Gemini rewrites the script; the look, graphics and sound stay as set.
        if (u.rest.isNotBlank()) {
            if (!gemini) return Result("Changing the cut needs Gemini, which isn't in this build. The look, graphics and sound can still be changed.", p.id)
            onStep("Gemini is changing it: “${u.rest.take(40)}”")
            val engine = StudioEngine(c, p.rideId ?: PHONE_STUDIO)
            engine.load()?.let { return Result("Couldn't open its clips: $it", p.id) }
            val fs = engine.footage()
            val before = script ?: ScriptEdits.fromPlan(plan, p.title)
            val keys = ScriptWriter.keys(fs)
            val mine = HandTrims.of(before)
            val got = try {
                engine.gemini().scripts(ScriptWriter.revisePrompt(engine.card?.title ?: p.title, fs, null, before, u.rest + HandTrims.note(mine, keys), keys), fs).firstOrNull()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                c.errors.record("Studio change", "Gemini couldn't change the Reel", e)
                return Result(if (com.ridetrack.app.transcribe.GeminiNet.isUnreachable(e)) com.ridetrack.app.transcribe.GeminiNet.message(e) else "Gemini couldn't change it now. Try again, or say it another way.", p.id)
            } ?: return Result("Gemini couldn't change it. Try saying it another way.", p.id)
            val (sc, kept) = HandTrims.keep(got, mine)
            if (kept > 0) notes += "your ${if (kept == 1) "hand trim stays" else "$kept hand trims stay"}"
            plan = cutInLook(c, engine, sc, fs, plan, opts, newId) ?: return Result("That didn't fit this Reel's clips. Try saying it another way.", p.id)
            script = sc
        }
        // Captions in another language: Gemini translates every line.
        u.asks.filterIsInstance<Ask.Subtitles>().lastOrNull()?.let { s ->
            if (!gemini) { notes += "translating needs Gemini"; return@let }
            onStep("Translating to ${s.lang}…")
            val lines = Posting.captionTexts(plan)
            val out = runCatching { engineFree(c).translate(lines, s.lang) }.onFailure { e -> if (e is CancellationException) throw e; c.errors.record("Studio change", "Gemini couldn't translate the captions", e) }.getOrNull()
            if (out != null) plan = Posting.withCaptions(plan, out) else notes += "the translation didn't come back"
        }
        if (Ask.PostText in u.asks) {
            if (!gemini) notes += "new post text needs Gemini" else {
                onStep("Writing the caption…")
                runCatching { engineFree(c).postTexts(p.title, listOfNotNull(script?.title, p.hookLine.takeIf { it.isNotBlank() }).joinToString(". "), "") }
                    .onFailure { e -> if (e is CancellationException) throw e }.getOrNull()?.let { caption = it.instagram }
                    ?: run { notes += "the caption didn't come back" }
            }
        }
        val label = (u.asks.filter { it != Ask.OtherIdeas }.map { it.said } + listOfNotNull(u.rest.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase() })).joinToString(" · ")
        val changed = plan != p.plan || opts != p.options || caption != p.postCaption
        if (!changed) {
            return Result(if (Ask.OtherIdeas in u.asks) "Here are the other ideas" else "Nothing to change there. Try saying what you'd like different.", p.id, showIdeas = Ask.OtherIdeas in u.asks)
        }
        if (caption != p.postCaption && plan == p.plan && opts == p.options) {
            c.reels.update(p.id) { it.copy(postCaption = caption) }
            return Result("New caption and hashtags" + (if (copied) " (on a copy: the posted one stays)" else ""), p.id)
        }
        val next = p.copy(plan = plan, options = opts, script = script, postCaption = caption, durationMs = plan.totalMs, lastChange = label.ifBlank { ask.take(60) }, updatedAt = System.currentTimeMillis())
        val queued = c.reelMaker.remake(listOf(next))
        if (queued == 0) return Result("Couldn't make it again: one of its clips may be gone.", p.id)
        return Result(
            listOfNotNull(
                label.ifBlank { "Changed" },
                "making it again",
                "on a copy: the posted one stays".takeIf { copied },
                notes.filter { it.startsWith("your ") }.takeIf { it.isNotEmpty() }?.joinToString(", "),
                notes.filterNot { it.startsWith("your ") }.takeIf { it.isNotEmpty() }?.joinToString(", ")?.let { "but $it" },
            ).joinToString(" · "),
            p.id, showIdeas = Ask.OtherIdeas in u.asks, change = next.lastChange,
        )
    }

    /**
     * A shot started or ended where the rider tapped (a word on the shot card): locked there, the
     * Reel cut again in its look and made again. Section and shot index the Reel's script.
     */
    suspend fun trim(c: AppContainer, reelId: String, section: Int, shot: Int, inMs: Long?, outMs: Long?, word: String): Result {
        var p = c.reels.get(reelId) ?: return Result("That Reel isn't here any more", null)
        val copied = p.posted
        if (p.posted) p = c.reels.duplicate(p.id) ?: return Result("Couldn't copy it to change", null)
        val engine = StudioEngine(c, p.rideId ?: return Result("This Reel isn't from a ride", p.id))
        engine.load()?.let { return Result(it, p.id) }
        val before = p.script ?: ScriptEdits.fromPlan(p.plan, p.title)
        val sc = HandTrims.set(before, section, shot, inMs, outMs)
        if (sc == before) return Result("That would make the shot too short", p.id)
        var n = 0
        val plan = cutInLook(c, engine, sc, engine.footage(), p.plan, p.options) { "tr${n++}" } ?: return Result("That doesn't fit the clips any more", p.id)
        val label = (if (inMs != null) "Starts" else "Ends") + " at \u201c$word\u201d"
        val next = p.copy(plan = plan, script = sc, durationMs = plan.totalMs, lastChange = label, updatedAt = System.currentTimeMillis())
        if (c.reelMaker.remake(listOf(next)) == 0) return Result("Couldn't make it again: one of its clips may be gone.", p.id)
        return Result("$label · locked · making it again" + if (copied) " · on a copy: the posted one stays" else "", p.id, change = label)
    }

    /** Script [sc] cut from [fs], in the Reel's look ([plan], [opts]): its style, what's on the video and the sound as they were. Null when it doesn't fit. */
    private fun cutInLook(c: AppContainer, engine: StudioEngine, sc: Script, fs: List<Footage>, plan: StudioPlan, opts: StudioOptions, newId: () -> String): StudioPlan? {
        val cut = ScriptWriter.toPlan(sc, fs, engine.bits, opts.vibe, opts).plan
        if (cut.clips.isEmpty()) return null
        var styled = opts.styleId?.let(c.styles::get)?.let { Styles.apply(cut, it, newId) } ?: cut
        styled = Overlays.apply(styled, opts, Overlays.of(plan, opts), newId).first
        return styled.copy(mix = plan.mix, audio = styled.audio.ifEmpty { plan.audio.filter { it.kind == TrackKind.MUSIC || it.kind == TrackKind.ENGINE } })
    }

    /** The ride's ideas (Studio's scripts) to start from instead; empty for a Reel without a ride. */
    suspend fun ideas(c: AppContainer, reelId: String): List<Script> {
        val p = c.reels.get(reelId) ?: return emptyList()
        val ride = p.rideId ?: return emptyList()
        val engine = StudioEngine(c, ride)
        if (engine.load() != null) return emptyList()
        return engine.loadPlan().orEmpty().filter { it.title != p.idea && it.title != p.title }
    }

    /** Gemini lists every story in the Reel's ride (one request); they join its ideas. A line to show. */
    suspend fun everyStory(c: AppContainer, reelId: String): String {
        val ride = c.reels.get(reelId)?.rideId ?: return "This Reel isn't from a ride"
        val engine = StudioEngine(c, ride)
        engine.load()?.let { return it }
        return when (val r = engine.suggest(engine.card?.title.orEmpty(), all = true)) {
            is Suggested.Scripts -> "${r.scripts.size} stories in this ride"
            Suggested.Busy -> "Gemini's free limit is used up. Try again later."
            is Suggested.Unreachable -> com.ridetrack.app.transcribe.GeminiNet.message(r.error)
        }
    }

    /** Reel [reelId] made again as idea [sc] instead, in its look (a posted one is copied first). */
    suspend fun useIdea(c: AppContainer, reelId: String, sc: Script): Result {
        var p = c.reels.get(reelId) ?: return Result("That Reel isn't here any more", null)
        val copied = p.posted
        if (p.posted) p = c.reels.duplicate(p.id) ?: return Result("Couldn't copy it to change", null)
        val engine = StudioEngine(c, p.rideId ?: return Result("This Reel isn't from a ride", p.id))
        engine.load()?.let { return Result(it, p.id) }
        var n = 0
        val plan = cutInLook(c, engine, sc, engine.footage(), p.plan, p.options) { "id${n++}" } ?: return Result("That idea doesn't fit the clips any more", p.id)
        val next = p.copy(plan = plan, script = sc, title = sc.title, idea = sc.title, durationMs = plan.totalMs, lastChange = "Idea: ${sc.title}", updatedAt = System.currentTimeMillis())
        if (c.reelMaker.remake(listOf(next)) == 0) return Result("Couldn't make it: one of its clips may be gone.", p.id)
        return Result("\u201c${sc.title}\u201d · making it" + if (copied) " · on a copy: the posted one stays" else "", p.id, change = next.lastChange)
    }

    private fun engineFree(c: AppContainer) = StudioGemini(preferred = { c.transcripts.model }, onWorking = { c.transcripts.model = it })

    /**
     * Back to [v] (from the Reel's history): made again from its recipe; the version left goes into
     * the history too. False when it can't be made (a clip is gone).
     */
    suspend fun restore(c: AppContainer, reelId: String, v: ReelVersion): Boolean {
        val p = c.reels.get(reelId) ?: return false
        val was = ReelJson.read(v.project) ?: return false
        val next = p.copy(
            plan = was.plan, options = was.options, script = was.script, title = was.title, hookLine = was.hookLine,
            durationMs = was.durationMs, lastChange = "Back to: ${v.label}", updatedAt = System.currentTimeMillis(),
        )
        return c.reelMaker.remake(listOf(next)) > 0
    }
}

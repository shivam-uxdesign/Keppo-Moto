package com.ridetrack.app.studio

import org.json.JSONArray
import org.json.JSONObject

/**
 * A saved Reel: everything needed to show it, and to reopen it in Studio exactly as it was
 * (plan, captions, voice-over takes, options, texts). Stored as `project.json` next to the video.
 */
data class ReelProject(
    val id: String,
    /** The ride it was made from; null for a Reel from phone videos only. */
    val rideId: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val title: String,
    val series: String,
    val episode: Int,
    val hookLine: String,
    val postCaption: String,
    val story: String?,
    val options: StudioOptions,
    val musicUri: String?,
    val musicName: String?,
    val plan: StudioPlan,
    /** Voice-over takes, files relative to the Reel's folder. */
    val takes: List<SavedTake>,
    val tips: List<Tip>,
    val durationMs: Long,
    /** Set while in Recently deleted. */
    val deletedAt: Long? = null,
    /** Sent to Keppo Journal (in the ride's shared folder). */
    val inJournal: Boolean = false,
    /** This Reel's cover is the Journal entry's cover. */
    val journalCover: Boolean = false,
    /** Cover settings: the frame (ms into the Reel), whether text is on it, its text, or the route card. */
    val coverAtMs: Long? = null,
    val coverText: Boolean = true,
    val coverLine: String? = null,
    val coverRoute: Boolean = false,
    /** Which Reel idea it was made from ("Highlights", "The 15-second hook"…); null for a plain one. */
    val idea: String? = null,
    /** The script it was made from (sections and shots); null for Reels made before scripts. */
    val script: Script? = null,
    /** How it was made, when that's worth knowing ("Made with a simpler method on this phone"); null when as usual. */
    val note: String? = null,
    /** Shared or saved to the phone at least once; until then it's a draft. */
    val posted: Boolean = false,
    /** How it did, entered by the rider (from Instagram Insights); null = not entered. */
    val views: Int? = null,
    val likes: Int? = null,
    /** Post text for YouTube (title, description), written on request. */
    val youtubeTitle: String? = null,
    val youtubeDescription: String? = null,
    /** The series it's an episode of (its id); null for an ordinary Reel. */
    val seriesId: String? = null,
    /** When it was first shared or saved to the phone. */
    val postedAt: Long? = null,
    /** A Storyboard template (placeholders to fill); null for an ordinary Reel. */
    val template: TemplateInfo? = null,
    /** Made from something the rider asked for in Studio's chat (not one of Studio's own ideas). */
    val asked: Boolean = false,
    /** Asked across every ride: how many rides its clips come from (0: one ride, as usual). */
    val fromRides: Int = 0,
    /** Before its style was updated onto it: the Reel as it was (project JSON), so it can be put back; null otherwise. */
    val lookBefore: String? = null,
    /** How this version came about, in words ("One clip, no cuts", "Edited by you"); null for Studio's first cut. */
    val lastChange: String? = null,
) {
    val vibe: Vibe get() = options.vibe

    /** Who made it, for its tag in Studio and the Library's Made by filter. */
    val source: ReelSource get() = when {
        template != null -> ReelSource.PLAN
        rideId == null -> ReelSource.VIDEOS
        asked -> ReelSource.ASKED
        idea == null -> ReelSource.YOURS
        else -> ReelSource.STUDIO
    }
}

/** Who made a Reel: Studio on its own, the chat, a storyboard, the rider's own videos, or the rider in the editor. */
enum class ReelSource(val label: String) {
    STUDIO("Studio"),
    ASKED("You asked"),
    PLAN("Plan"),
    VIDEOS("Your videos"),
    YOURS("Your edit"),
}

/**
 * A Storyboard template: its chat, the script version it was made from, how many shots, which were
 * filled by a suggestion (to confirm), and where its footage may come from (older templates: AUTO).
 */
data class TemplateInfo(
    val chatId: String,
    val version: Int,
    val shots: Int,
    val suggested: Set<String> = emptySet(),
    val filled: Map<String, String> = emptyMap(),
    val clips: com.ridetrack.app.studio.storyboard.ClipSource = com.ridetrack.app.studio.storyboard.ClipSource.AUTO,
    /** Whose words the voice-over captions show. */
    val captions: com.ridetrack.app.studio.storyboard.CaptionSource = com.ridetrack.app.studio.storyboard.CaptionSource.WRITTEN,
)

data class SavedTake(val startMs: Long, val durMs: Long, val file: String, val lines: List<CaptionLine>)

/** project.json ↔ [ReelProject]. Pure, unit-tested. */
object ReelJson {
    fun write(p: ReelProject): String = JSONObject().apply {
        put("v", 1)
        put("id", p.id)
        put("rideId", p.rideId ?: JSONObject.NULL)
        put("createdAt", p.createdAt)
        put("updatedAt", p.updatedAt)
        put("title", p.title)
        put("series", p.series)
        put("episode", p.episode)
        put("hookLine", p.hookLine)
        put("postCaption", p.postCaption)
        put("story", p.story ?: JSONObject.NULL)
        put("options", options(p.options))
        put("musicUri", p.musicUri ?: JSONObject.NULL)
        put("musicName", p.musicName ?: JSONObject.NULL)
        put("vibe", p.plan.vibe.name)
        put("segments", JSONArray().apply { p.plan.segments.forEach { put(segment(it)) } })
        put("texts", JSONArray().apply { p.plan.texts.forEach { t -> put(textItem(t)) } })
        put("captionLook", LookJson.caption(p.plan.captionLook))
        put("stickers", JSONArray().apply { p.plan.stickers.forEach { st -> put(JSONObject().put("id", st.id).put("kind", st.kind.name).put("s", st.startMs).put("e", st.endMs).put("x", st.x.toDouble()).put("y", st.y.toDouble()).put("size", st.size.toDouble()).put("rot", st.rotation.toDouble()).put("t", st.text).put("hidden", st.hidden).put("row", st.row ?: JSONObject.NULL).apply { if (st.keys.isNotEmpty()) put("keys", itemKeys(st.keys)) }) } })
        put("layers", JSONArray().apply { p.plan.layers.forEach { put(layer(it)) } })
        put("audio", JSONArray().apply { p.plan.audio.forEach { put(audio(it)) } })
        put("mix", mix(p.plan.mix))
        put("markers", JSONArray().apply { p.plan.markers.forEach { m -> put(JSONObject().put("id", m.id).put("at", m.atMs).put("label", m.label)) } })
        put("redlines", JSONArray().apply { p.plan.redlines.forEach { r -> put(JSONObject().put("id", r.id).put("from", r.startMs).put("to", r.endMs)) } })
        put("openerLifted", p.plan.openerLifted)
        if (p.plan.titleOverMs > 0) put("titleOverMs", p.plan.titleOverMs)
        if (p.plan.cutoutRow != CutRow.entries.size) put("cutoutRow", p.plan.cutoutRow)
        if (p.plan.offerBehind) put("offerBehind", true)
        if (p.plan.rows.isNotEmpty()) put("rows", JSONArray().apply { p.plan.rows.forEach { r -> put(JSONObject().put("id", r.id).put("kind", r.kind.name)) } })
        put("adjusts", JSONArray().apply { p.plan.adjusts.forEach { put(Adjusts.itemJson(it)) } })
        if (!p.plan.sound.empty) put("sound", SoundLines.toJson(p.plan.sound))
        put("takes", JSONArray().apply { p.takes.forEach { t -> put(JSONObject().put("start", t.startMs).put("dur", t.durMs).put("file", t.file).put("lines", lines(t.lines))) } })
        put("tips", JSONArray().apply { p.tips.forEach { t -> put(JSONObject().put("text", t.text).put("action", t.action?.name ?: JSONObject.NULL).put("nextRide", t.nextRide)) } })
        put("durationMs", p.durationMs)
        put("deletedAt", p.deletedAt ?: JSONObject.NULL)
        put("inJournal", p.inJournal)
        put("journalCover", p.journalCover)
        put("coverAtMs", p.coverAtMs ?: JSONObject.NULL)
        put("coverText", p.coverText)
        put("coverLine", p.coverLine ?: JSONObject.NULL)
        put("coverRoute", p.coverRoute)
        put("idea", p.idea ?: JSONObject.NULL)
        put("script", p.script?.let { ScriptJson.write(it) } ?: JSONObject.NULL)
        put("note", p.note ?: JSONObject.NULL)
        put("posted", p.posted)
        put("views", p.views ?: JSONObject.NULL)
        put("likes", p.likes ?: JSONObject.NULL)
        put("ytTitle", p.youtubeTitle ?: JSONObject.NULL)
        put("ytDescription", p.youtubeDescription ?: JSONObject.NULL)
        put("seriesId", p.seriesId ?: JSONObject.NULL)
        put("postedAt", p.postedAt ?: JSONObject.NULL)
        if (p.asked) put("asked", true)
        if (p.fromRides > 1) put("fromRides", p.fromRides)
        p.lookBefore?.let { put("lookBefore", it) }
        p.lastChange?.let { put("lastChange", it) }
        p.template?.let { t -> put("template", JSONObject().put("chat", t.chatId).put("version", t.version).put("shots", t.shots).put("suggested", org.json.JSONArray(t.suggested.toList())).put("filled", JSONObject(t.filled)).put("clips", t.clips.name).put("captions", t.captions.name)) }
    }.toString()

    fun read(text: String): ReelProject? = runCatching {
        val o = JSONObject(text)
        val vibe = Vibe.valueOf(o.getString("vibe"))
        ReelProject(
            id = o.getString("id"),
            rideId = o.optStringOrNull("rideId"),
            createdAt = o.getLong("createdAt"),
            updatedAt = o.optLong("updatedAt", o.getLong("createdAt")),
            title = o.optString("title"),
            series = o.optString("series"),
            episode = o.optInt("episode", 1),
            hookLine = o.optString("hookLine"),
            postCaption = o.optString("postCaption"),
            story = o.optStringOrNull("story"),
            options = readOptions(o.optJSONObject("options") ?: JSONObject()),
            musicUri = o.optStringOrNull("musicUri"),
            musicName = o.optStringOrNull("musicName"),
            plan = StudioPlan(
                o.getJSONArray("segments").let { a -> (0 until a.length()).mapNotNull { readSegment(a.getJSONObject(it)) } },
                vibe,
                o.optJSONArray("texts")?.let { a ->
                    (0 until a.length()).map { i -> readTextItem(a.getJSONObject(i)) }
                }.orEmpty(),
                layers = o.optJSONArray("layers")?.let { a -> (0 until a.length()).mapNotNull { runCatching { readLayer(a.getJSONObject(it)) }.getOrNull() } }.orEmpty(),
                audio = o.optJSONArray("audio")?.let { a -> (0 until a.length()).mapNotNull { runCatching { readAudio(a.getJSONObject(it)) }.getOrNull() } }.orEmpty(),
                mix = o.optJSONObject("mix")?.let { readMix(it) } ?: TrackMix(),
                captionLook = LookJson.caption(o.optJSONObject("captionLook")),
                stickers = o.optJSONArray("stickers")?.let { a ->
                    (0 until a.length()).mapNotNull { i ->
                        val st = a.getJSONObject(i)
                        val kind = StickerKind.entries.firstOrNull { it.name == st.optString("kind") } ?: return@mapNotNull null
                        StickerItem(st.getString("id"), kind, st.getLong("s"), st.getLong("e"), st.optDouble("x", 0.5).toFloat(), st.optDouble("y", 0.5).toFloat(), st.optDouble("size", 1.0).toFloat(), st.optDouble("rot", 0.0).toFloat(), st.optString("t"), st.optBoolean("hidden"), row = st.optStringOrNull("row"), keys = readItemKeys(st.optJSONArray("keys")))
                    }
                }.orEmpty(),
                markers = o.optJSONArray("markers")?.let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).let { m -> Marker(m.getString("id"), m.getLong("at"), m.optString("label")) } } }.orEmpty(),
                redlines = o.optJSONArray("redlines")?.let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).let { r -> RedlineTag(r.getString("id"), r.getLong("from"), r.getLong("to")) } } }.orEmpty(),
                openerLifted = o.optBoolean("openerLifted"),
                titleOverMs = o.optLong("titleOverMs"),
                cutoutRow = o.optInt("cutoutRow", CutRow.entries.size).coerceIn(0, CutRow.entries.size),
                offerBehind = o.optBoolean("offerBehind"),
                rows = o.optJSONArray("rows")?.let { a ->
                    (0 until a.length()).mapNotNull { i -> a.optJSONObject(i)?.let { r -> RowKind.entries.firstOrNull { it.name == r.optString("kind") }?.let { k -> StackRow(r.optString("id"), k) } } }
                }.orEmpty(),
                sound = SoundLines.fromJson(o.optJSONObject("sound")),
                adjusts = o.optJSONArray("adjusts")?.let { a -> (0 until a.length()).mapNotNull { runCatching { Adjusts.itemFrom(a.getJSONObject(it)) }.getOrNull() } }.orEmpty(),
            ),
            takes = o.optJSONArray("takes")?.let { a ->
                (0 until a.length()).map { i -> a.getJSONObject(i).let { t -> SavedTake(t.getLong("start"), t.getLong("dur"), t.getString("file"), readLines(t.optJSONArray("lines"))) } }
            }.orEmpty(),
            tips = o.optJSONArray("tips")?.let { a ->
                (0 until a.length()).map { i ->
                    a.getJSONObject(i).let { t -> Tip(t.getString("text"), t.optStringOrNull("action")?.let { n -> TipAction.entries.firstOrNull { it.name == n } }, t.optBoolean("nextRide")) }
                }
            }.orEmpty(),
            durationMs = o.optLong("durationMs"),
            deletedAt = o.optLongOrNull("deletedAt"),
            inJournal = o.optBoolean("inJournal"),
            journalCover = o.optBoolean("journalCover"),
            coverAtMs = o.optLongOrNull("coverAtMs"),
            coverText = o.optBoolean("coverText", true),
            coverLine = o.optStringOrNull("coverLine"),
            coverRoute = o.optBoolean("coverRoute"),
            idea = o.optStringOrNull("idea"),
            script = o.optJSONObject("script")?.let { ScriptJson.read(it) },
            note = o.optStringOrNull("note"),
            posted = o.optBoolean("posted"),
            views = o.optLongOrNull("views")?.toInt(),
            likes = o.optLongOrNull("likes")?.toInt(),
            youtubeTitle = o.optStringOrNull("ytTitle"),
            youtubeDescription = o.optStringOrNull("ytDescription"),
            seriesId = o.optStringOrNull("seriesId"),
            postedAt = o.optLongOrNull("postedAt"),
            asked = o.optBoolean("asked"),
            fromRides = o.optInt("fromRides"),
            lookBefore = o.optStringOrNull("lookBefore"),
            lastChange = o.optStringOrNull("lastChange"),
            template = o.optJSONObject("template")?.let { t ->
                TemplateInfo(t.optString("chat"), t.optInt("version", 1), t.optInt("shots"), t.optJSONArray("suggested")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }.orEmpty(),
                    t.optJSONObject("filled")?.let { f -> f.keys().asSequence().associateWith { f.getString(it) } }.orEmpty(),
                    com.ridetrack.app.studio.storyboard.ClipSource.of(t.optString("clips")) ?: com.ridetrack.app.studio.storyboard.ClipSource.AUTO,
                    com.ridetrack.app.studio.storyboard.CaptionSource.of(t.optString("captions")) ?: com.ridetrack.app.studio.storyboard.CaptionSource.WRITTEN)
            },
        ).let { p -> p.copy(plan = ReelClean.upgrade(Cards.settle(p.plan, Cards.back(p.options)))) }
    }.getOrNull()

    fun writeOptionsJson(o: StudioOptions): String = options(o).toString()
    fun readOptionsJson(text: String): StudioOptions = readOptions(JSONObject(text))

    private fun options(o: StudioOptions) = JSONObject()
        .put("vibe", o.vibe.name).put("lengthSec", o.lengthSec).put("intro", o.intro).put("outro", o.outro).put("loopEnd", o.loopEnd)
        .put("map", o.map).put("captions", o.captions).put("watermark", o.watermark).put("seed", o.seed).put("bpm", o.bpm ?: JSONObject.NULL).put("teaser", o.teaser)
        .put("speedBadge", o.speedBadge).put("brand", o.brand).put("jumpCuts", o.jumpCuts).put("english", o.english).put("grain", o.grain ?: JSONObject.NULL).put("accent", o.accent ?: JSONObject.NULL).put("redlineStroke", o.redlineStroke).put("filter", o.filter.name).put("filterAmount", o.filterAmount.toDouble())
        .put("speedDash", o.speedDash).put("redlineLight", o.redlineLight).put("cards", o.cards.name)
        .put("styleId", o.styleId ?: JSONObject.NULL).put("styleVersion", o.styleVersion ?: JSONObject.NULL)
        .put("live", o.live?.name ?: JSONObject.NULL).put("liveFields", JSONArray().apply { o.liveFields.forEach { put(it.name) } }).put("liveHidden", o.liveHidden)
        .put("cardSet", Cards.write(o.cardSet))

    private fun readOptions(o: JSONObject): StudioOptions {
        val vibe = o.optStringOrNull("vibe")?.let { n -> Vibe.entries.firstOrNull { it.name == n } } ?: Vibe.HYPE
        return readOptions(o, vibe)
    }

    private fun readOptions(o: JSONObject, vibe: Vibe) = StudioOptions(
        vibe = vibe,
        lengthSec = o.optInt("lengthSec", 30),
        intro = o.optBoolean("intro", false),
        outro = o.optBoolean("outro", true),
        loopEnd = o.optBoolean("loopEnd", true),
        map = o.optBoolean("map", true),
        captions = o.optBoolean("captions", true),
        watermark = o.optBoolean("watermark", true),
        seed = o.optInt("seed", 1),
        bpm = o.optLongOrNull("bpm")?.toInt(),
        teaser = o.optBoolean("teaser"),
        speedBadge = o.optBoolean("speedBadge", true),
        brand = o.optBoolean("brand"),
        jumpCuts = o.optBoolean("jumpCuts", true),
        english = o.optBoolean("english"),
        grain = if (o.has("grain") && !o.isNull("grain")) o.optBoolean("grain") else null,
        accent = if (o.has("accent") && !o.isNull("accent")) o.getInt("accent") else null,
        redlineStroke = o.optBoolean("redlineStroke"),
        filter = RideFilter.entries.firstOrNull { it.name == o.optString("filter") } ?: RideFilter.NONE,
        filterAmount = o.optDouble("filterAmount", 1.0).toFloat().coerceIn(0f, 1f),
        // Saved before these were overlays: they looked the way their style drew them.
        speedDash = if (o.has("speedDash")) o.optBoolean("speedDash") else vibe.spec.redline,
        redlineLight = if (o.has("redlineLight")) o.optBoolean("redlineLight") else vibe.spec.redline,
        cards = CardLook.entries.firstOrNull { it.name == o.optString("cards") } ?: CardLook.of(vibe),
        styleId = o.optStringOrNull("styleId"),
        styleVersion = o.optLongOrNull("styleVersion")?.toInt(),
        live = o.optStringOrNull("live")?.let { n -> com.ridetrack.app.share.MomentLayout.entries.firstOrNull { it.name == n } },
        liveFields = o.optJSONArray("liveFields")?.let { a -> (0 until a.length()).mapNotNull { i -> com.ridetrack.app.share.MomentField.entries.firstOrNull { it.name == a.optString(i) } }.toSet() }
            ?: com.ridetrack.app.share.MomentField.DEFAULT,
        liveHidden = o.optBoolean("liveHidden", false),
        cardSet = Cards.read(o.optJSONObject("cardSet")),
    )

    private fun segment(s: Segment): JSONObject = when (s) {
        is ClipSegment -> JSONObject().put("type", "clip").put("bit", bit(s.bit)).put("in", s.inMs).put("dur", s.durMs).put("lines", lines(s.lines))
            .put("hook", s.hook).put("tail", s.tail).put("teaser", s.teaser).put("section", s.section).put("text", s.text ?: JSONObject.NULL).put("volume", s.volume.toDouble())
            .put("speed", s.speed.toDouble()).put("ramp", s.ramp.name)
            .put("box", s.box?.let { b -> JSONObject().put("w", b.w.toDouble()).put("h", b.h.toDouble()).put("cx", b.cx.toDouble()).put("cy", b.cy.toDouble()).put("aspect", b.aspect?.toDouble() ?: JSONObject.NULL) } ?: JSONObject.NULL)
            .put("speedPoints", org.json.JSONArray().apply { s.speedPoints.forEach { pt -> put(JSONObject().put("at", pt.at.toDouble()).put("speed", pt.speed.toDouble())) } }).put("reverse", s.reverse ?: JSONObject.NULL).put("still", s.still ?: JSONObject.NULL)
            .put("rotation", s.rotation).put("flip", s.flip)
            .put("frame", JSONArray().apply { s.frame.forEach { k -> put(JSONObject().put("at", k.atMs).put("z", k.zoom.toDouble()).put("x", k.x.toDouble()).put("y", k.y.toDouble()).apply { if (k.ease != Ease.SMOOTH) put("ease", k.ease.name) }) } })
            .put("color", JSONObject().put("exp", s.color.exposure.toDouble()).put("con", s.color.contrast.toDouble()).put("sat", s.color.saturation.toDouble()).put("warm", s.color.warmth.toDouble()).put("look", s.color.look))
            .put("transition", s.transition?.let { LookJson.transition(it) } ?: JSONObject.NULL)
            .apply { if (s.curve.isNotEmpty()) put("curve", curve(s.curve)) }
            .apply { s.adjust?.let { put("adjust", Adjusts.toJson(it)) } }
            .apply { s.cutout?.let { put("cutout", Cutouts.toJson(it)) } }
            .apply { s.fx?.let { put("fx", SoundFxJson.write(it)) } }
            .apply { if (s.fadeInMs > 0) put("fadeIn", s.fadeInMs); if (s.fadeOutMs > 0) put("fadeOut", s.fadeOutMs) }
            // The tag names its made picture, so the sweeper keeps it while an edit uses it.
            .apply { s.cams?.let { put("cams", JSONObject(com.ridetrack.app.moments.DualLayout.encode(it))) } }
            .apply { if (s.camsKeys.isNotEmpty()) put("camsKeys", JSONArray().apply { s.camsKeys.forEach { k -> put(JSONObject().put("at", k.atMs).put("ease", k.ease.name).put("layout", JSONObject(com.ridetrack.app.moments.DualLayout.encode(k.layout)))) } }) }
            .apply { StudioCams.motion(s)?.let { put("camsTag", StudioCams.made(it)) } }
        is TitleSegment -> JSONObject().put("type", "title").put("dur", s.durMs)
        is StatsSegment -> JSONObject().put("type", "stats").put("dur", s.durMs)
    }

    /** A volume line as saved: points with their level and ease. */
    private fun curve(points: List<VolumePoint>): JSONArray = JSONArray().apply {
        points.forEach { p -> put(JSONObject().put("at", p.atMs).put("l", p.level.toDouble()).put("ease", p.ease.name)) }
    }

    /** A saved volume line (none in projects saved before there was one). */
    private fun readCurve(a: JSONArray?): List<VolumePoint> = a?.let {
        (0 until it.length()).map { i -> it.getJSONObject(i).let { p -> VolumePoint(p.getLong("at"), p.getDouble("l").toFloat(), Ease.entries.firstOrNull { e -> e.name == p.optString("ease") } ?: Ease.LINEAR) } }
    }.orEmpty()

    private fun readSegment(o: JSONObject): Segment? = when (o.optString("type")) {
        "clip" -> ClipSegment(
            readBit(o.getJSONObject("bit")), o.getLong("in"), o.getLong("dur"), readLines(o.optJSONArray("lines")), o.optBoolean("hook"), o.optBoolean("tail"), o.optBoolean("teaser"),
            o.optInt("section", -1), o.optStringOrNull("text"), o.optDouble("volume", 1.0).toFloat(),
            speed = o.optDouble("speed", 1.0).toFloat(),
            ramp = SpeedRamp.entries.firstOrNull { it.name == o.optString("ramp") } ?: SpeedRamp.NONE,
            box = o.optJSONObject("box")?.let { b -> FrameBox(b.optDouble("w", 1.0).toFloat(), b.optDouble("h", 1.0).toFloat(), b.optDouble("cx", 0.5).toFloat(), b.optDouble("cy", 0.5).toFloat(), if (b.isNull("aspect")) null else b.optDouble("aspect").toFloat()) },
            speedPoints = o.optJSONArray("speedPoints")?.let { a -> (0 until a.length()).mapNotNull { k -> a.optJSONObject(k)?.let { p -> SpeedPoint(p.optDouble("at").toFloat(), p.optDouble("speed", 1.0).toFloat()) } } } ?: emptyList(),
            reverse = o.optStringOrNull("reverse"),
            still = o.optStringOrNull("still"),
            rotation = o.optInt("rotation", 0),
            flip = o.optBoolean("flip"),
            frame = o.optJSONArray("frame")?.let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).let { k -> FrameKey(k.getLong("at"), k.getDouble("z").toFloat(), k.getDouble("x").toFloat(), k.getDouble("y").toFloat(), Ease.entries.firstOrNull { it.name == k.optString("ease") } ?: Ease.SMOOTH) } } }.orEmpty(),
            color = o.optJSONObject("color")?.let { c -> ClipColor(c.optDouble("exp", 0.0).toFloat(), c.optDouble("con", 0.0).toFloat(), c.optDouble("sat", 0.0).toFloat(), c.optDouble("warm", 0.0).toFloat(), c.optBoolean("look", true)) } ?: ClipColor(),
            transition = o.optJSONObject("transition")?.let { LookJson.transition(it) },
            curve = readCurve(o.optJSONArray("curve")),
            adjust = o.optJSONObject("adjust")?.let { runCatching { Adjusts.fromJson(it) }.getOrNull() },
            cutout = o.optJSONObject("cutout")?.let { runCatching { Cutouts.fromJson(it) }.getOrNull() },
            fx = SoundFxJson.read(o.optJSONObject("fx")),
            fadeInMs = o.optLong("fadeIn"),
            fadeOutMs = o.optLong("fadeOut"),
            cams = o.optJSONObject("cams")?.let { com.ridetrack.app.moments.DualLayout.decode(it.toString()) },
            camsKeys = o.optJSONArray("camsKeys")?.let { a ->
                (0 until a.length()).mapNotNull { k -> a.optJSONObject(k)?.let { p -> com.ridetrack.app.moments.DualLayout.decode(p.optJSONObject("layout")?.toString() ?: "")?.let { CamsKey(p.optLong("at"), it, Ease.entries.firstOrNull { e -> e.name == p.optString("ease") } ?: Ease.SMOOTH) } } }
            }.orEmpty(),
        )
        "title" -> TitleSegment(o.getLong("dur"))
        "stats" -> StatsSegment(o.getLong("dur"))
        else -> null
    }

    private fun bit(b: Bit) = JSONObject().put("id", b.id).put("momentId", b.momentId).put("clipDur", b.clipDurationMs).put("in", b.inMs).put("out", b.outMs)
        .put("at", b.atMillis).put("lines", lines(b.lines)).put("kmh", b.speedKmh).put("punch", b.punch.toDouble()).put("fromRide", b.fromRide ?: JSONObject.NULL)
        .put("source", b.source ?: JSONObject.NULL).put("camera", b.camera ?: JSONObject.NULL)

    private fun readBit(o: JSONObject) = Bit(
        id = o.getString("id"),
        momentId = o.getString("momentId"),
        clipDurationMs = o.getLong("clipDur"),
        inMs = o.getLong("in"),
        outMs = o.getLong("out"),
        atMillis = o.getLong("at"),
        lines = readLines(o.optJSONArray("lines")),
        speedKmh = o.optDouble("kmh", 0.0),
        punch = o.optDouble("punch", 3.0).toFloat(),
        fromRide = o.optStringOrNull("fromRide"),
        source = o.optStringOrNull("source"),
        camera = o.optStringOrNull("camera"),
    )

    private fun textItem(t: TextItem) = JSONObject().put("id", t.id).put("s", t.startMs).put("e", t.endMs).put("t", t.text).put("y", t.y.toDouble())
        .put("x", t.x.toDouble()).put("size", t.size.toDouble()).put("rot", t.rotation.toDouble()).put("look", t.look.name).put("color", t.color ?: JSONObject.NULL)
        .put("align", t.align.name).put("in", t.animIn.name).put("out", t.animOut.name).put("font", t.font.name).put("hidden", t.hidden)
        .apply { if (t.opacity < 1f) put("opacity", t.opacity.toDouble()); if (t.effect != TextEffect.NONE) put("effect", t.effect.name); if (t.behind) put("behind", true); t.row?.let { put("row", it) }; if (t.keys.isNotEmpty()) put("keys", itemKeys(t.keys)) }

    private fun itemKeys(keys: List<ItemKey>) = JSONArray().apply {
        keys.forEach { k ->
            put(JSONObject().put("at", k.atMs).put("x", k.x.toDouble()).put("y", k.y.toDouble()).put("size", k.size.toDouble()).put("rot", k.rotation.toDouble()).put("o", k.opacity.toDouble()).put("ease", k.ease.name))
        }
    }

    private fun readItemKeys(a: JSONArray?): List<ItemKey> = if (a == null) emptyList() else (0 until a.length()).mapNotNull { i ->
        runCatching {
            val k = a.getJSONObject(i)
            ItemKey(
                k.getLong("at"), k.getDouble("x").toFloat(), k.getDouble("y").toFloat(), k.optDouble("size", 1.0).toFloat(), k.optDouble("rot", 0.0).toFloat(),
                k.optDouble("o", 1.0).toFloat(), Ease.entries.firstOrNull { it.name == k.optString("ease") } ?: Ease.SMOOTH,
            )
        }.getOrNull()
    }.sortedBy { it.atMs }

    private fun readTextItem(t: JSONObject) = TextItem(
        t.getString("id"), t.getLong("s"), t.getLong("e"), t.getString("t"), t.optDouble("y", 0.3).toFloat(),
        x = t.optDouble("x", 0.5).toFloat(), size = t.optDouble("size", 1.0).toFloat(), rotation = t.optDouble("rot", 0.0).toFloat(),
        look = TextLook.entries.firstOrNull { it.name == t.optString("look") } ?: TextLook.STYLE,
        color = if (t.isNull("color") || !t.has("color")) null else t.getInt("color"),
        align = TextAlignment.entries.firstOrNull { it.name == t.optString("align") } ?: TextAlignment.CENTER,
        animIn = TextAnim.entries.firstOrNull { it.name == t.optString("in") } ?: TextAnim.FADE,
        animOut = TextAnim.entries.firstOrNull { it.name == t.optString("out") } ?: TextAnim.FADE,
        font = FontChoice.entries.firstOrNull { it.name == t.optString("font") } ?: FontChoice.STYLE,
        hidden = t.optBoolean("hidden"),
        opacity = t.optDouble("opacity", 1.0).toFloat().coerceIn(0f, 1f),
        effect = TextEffect.entries.firstOrNull { it.name == t.optString("effect") } ?: TextEffect.NONE,
        behind = t.optBoolean("behind"),
        row = t.optStringOrNull("row"),
        keys = readItemKeys(t.optJSONArray("keys")),
    )

    private fun JSONObject.optDoubleOrNull(k: String): Double? = if (isNull(k) || !has(k)) null else optDouble(k)

    private fun layer(l: LayerItem) = JSONObject().put("id", l.id).put("bit", bit(l.bit)).put("in", l.inMs).put("start", l.startMs).put("dur", l.durMs)
        .put("cx", l.cx.toDouble()).put("cy", l.cy.toDouble()).put("w", l.w.toDouble()).put("aspect", l.aspect.toDouble()).put("rotation", l.rotation.toDouble())
        .put("shape", l.shape.name).put("opacity", l.opacity.toDouble()).put("border", l.border).put("volume", l.volume.toDouble()).put("hidden", l.hidden)
        .put("keys", JSONArray().apply { l.keys.forEach { k -> put(JSONObject().put("at", k.atMs).put("cx", k.cx.toDouble()).put("cy", k.cy.toDouble()).put("w", k.w.toDouble()).put("rot", k.rotation.toDouble()).put("o", k.opacity.toDouble()).put("ease", k.ease.name)) } })
        .apply { l.adjust?.let { put("adjust", Adjusts.toJson(it)) }; l.row?.let { put("row", it) } }

    private fun readLayer(o: JSONObject) = LayerItem(
        id = o.getString("id"), bit = readBit(o.getJSONObject("bit")), inMs = o.getLong("in"), startMs = o.getLong("start"), durMs = o.getLong("dur"),
        cx = o.optDouble("cx", 0.72).toFloat(), cy = o.optDouble("cy", 0.22).toFloat(), w = o.optDouble("w", 0.42).toFloat(), aspect = o.optDouble("aspect", 0.5625).toFloat(),
        rotation = o.optDouble("rotation", 0.0).toFloat(), shape = LayerShape.entries.firstOrNull { it.name == o.optString("shape") } ?: LayerShape.ROUNDED,
        opacity = o.optDouble("opacity", 1.0).toFloat(), border = o.optBoolean("border", true), volume = o.optDouble("volume", 0.0).toFloat(),
        keys = o.optJSONArray("keys")?.let { a -> (0 until a.length()).map { i -> a.getJSONObject(i).let { k -> LayerKey(
                        k.getLong("at"), k.getDouble("cx").toFloat(), k.getDouble("cy").toFloat(), k.getDouble("w").toFloat(),
                        // Points saved before they held turn and opacity: the layer's own.
                        k.optDouble("rot", o.optDouble("rotation", 0.0)).toFloat(), k.optDouble("o", o.optDouble("opacity", 1.0)).toFloat(),
                        Ease.entries.firstOrNull { it.name == k.optString("ease") } ?: Ease.SMOOTH,
                    )
                } } }.orEmpty(),
        hidden = o.optBoolean("hidden"),
        adjust = o.optJSONObject("adjust")?.let { runCatching { Adjusts.fromJson(it) }.getOrNull() },
        row = o.optStringOrNull("row"),
    )

    private fun audio(a: AudioItem) = JSONObject().put("id", a.id).put("kind", a.kind.name).put("bit", bit(a.bit)).put("in", a.inMs).put("start", a.startMs).put("dur", a.durMs)
        .put("volume", a.volume.toDouble()).put("fadeIn", a.fadeInMs).put("fadeOut", a.fadeOutMs).put("file", a.file ?: JSONObject.NULL)
        .put("name", a.name ?: JSONObject.NULL)
        .put("noise", JSONObject().apply { a.noise.forEach { (k, v) -> put(k.toString(), v.name) } })
        .put("curve", curve(a.curve))
        .put("fadeShape", a.fadeShape.name)
        .apply { a.fx?.let { put("fx", SoundFxJson.write(it)) } }

    private fun readAudio(o: JSONObject) = AudioItem(
        id = o.getString("id"), kind = TrackKind.valueOf(o.getString("kind")), bit = readBit(o.getJSONObject("bit")), inMs = o.getLong("in"), startMs = o.getLong("start"), durMs = o.getLong("dur"),
        volume = o.optDouble("volume", 1.0).toFloat(), fadeInMs = o.optLong("fadeIn"), fadeOutMs = o.optLong("fadeOut"), file = o.optStringOrNull("file"), name = o.optStringOrNull("name"),
        curve = readCurve(o.optJSONArray("curve")),
        fadeShape = FadeShape.entries.firstOrNull { it.name == o.optString("fadeShape") } ?: FadeShape.LINEAR,
        noise = o.optJSONObject("noise")?.let { n ->
            n.keys().asSequence().mapNotNull { k -> k.toLongOrNull()?.let { at -> NoiseChoice.entries.firstOrNull { it.name == n.optString(k) }?.let { at to it } } }.toMap()
        }.orEmpty(),
        fx = SoundFxJson.read(o.optJSONObject("fx")),
    )

    private fun mix(m: TrackMix) = JSONObject()
        .put("volumes", JSONObject().apply { m.volumes.forEach { (k, v) -> put(k.name, v.toDouble()) } })
        .put("muted", JSONArray(m.muted.map { it.name })).put("solo", m.solo?.name ?: JSONObject.NULL).put("duck", m.duck).put("clean", m.cleanVoice)
        .put("reelClean", m.reelClean).put("cleanV", 2).put("voiceClean", m.voiceClean.toDouble()).put("engineClean", m.engineClean.toDouble())

    private fun readMix(o: JSONObject) = TrackMix(
        volumes = o.optJSONObject("volumes")?.let { v -> TrackKind.entries.filter { v.has(it.name) }.associateWith { v.getDouble(it.name).toFloat() } }.orEmpty(),
        muted = o.optJSONArray("muted")?.let { a -> (0 until a.length()).mapNotNull { i -> TrackKind.entries.firstOrNull { it.name == a.getString(i) } }.toSet() }.orEmpty(),
        solo = o.optStringOrNull("solo")?.let { n -> TrackKind.entries.firstOrNull { it.name == n } },
        duck = o.optBoolean("duck", true),
        cleanVoice = o.optBoolean("clean", false),
        // Older Reels: off unless they cleaned the old ways (ReelClean.upgrade turns those on).
        reelClean = o.optBoolean("reelClean", false),
        // Before Clean's strengths (cleanV 2), 100% kept a tenth of the rest: about Normal now.
        voiceClean = o.optDouble("voiceClean", 1.0).toFloat().coerceIn(0f, 1f).let { if (o.optInt("cleanV") >= 2) it else it * CleanStrength.NORMAL.amount },
        engineClean = o.optDouble("engineClean", ENGINE_CLEAN.toDouble()).toFloat().coerceIn(0f, 1f),
    )

    private fun lines(l: List<CaptionLine>) = JSONArray().apply { l.forEach { put(JSONObject().put("s", it.startMs).put("e", it.endMs).put("t", it.text).apply { it.en?.let { e -> put("en", e) }; it.key?.let { k -> put("k", k) } }) } }

    private fun readLines(a: JSONArray?): List<CaptionLine> =
        if (a == null) emptyList() else (0 until a.length()).map { i -> a.getJSONObject(i).let { CaptionLine(it.getLong("s"), it.getLong("e"), it.getString("t"), it.optStringOrNull("en"), it.optStringOrNull("k")) } }

    private fun JSONObject.optStringOrNull(k: String): String? = if (isNull(k) || !has(k)) null else optString(k)
    private fun JSONObject.optLongOrNull(k: String): Long? = if (isNull(k) || !has(k)) null else optLong(k)
}

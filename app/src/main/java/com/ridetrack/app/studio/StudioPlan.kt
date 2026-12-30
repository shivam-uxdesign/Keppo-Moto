package com.ridetrack.app.studio

import kotlin.math.ceil
import kotlin.math.roundToLong

/**
 * The look and pace of a Reel: one typeface, one accent, one way of moving (see [spec]). The
 * names are kept as they were saved (HYPE is shown as Bold, CHILL as Playful, VLOG as Clean);
 * new ones are only ever added at the end.
 */
enum class Vibe(val label: String, val blurb: String, val bpm: Int, val beats: Int, val transitionMs: Long) {
    HYPE("Bold", "Poster-size words, hard cuts", 128, 4, 300),
    CINE("Cinematic", "Slow, wide, film title", 88, 4, 700),
    CHILL("Playful", "Friendly, round, a little pop", 84, 6, 350),
    VLOG("Clean", "Calm and precise, your voice leads", 100, 6, 600),
    FILM("Film", "Analog, warm, shot on film", 90, 6, 600),
    EDITORIAL("Editorial", "Printed, crafted, magazine", 96, 5, 450),
    NATIVE("Native", "Like Instagram's own editor", 100, 5, 300),
    SPEEDTRAP("Speedtrap", "Your bike's dash; the redline lights up", 124, 4, 500);

    val beatMs: Long get() = 60_000L / bpm
}

/** A line the rider said, in ms from the start of the clip (or of a segment, once planned). */
data class CaptionLine(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    /** What a Hinglish line means in English (for subtitles under it); null for English lines and sounds. */
    val en: String? = null,
    /** The line's one key word (Gemini's pick), for emphasis; null when none. */
    val key: String? = null,
)

/**
 * A usable part of a clip: a sentence or two the rider said, or a few seconds of riding.
 * Times are ms into the clip; [atMillis] is the wall time of [inMs].
 */
data class Bit(
    val id: String,
    val momentId: String,
    val clipDurationMs: Long,
    val inMs: Long,
    val outMs: Long,
    val atMillis: Long,
    val lines: List<CaptionLine>,
    val speedKmh: Double,
    /** How good this bit is, 0–10 (Gemini's pick, or the app's guess). */
    val punch: Float,
    /** From another ride: its date ("Mon 5 Oct"), shown in Edit; null for this ride. */
    val fromRide: String? = null,
    /** A video from the phone's gallery: its content URI (the clip isn't a moment); null for moments. */
    val source: String? = null,
    /** Which camera filmed it: "back" for road shots; null = the selfie camera. */
    val camera: String? = null,
) {
    val talking: Boolean get() = lines.isNotEmpty()
}

sealed interface Segment {
    val durMs: Long
}

/**
 * A clip part on screen from [inMs] (ms into the clip) for [durMs]; [lines] in ms from the segment start.
 * The [tail] is a split second of the hook at the very end, so the Reel loops back into its start.
 */
data class ClipSegment(
    val bit: Bit,
    val inMs: Long,
    override val durMs: Long,
    val lines: List<CaptionLine>,
    val hook: Boolean,
    val tail: Boolean = false,
    /** A 1–2 s flash-forward of a later moment at the very start (the one case a clip shows twice). */
    val teaser: Boolean = false,
    /** The script section it belongs to: cuts inside a section are plain, the vibe's transition plays between sections. -1 = its own. */
    val section: Int = -1,
    /** On-screen text for the start of its section (from the script); null = none. */
    val text: String? = null,
    /** The clip's own sound: 1 = as recorded, 0 = muted, up to 1.5 = louder. */
    val volume: Float = 1f,
    /** Playback speed (0.25–4) and how it changes across the clip. */
    val speed: Float = 1f,
    val ramp: SpeedRamp = SpeedRamp.NONE,
    /** The frame the clip shows in (a crop shape); null = the whole 9:16 picture. */
    val box: FrameBox? = null,
    /** A drawn speed curve (overrides [speed] and [ramp] when it has points); see [SpeedPoints]. */
    val speedPoints: List<SpeedPoint> = emptyList(),
    /** The part played backwards: a file made once when Reverse was tapped; null = forwards. */
    val reverse: String? = null,
    /** A freeze frame: this picture held for [durMs]; null = the moving clip. */
    val still: String? = null,
    /** Turned (0, 90, 180, 270) and mirrored. */
    val rotation: Int = 0,
    val flip: Boolean = false,
    /** Zoom and pan inside the clip over time (a crop, or a move); empty = the style's camera only. */
    val frame: List<FrameKey> = emptyList(),
    val color: ClipColor = ClipColor(),
    /** The transition into this clip; null = the style's own. */
    val transition: Transition? = null,
    /** Its own sound's volume over time: points from the clip's start on the Reel (empty = steady at [volume]). */
    val curve: List<VolumePoint> = emptyList(),
    /** Its own picture adjustments (Adjust opened on the clip); null = none. */
    val adjust: Adjust? = null,
    /** The rider cut out from the background (Auto or a followed box); null = none. */
    val cutout: Cutout? = null,
    /** Audio FX on the clip's own sound (null: none, as before). */
    val fx: SoundFx? = null,
    /** Its own sound fading in at its start and out at its end (ms; 0 = none). */
    val fadeInMs: Long = 0,
    val fadeOutMs: Long = 0,
    /** Filmed from both cameras: this piece's own layout (half and half or pop-up); null = as the moment is laid out in its viewer. */
    val cams: com.ridetrack.app.moments.DualLayout? = null,
    /** Layout points: the cameras move from one layout to the next over the piece (empty = [cams] throughout). */
    val camsKeys: List<CamsKey> = emptyList(),
) : Segment {
    /** How much of the clip this plays, in its own ms (more than [durMs] when sped up). */
    val sourceMs: Long get() = if (still != null) 0 else Speed.sourceMs(durMs, speed, steps)

    /** How the speed changes across the part, as (end fraction, multiplier) steps. */
    val steps: List<Pair<Float, Float>> get() = if (speedPoints.size >= 2) SpeedPoints.steps(speedPoints) else ramp.steps

    /** Played at another speed than as filmed (steady or a curve). */
    val sped: Boolean get() = speed != 1f || steps.any { it.second != 1f }
}

/**
 * A crop frame on the 9:16 picture: [cx], [cy] its centre and [w], [h] its size, all as shares of
 * the picture's width and height; outside it is dark. [aspect] is its shape (width ÷ height on
 * screen), or null when drawn freely.
 */
data class FrameBox(val w: Float, val h: Float, val cx: Float = 0.5f, val cy: Float = 0.5f, val aspect: Float? = null) {
    val left: Float get() = cx - w / 2
    val right: Float get() = cx + w / 2
    val top: Float get() = cy - h / 2
    val bottom: Float get() = cy + h / 2

    companion object {
        /** The picture's own shape (9:16). */
        const val CANVAS = 9f / 16f
        /** Shapes to pick: label to width ÷ height (null = free). */
        val SHAPES: List<Pair<String, Float?>> = listOf("Free" to null, "9:16" to 9f / 16f, "4:5" to 4f / 5f, "1:1" to 1f, "16:9" to 16f / 9f)

        /** The biggest frame of [aspect] that fits the picture, centred. */
        fun of(aspect: Float): FrameBox {
            val h = (CANVAS / aspect).coerceAtMost(1f)
            val w = (aspect * h / CANVAS).coerceAtMost(1f)
            return FrameBox(w, h, aspect = aspect)
        }

        /** [b] kept inside the picture and at least a little big. */
        fun clamp(b: FrameBox): FrameBox {
            val w = b.w.coerceIn(0.15f, 1f)
            val h = b.h.coerceIn(0.1f, 1f)
            return b.copy(w = w, h = h, cx = b.cx.coerceIn(w / 2, 1 - w / 2), cy = b.cy.coerceIn(h / 2, 1 - h / 2))
        }
    }
}

/** How the speed changes across a clip: (end as a fraction of the clip's part, speed multiplier) steps. */
enum class SpeedRamp(val label: String, val steps: List<Pair<Float, Float>>) {
    NONE("Even", listOf(1f to 1f)),
    MIDDLE("Slow in the middle", listOf(0.3f to 1.6f, 0.7f to 0.4f, 1f to 1.6f)),
    EASE_OUT("Fast, then slow", listOf(0.5f to 2f, 1f to 0.5f)),
    SPEED_UP("Slow, then fast", listOf(0.5f to 0.5f, 1f to 2f)),
}

/** Speed maths: output length from the clip's part and back. Pure. */
object Speed {
    val CHOICES = listOf(0.25f, 0.5f, 0.75f, 1f, 1.5f, 2f, 3f, 4f)

    /** Output ms per ms of the clip. */
    fun outPerSource(speed: Float, ramp: SpeedRamp): Double = outPerSource(speed, ramp.steps)

    fun outPerSource(speed: Float, steps: List<Pair<Float, Float>>): Double {
        var prev = 0f
        var sum = 0.0
        steps.forEach { (end, mult) ->
            sum += (end - prev) / (speed * mult).toDouble()
            prev = end
        }
        return sum
    }

    fun sourceMs(outMs: Long, speed: Float, ramp: SpeedRamp): Long = sourceMs(outMs, speed, ramp.steps)
    fun outMs(sourceMs: Long, speed: Float, ramp: SpeedRamp): Long = outMs(sourceMs, speed, ramp.steps)

    private fun even(speed: Float, steps: List<Pair<Float, Float>>) = speed == 1f && steps.all { it.second == 1f }

    fun sourceMs(outMs: Long, speed: Float, steps: List<Pair<Float, Float>>): Long =
        if (even(speed, steps)) outMs else (outMs / outPerSource(speed, steps)).toLong()

    fun outMs(sourceMs: Long, speed: Float, steps: List<Pair<Float, Float>>): Long =
        if (even(speed, steps)) sourceMs else (sourceMs * outPerSource(speed, steps)).toLong()

    /** The speed at [fraction] (0..1) through the clip's part. */
    fun at(speed: Float, ramp: SpeedRamp, fraction: Float): Float = at(speed, ramp.steps, fraction)

    fun at(speed: Float, steps: List<Pair<Float, Float>>, fraction: Float): Float =
        speed * (steps.firstOrNull { fraction < it.first }?.second ?: steps.last().second)
}

/** Zoom ([zoom] ≥ 1) and pan ([x], [y] in -1..1 of the room the zoom gives) at [atMs] into the segment. */
/**
 * A layout point on a both-camera piece: [layout] at [atMs] into the clip's own recording (so
 * speed and splits keep it in place); [ease]: how the cameras move on to the next point.
 */
data class CamsKey(val atMs: Long, val layout: com.ridetrack.app.moments.DualLayout, val ease: Ease = Ease.SMOOTH)

data class FrameKey(val atMs: Long, val zoom: Float = 1f, val x: Float = 0f, val y: Float = 0f, val ease: Ease = Ease.SMOOTH)

/** A clip's colour: each -1..1 around 0 (as filmed); [look] keeps the style's own grade on top. */
data class ClipColor(
    val exposure: Float = 0f,
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val warmth: Float = 0f,
    val look: Boolean = true,
) {
    val plain: Boolean get() = exposure == 0f && contrast == 0f && saturation == 0f && warmth == 0f
}

/**
 * The transitions that can go on a cut. CUT is Instant (no transition); SUN is drawn as Pop wipe
 * and CARD as Paper slide (their saved names kept); new ones are added at the end. [baseMs] is a
 * fixed length, when it has one. SPLIT, BLUR and LUMA change the picture itself ([PictureCuts]).
 */
enum class TransitionKind(val label: String, val baseMs: Long? = null) {
    STYLE("Style"), CUT("Instant"), FADE("Fade"), FLASH("Flash", Tok.T_MICRO), ZOOM("Zoom punch"), WHIP("Whip"), GLITCH("Glitch"),
    SLASH("Yellow cut", 300), SHUTTER("Shutter"), SUN("Pop wipe", 350), CARD("Paper slide", 450),
    DIP("Dip", 500), ZOOM_THROUGH("Zoom-through"), LIGHT_LEAK("Light leak", 600),
    TACH("Rev sweep", 500),
    GEAR("Gear shift", 300), VISOR("Visor drop", 600), MIRROR("Mirror", 700), EXHAUST("Exhaust", 800), BLIP("Throttle blip", 500),
    SPLIT("Split", 600), BLUR("Blur", 500), LUMA("Luma fade", 700),
}

enum class TransitionLength(val label: String, val factor: Float) { SHORT("Short", 0.5f), NORMAL("Normal", 1f), LONG("Long", 1.6f) }

data class Transition(
    val kind: TransitionKind = TransitionKind.STYLE,
    val length: TransitionLength = TransitionLength.NORMAL,
    /** The rider's own length in ms (150–2000); null = [length] with the vibe's timing. */
    val customMs: Long? = null,
    /** Set on this one cut (not by the Reel-wide Transitions tab), so Reel-wide changes leave it. */
    val byHand: Boolean = false,
) {
    /** How long it takes across the cut with [vibe]'s timing. */
    fun ms(vibe: Vibe): Long = customMs ?: ((kind.on(vibe).baseMs ?: vibe.transitionMs) * length.factor).toLong()
}

/** The route-sketch opening (optional); the stats over the last clip. Both play muted. */
data class TitleSegment(override val durMs: Long) : Segment
data class StatsSegment(override val durMs: Long) : Segment

data class StudioOptions(
    val vibe: Vibe = Vibe.HYPE,
    val lengthSec: Int = 30,
    /** A 2 s route sketch before the first clip. Off: the Reel opens on its best moment (better for reach). */
    val intro: Boolean = false,
    val outro: Boolean = true,
    /** End on a split second of the opening shot, so the Reel loops. */
    val loopEnd: Boolean = true,
    /** Talking shots lose their long pauses, "umm"s and false starts. */
    val jumpCuts: Boolean = true,
    /** New videos show English subtitles under Hinglish captions. */
    val english: Boolean = false,
    /** Film grain and flicker; null = the vibe's own (on for Film only). */
    val grain: Boolean? = null,
    /** The song's tempo, so cuts land on its beats; null = the vibe's own pace. */
    val bpm: Int? = null,
    val map: Boolean = true,
    val captions: Boolean = true,
    val watermark: Boolean = true,
    val seed: Int = 1,
    /** Open with a 1–2 s flash-forward of a later moment, before the hook. */
    val teaser: Boolean = false,
    /** The speed in the corner of clips. */
    val speedBadge: Boolean = true,
    /** The rider's brand kit (logo, handle, font) on the video. */
    val brand: Boolean = false,
    /** The style's colour (ARGB); null = the style's own. */
    val accent: Int? = null,
    /** The redline light as a frame round the edge instead of over the whole frame (Speedtrap). */
    val redlineStroke: Boolean = false,
    /** The rider's filter on the video (under every graphic), and how strong (0..1). */
    val filter: RideFilter = RideFilter.NONE,
    val filterAmount: Float = 1f,
    /** The speed badge as the bike's dash (the number and a rev bar) instead of the clean badge. */
    val speedDash: Boolean = false,
    /** The redline light: the frame glows red-hot when the engine nears the redline. */
    val redlineLight: Boolean = false,
    /** How the title and stats cards look, whatever the style. */
    val cards: CardLook = CardLook.CLEAN,
    /** The style it was made in (its id) and that style's version then; null for Reels made before styles were kept. */
    val styleId: String? = null,
    val styleVersion: Int? = null,
    /** The Share page's live design on every clip (null = none: Reels made before overlays), and what it shows. */
    val live: com.ridetrack.app.share.MomentLayout? = null,
    val liveFields: Set<com.ridetrack.app.share.MomentField> = com.ridetrack.app.share.MomentField.DEFAULT,
    /** The Live row's eye: the live design and the speed badge kept but not shown. */
    val liveHidden: Boolean = false,
    /** What the title and end cards say and how they sit (the Title & end card sheet). */
    val cardSet: CardSet = CardSet(),
) {
    /** The title card plays: the rider's choice (On the video), whatever the style. */
    val introOn: Boolean get() = intro
}

/**
 * Text the rider placed on the timeline: shown from [startMs] to [endMs] (Reel time), centred at
 * [x], [y] (0..1 of the frame), [size] times the normal size, turned by [rotation] degrees.
 */
data class TextItem(
    val id: String,
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val y: Float = Tok.TITLE_Y,
    val x: Float = 0.5f,
    val size: Float = 1f,
    val rotation: Float = 0f,
    val look: TextLook = TextLook.STYLE,
    /** Its colour (ARGB); null = the look's own. */
    val color: Int? = null,
    val align: TextAlignment = TextAlignment.CENTER,
    /** Its typeface; Style's = the look's own. */
    val font: FontChoice = FontChoice.STYLE,
    val animIn: TextAnim = TextAnim.FADE,
    val animOut: TextAnim = TextAnim.FADE,
    /** Hidden by the rider: kept on the timeline, left out of the preview and the made video. */
    val hidden: Boolean = false,
    /** 0 (see-through) … 1 (solid). */
    val opacity: Float = 1f,
    /** A shadow, neon or glow round the letters (on every look but the style's own). */
    val effect: TextEffect = TextEffect.NONE,
    /** Behind the rider, on clips with a cutout (Reels made before rows: see [Stack.legacy]). */
    val behind: Boolean = false,
    /** Its row in the stack ([StudioPlan.rows]); null until placed. */
    val row: String? = null,
    /** Points: where it is, its size, turn and opacity over time ([ItemPoints]). */
    val keys: List<ItemKey> = emptyList(),
)

/** A text's or overlay's place at [atMs] (ms from its start): centre [x], [y], [size], [rotation]°, [opacity]; [ease]: how it moves on to the next. */
data class ItemKey(val atMs: Long, val x: Float, val y: Float, val size: Float, val rotation: Float, val opacity: Float = 1f, val ease: Ease = Ease.SMOOTH)

/** What sits round the letters of timeline text. */
enum class TextEffect(val label: String) { NONE("None"), SHADOW("Shadow"), NEON("Neon"), GLOW("Glow") }

/** How timeline text looks: the style's own, or plain, outlined, on a box, or handwritten. */
enum class TextLook(val label: String) { STYLE("Style"), PLAIN("Plain"), OUTLINE("Outline"), BOX("Box"), HAND("Handwritten") }

enum class TextAlignment(val label: String) { LEFT("Left"), CENTER("Centre"), RIGHT("Right") }

/** How text comes in and goes out. */
enum class TextAnim(val label: String) { FADE("Fade"), POP("Pop"), TYPE("Type on"), SLIDE("Slide"), BOUNCE("Bounce"), NONE("None") }

/** The captions' look for the whole Reel: any style's captions or plain ones, size, height, and the word being said lit up. */
data class CaptionLook(
    val kind: CaptionKind = CaptionKind.STYLE,
    val size: Float = 1f,
    /** Height of the captions (0 top … 1 bottom); null = the style's own place. */
    val y: Float? = null,
    /** Light up the word being said (karaoke); off = the whole line at once (plain captions). */
    val karaoke: Boolean = true,
    /** The words' colour (ARGB); null = the look's own. */
    val color: Int? = null,
    /** The colour behind the words (Label's paper, Chat's bubble, Strip's paper, Plain's box); null = the look's own. */
    val background: Int? = null,
    /** The colour of the word being said; null = yellow. */
    val highlight: Int? = null,
    val font: FontChoice = FontChoice.STYLE,
    /** A dark band behind the captions, so they read on any shot. */
    val box: Boolean = false,
    /** A small English line under each Hinglish one. */
    val english: Boolean = false,
)

/** Typefaces the rider can pick for captions and text; Style's = the look's own, Brand = the brand kit's font. */
enum class FontChoice(val label: String) { STYLE("Style's"), BOLD("Bold"), SERIF("Serif"), CLEAN("Clean"), HAND("Handwritten"), BRAND("My brand") }

/** Captions' look and a transition ↔ JSON, shared by saved Reels and styles (older files read as before). */
object LookJson {
    fun caption(c: CaptionLook): org.json.JSONObject = org.json.JSONObject().put("kind", c.kind.name).put("size", c.size.toDouble()).put("y", c.y?.toDouble() ?: org.json.JSONObject.NULL)
        .put("karaoke", c.karaoke).put("color", c.color ?: org.json.JSONObject.NULL).put("hi", c.highlight ?: org.json.JSONObject.NULL).put("font", c.font.name).put("box", c.box).put("english", c.english).put("bg", c.background ?: org.json.JSONObject.NULL)

    fun caption(o: org.json.JSONObject?): CaptionLook = o?.let { c ->
        CaptionLook(
            CaptionKind.entries.firstOrNull { it.name == c.optString("kind") } ?: CaptionKind.STYLE,
            c.optDouble("size", 1.0).toFloat(),
            if (c.isNull("y") || !c.has("y")) null else c.getDouble("y").toFloat(),
            c.optBoolean("karaoke", true),
            color = if (c.isNull("color") || !c.has("color")) null else c.getInt("color"),
            highlight = if (c.isNull("hi") || !c.has("hi")) null else c.getInt("hi"),
            font = FontChoice.entries.firstOrNull { it.name == c.optString("font") } ?: FontChoice.STYLE,
            box = c.optBoolean("box"),
            english = c.optBoolean("english"),
            background = if (c.isNull("bg") || !c.has("bg")) null else c.getInt("bg"),
        )
    } ?: CaptionLook()

    fun transition(t: Transition): org.json.JSONObject = org.json.JSONObject().put("kind", t.kind.name).put("length", t.length.name).put("ms", t.customMs ?: org.json.JSONObject.NULL).apply { if (t.byHand) put("hand", true) }

    fun transition(o: org.json.JSONObject): Transition = Transition(
        TransitionKind.entries.firstOrNull { it.name == o.optString("kind") } ?: TransitionKind.STYLE,
        TransitionLength.entries.firstOrNull { it.name == o.optString("length") } ?: TransitionLength.NORMAL,
        if (o.isNull("ms") || !o.has("ms")) null else o.getLong("ms").coerceIn(100, 2_000),
        o.optBoolean("hand"),
    )
}

/** Caption styles: any style's on any vibe ("Style" = the vibe's own). New ones are added at the end. */
enum class CaptionKind(val label: String) { STYLE("Style"), PUNCH("Poster"), SERIF("Serif"), LABEL("Label"), CHAT("Chat"), PLAIN("Plain"), CLEAN("Clean"), TYPE("Type"), STRIP("Strip"), DASH("Dash") }

/** Stickers: live ride numbers, emoji, and callouts. */
/** [CARD] is one of the Share page's ride cards (its design's name in [StickerItem.text]), drawn over the whole frame. */
enum class StickerKind(val label: String) { SPEED("Speed"), LEAN("Lean"), EMOJI("Emoji"), ARROW("Arrow"), CIRCLE("Circle"), CARD("Ride card") }

/** A sticker on the video from [startMs] to [endMs], centred at [x], [y], [size] times normal, turned [rotation]°; [text] is the emoji. */
data class StickerItem(
    val id: String,
    val kind: StickerKind,
    val startMs: Long,
    val endMs: Long,
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val size: Float = 1f,
    val rotation: Float = 0f,
    val text: String = "",
    /** Hidden by the rider: kept on the timeline, left out of the preview and the made video. */
    val hidden: Boolean = false,
    /** Its row in the stack ([StudioPlan.rows]); null until placed. */
    val row: String? = null,
    /** Points: where it is, its size and turn over time ([ItemPoints]). */
    val keys: List<ItemKey> = emptyList(),
)

/** How a layer's corners are cut. */
enum class LayerShape(val label: String) { RECT("Square"), ROUNDED("Rounded"), CIRCLE("Circle") }

/**
 * Where a layer is at [atMs] (ms from the layer's start): its centre (0..1 of the frame), width
 * (0..1), turn (degrees) and [opacity]; [ease]: how it moves on to the next.
 */
data class LayerKey(val atMs: Long, val cx: Float, val cy: Float, val w: Float, val rotation: Float = 0f, val opacity: Float = 1f, val ease: Ease = Ease.SMOOTH)

/**
 * A video over the main clips (picture-in-picture, a split half, a stack): [inMs] into its clip,
 * shown from [startMs] (Reel time) for [durMs]. Centre [cx], [cy] and width [w] are fractions of
 * the frame; [aspect] is its width over height. [keys] move or zoom it over time.
 */
data class LayerItem(
    val id: String,
    val bit: Bit,
    val inMs: Long,
    val startMs: Long,
    val durMs: Long,
    val cx: Float = 0.30f,
    val cy: Float = 0.22f,
    val w: Float = 0.42f,
    val aspect: Float = 9f / 16f,
    val rotation: Float = 0f,
    val shape: LayerShape = LayerShape.ROUNDED,
    val opacity: Float = 1f,
    val border: Boolean = true,
    /** Its own sound, 0 = muted (the default: the main clip's sound plays). */
    val volume: Float = 0f,
    val keys: List<LayerKey> = emptyList(),
    /** Hidden by the rider: kept on the timeline, left out of the preview and the made video (and its sound). */
    val hidden: Boolean = false,
    /** Its own adjustments (light, colour…); null = none. */
    val adjust: Adjust? = null,
    /** Its row in the stack ([StudioPlan.rows]); null until placed. */
    val row: String? = null,
) {
    val endMs: Long get() = startMs + durMs
}

/** The sound tracks of the edit. */
enum class TrackKind(val label: String) {
    CLIPS("Clip sound"), DETACHED("Detached sound"), ENGINE("Engine"), VOICE_OVER("Voice-over"), MUSIC("Music"), LAYERS("Layer sound"),
}

/** A volume point on a sound: [atMs] from its start, [level] 0..1.5; [ease]: how the line reaches the next point. */
data class VolumePoint(val atMs: Long, val level: Float, val ease: Ease = Ease.LINEAR)

/** How a volume line goes from one point to the next. */
enum class Ease(val label: String) {
    LINEAR("Linear"), SMOOTH("Ease in-out"), IN("Ease in"), OUT("Ease out"), HOLD("Hold");

    /** [u] 0..1 along the way → 0..1 of the change. */
    fun of(u: Float): Float {
        val x = u.coerceIn(0f, 1f)
        return when (this) {
            LINEAR -> x
            SMOOTH -> x * x * (3 - 2 * x)
            IN -> x * x
            OUT -> 1 - (1 - x) * (1 - x)
            HOLD -> if (x < 1f) 0f else 1f
        }
    }
}

/** A volume line: its level at a moment, and the line kept right when the sound is cut or trimmed. */
object VolumeCurve {
    /** The line's level [ms] in (1 when there are no points; flat before the first and after the last). */
    fun at(curve: List<VolumePoint>, ms: Long): Float = when {
        curve.isEmpty() -> 1f
        ms <= curve.first().atMs -> curve.first().level
        ms >= curve.last().atMs -> curve.last().level
        else -> {
            val b = curve.indexOfFirst { it.atMs >= ms }
            val p1 = curve[b - 1]
            val p2 = curve[b]
            // The point's ease decides how the line gets to the next one.
            p1.level + (p2.level - p1.level) * p1.ease.of((ms - p1.atMs).toFloat() / (p2.atMs - p1.atMs).coerceAtLeast(1))
        }
    }

    /**
     * The part of the line from [from] to [to], starting at 0: the points inside, plus a point at
     * each new end where the line went on past it, so the level there stays what it was.
     */
    fun cut(curve: List<VolumePoint>, from: Long, to: Long): List<VolumePoint> {
        if (curve.isEmpty() || to <= from) return emptyList()
        val inside = curve.filter { it.atMs in from..to }.map { it.copy(atMs = it.atMs - from) }
        val before = curve.lastOrNull { it.atMs < from }
        val start = if (before != null && inside.firstOrNull()?.atMs != 0L) VolumePoint(0, at(curve, from), before.ease) else null
        val end = if (curve.last().atMs > to && inside.lastOrNull()?.atMs != to - from) VolumePoint(to - from, at(curve, to), Ease.LINEAR) else null
        return listOfNotNull(start) + inside + listOfNotNull(end)
    }

    /** Every point [byMs] later (earlier when negative). */
    fun shift(curve: List<VolumePoint>, byMs: Long): List<VolumePoint> = curve.map { it.copy(atMs = it.atMs + byMs) }

    /** A point at [atMs] (one within 100 ms gives way), the line in order. */
    fun add(curve: List<VolumePoint>, atMs: Long, level: Float, ease: Ease, durMs: Long): List<VolumePoint> {
        val t = atMs.coerceIn(0, durMs)
        return (curve.filter { kotlin.math.abs(it.atMs - t) > 100 } + VolumePoint(t, level.coerceIn(0f, 1.5f), ease)).sortedBy { it.atMs }
    }

    /** Point [k] moved to [atMs] and [level], the line in order. */
    fun move(curve: List<VolumePoint>, k: Int, atMs: Long, level: Float, durMs: Long): List<VolumePoint> {
        val p = curve.getOrNull(k) ?: return curve
        return (curve.filterIndexed { j, _ -> j != k } + p.copy(atMs = atMs.coerceIn(0, durMs), level = level.coerceIn(0f, 1.5f))).sortedBy { it.atMs }
    }
}

/** The shape of a fade in or out. */
enum class FadeShape(val label: String) {
    LINEAR("Linear"), SMOOTH("Smooth"), FAST("Fast");

    fun of(u: Float): Float {
        val x = u.coerceIn(0f, 1f)
        return when (this) { LINEAR -> x; SMOOTH -> x * x * (3 - 2 * x); FAST -> 1 - (1 - x) * (1 - x) }
    }
}

/**
 * A sound on its own track: [inMs] into [bit]'s clip (or its engine file), played from [startMs]
 * (Reel time) for [durMs]. A detached clip sound can run past its cut (J and L cuts).
 */
data class AudioItem(
    val id: String,
    val kind: TrackKind,
    val bit: Bit,
    val inMs: Long,
    val startMs: Long,
    val durMs: Long,
    val volume: Float = 1f,
    val fadeInMs: Long = 0,
    val fadeOutMs: Long = 0,
    val fadeShape: FadeShape = FadeShape.LINEAR,
    /** The engine mic's file for the clip (two-mic recording); null = the clip's own sound. */
    val file: String? = null,
    val curve: List<VolumePoint> = emptyList(),
    /** A song or sound from the phone: its name, shown on its row; null for the clips' own sounds. */
    val name: String? = null,
    /**
     * Engine sound: what to do with each horn or bump in it (by where it starts in the source,
     * ms). Not listed = the default, [NoiseChoice.REDUCE] (horns turned down, bumps softened).
     */
    val noise: Map<Long, NoiseChoice> = emptyMap(),
    /** Audio FX on this sound (null: none). */
    val fx: SoundFx? = null,
) {
    val endMs: Long get() = startMs + durMs
}

/** A horn or bump in the engine sound: turned down (the default), silenced there, or left as it is. */
enum class NoiseChoice { REDUCE, MUTE, KEEP }

/** The engine mic's Clean by default (0..1). */
const val ENGINE_CLEAN = 0.5f

/** The mixer: each track's volume, muted tracks, a soloed one, and the voice clean-up. */
data class TrackMix(
    val volumes: Map<TrackKind, Float> = emptyMap(),
    val muted: Set<TrackKind> = emptySet(),
    val solo: TrackKind? = null,
    /** Music and engine dip while you talk. */
    val duck: Boolean = true,
    /** The old "Clean up my voice" (a low cut); read from older Reels and turned into [reelClean] ([ReelClean.upgrade]). */
    val cleanVoice: Boolean = false,
    /** Clean for the whole Reel, on for new Reels ([ReelClean]); its strength on the voice ([CleanStrength]'s amount) and on the engine, 0..1. */
    val reelClean: Boolean = true,
    val voiceClean: Float = CleanStrength.NORMAL.amount,
    /** Half of the voice taken out of the engine mic: all of it warbles the exhaust note. */
    val engineClean: Float = ENGINE_CLEAN,
) {
    fun volume(k: TrackKind): Float = volumes[k] ?: 1f

    /** What the track actually plays at, after mute and solo. */
    fun gain(k: TrackKind): Float = when {
        solo != null && solo != k -> 0f
        k in muted -> 0f
        else -> volume(k)
    }
}

/** A marker the rider dropped while watching, at [atMs] (Reel time). */
data class Marker(val id: String, val atMs: Long, val label: String = "")

/** A stretch the rider tagged as "at the redline" (Reel time): it lights up whatever the engine sound says. */
data class RedlineTag(val id: String, val startMs: Long, val endMs: Long)

data class StudioPlan(
    val segments: List<Segment>,
    val vibe: Vibe,
    val texts: List<TextItem> = emptyList(),
    val layers: List<LayerItem> = emptyList(),
    val audio: List<AudioItem> = emptyList(),
    val mix: TrackMix = TrackMix(),
    val markers: List<Marker> = emptyList(),
    val captionLook: CaptionLook = CaptionLook(),
    val stickers: List<StickerItem> = emptyList(),
    val redlines: List<RedlineTag> = emptyList(),
    /** The title and series label are texts on the timeline (editable), not drawn on the first clip by the style. */
    val openerLifted: Boolean = false,
    /** The title shown over the first clip for this long (its back is the ride); 0 = none, or a title card of its own. */
    val titleOverMs: Long = 0L,
    /** Where the cutout's row sits among [CutRow]s: the rows from here down go behind the rider ([CutRow.entries.size] = none). */
    val cutoutRow: Int = 3,
    /** Adjustment blocks: picture adjustments over a stretch of the Reel (or all of it). */
    val adjusts: List<AdjustItem> = emptyList(),
    /** The Sound card: voice and engine lines, fades, what dips under the voice. */
    val sound: SoundShape = SoundShape(),
    /** The style asks for the title behind the rider on the first clip: offered once Studio finds the rider ([StyleCutouts]). */
    val offerBehind: Boolean = false,
    /** The timeline's stack, front first ([Stack]); empty for Reels made before it ([Stack.legacy]). */
    val rows: List<StackRow> = emptyList(),
) {
    val totalMs: Long = segments.sumOf { it.durMs }
    /** The clips the rider chose (the loop tail and the flash-forward teaser are not among them). */
    val clips: List<ClipSegment> get() = segments.filterIsInstance<ClipSegment>().filter { !it.tail && !it.teaser }

    fun startOf(i: Int): Long = segments.take(i).sumOf { it.durMs }

    /** The plan as it plays: hidden layers, text and stickers left out. */
    fun shown(): StudioPlan =
        if (layers.none { it.hidden } && texts.none { it.hidden } && stickers.none { it.hidden } && adjusts.none { it.hidden }) this
        else copy(layers = layers.filter { !it.hidden }, texts = texts.filter { !it.hidden }, stickers = stickers.filter { !it.hidden }, adjusts = adjusts.filter { !it.hidden })

    /** Composition-time ranges where the rider is talking (the music dips there). */
    fun talkingRanges(): List<LongRange> {
        val out = ArrayList<LongRange>()
        segments.forEachIndexed { i, s ->
            if (s is ClipSegment) {
                val t0 = startOf(i)
                s.lines.forEach { l -> out += (t0 + l.startMs - 200).coerceAtLeast(t0)..(t0 + l.endMs + 300).coerceAtMost(t0 + s.durMs) }
            }
        }
        return out
    }
}

/** Picks and orders bits into a Reel. Pure: no Android, so it's unit-tested. */
object StudioPlanner {
    const val INTRO_MS = 2_000L
    const val OUTRO_MS = 1_500L
    /** The loop tail: the hook's first split second, again. */
    const val TAIL_MS = 600L
    /** The flash-forward teaser at the start. */
    const val TEASER_MS = 1_200L
    /** A talking bit is at most this long; longer speech is split into more bits. */
    const val MAX_BIT_MS = 8_000L
    private const val PAD_BEFORE = 300L
    private const val PAD_AFTER = 350L
    val LENGTHS = listOf(15, 30, 45, 60)

    /**
     * A clip's bits: its timed lines grouped into sentences of up to [MAX_BIT_MS] (a pause of
     * 1.5 s starts a new one), or, with no speech, [silentMs] of riding around [focusMs].
     */
    fun bitsOf(
        momentId: String,
        clipStartMillis: Long,
        clipDurationMs: Long,
        lines: List<CaptionLine>,
        speedAt: (Long) -> Double,
        focusMs: Long = clipDurationMs / 2,
        silentMs: Long = 4_000,
    ): List<Bit> {
        val said = lines.filter { it.text.isNotBlank() && it.endMs > it.startMs }.sortedBy { it.startMs }
        if (said.isEmpty()) {
            if (clipDurationMs < 1_500) return emptyList()
            val len = silentMs.coerceAtMost(clipDurationMs)
            val a = (focusMs - len / 2).coerceIn(0, clipDurationMs - len)
            return listOf(Bit("$momentId#0", momentId, clipDurationMs, a, a + len, clipStartMillis + a, emptyList(), speedAt(clipStartMillis + a), 1f))
        }
        val groups = ArrayList<MutableList<CaptionLine>>()
        for (l in said) {
            val g = groups.lastOrNull()
            if (g != null && l.startMs - g.last().endMs < 1_500 && l.endMs - g.first().startMs <= MAX_BIT_MS) g += l else groups += mutableListOf(l)
        }
        return groups.mapIndexed { i, g ->
            val a = (g.first().startMs - PAD_BEFORE).coerceAtLeast(0)
            val b = (g.last().endMs + PAD_AFTER).coerceAtMost(clipDurationMs)
            Bit(
                id = "$momentId#$i",
                momentId = momentId,
                clipDurationMs = clipDurationMs,
                inMs = a,
                outMs = b,
                atMillis = clipStartMillis + a,
                lines = g.map { it.copy(startMs = it.startMs - a, endMs = it.endMs - a) },
                speedKmh = speedAt(clipStartMillis + a),
                punch = guessPunch(g),
            )
        }
    }

    /** The app's own guess when Gemini isn't there: short, loud, numbers, exclamations. */
    fun guessPunch(lines: List<CaptionLine>): Float {
        val text = lines.joinToString(" ") { it.text }
        var p = 3f
        if ('!' in text) p += 1.5f
        if (text.any { it.isDigit() }) p += 1f
        if (Regex("speed|sixty|seventy|eighty|fast|mast|full|bhai|yaar|wow", RegexOption.IGNORE_CASE).containsMatchIn(text)) p += 1f
        val words = text.split(Regex("\\s+")).size
        if (words in 3..10) p += 1f
        return p.coerceAtMost(9f)
    }

    /** How long a bit plays: speech to the end of its sentence on the beat; riding for a few beats. */
    fun durationOf(b: Bit, vibe: Vibe, shake: Double, beatMs: Long = vibe.beatMs): Long {
        val beat = beatMs
        if (b.talking) {
            val need = b.lines.last().endMs + PAD_AFTER
            val d = ceil(need.toDouble() / beat).toLong() * beat
            return d.coerceAtMost(b.clipDurationMs - b.inMs).coerceAtLeast(minOf(beat * 2, b.clipDurationMs - b.inMs))
        }
        val beats = (vibe.beats * (0.75 + shake * 0.5)).roundToLong().coerceAtLeast(2)
        return (beats * beat).coerceAtMost(b.clipDurationMs - b.inMs)
    }

    /** Lengths worth offering: the ones the bits can mostly fill (always at least the shortest). */
    fun lengthsFor(bits: List<Bit>, vibe: Vibe): List<Int> {
        val footage = bits.sumOf { durationOf(it, vibe, 0.5) }
        val ok = LENGTHS.filter { L -> footage >= (L * 1000 - INTRO_MS - OUTRO_MS) * 0.75 }
        return ok.ifEmpty { LENGTHS.take(1) }
    }

    /**
     * The Reel: the best bits that fit, the hook first, then the ride in order. With a [story]
     * (bit ids Gemini grouped as one idea) those bits come first; an [ending] (a sign-off) goes last.
     */
    fun plan(bits: List<Bit>, o: StudioOptions, story: List<String> = emptyList(), ending: String? = null): StudioPlan {
        val r = java.util.Random(o.seed.toLong() * 7919 + o.vibe.ordinal)
        val beat = o.bpm?.takeIf { it in 50..200 }?.let { 60_000L / it } ?: o.vibe.beatMs
        val shakes = bits.associate { it.id to r.nextDouble() }
        var room = o.lengthSec * 1000L - (if (o.introOn) INTRO_MS else 0) - (if (o.outro) OUTRO_MS else 0) - (if (o.loopEnd) TAIL_MS else 0) -
            (if (o.teaser) TEASER_MS else 0)
        val inStory = story.toSet()
        val ranked = bits.map {
            it to it.punch + it.speedKmh / 40 + shakes.getValue(it.id) * (if (o.seed > 1 && story.isEmpty()) 2.5 else 1.0) +
                (if (it.id in inStory) 100 else 0) + (if (it.id == ending) 50 else 0)
        }.sortedByDescending { it.second }
        data class Pick(val b: Bit, val d: Long)
        val picked = ArrayList<Pick>()
        for ((b, _) in ranked) {
            val d = durationOf(b, o.vibe, shakes.getValue(b.id), beat)
            if (d <= 0 || d > room) continue
            // Never the same seconds twice (clips filmed back to back overlap).
            if (picked.any { p -> b.atMillis < p.b.atMillis + p.d && b.atMillis + d > p.b.atMillis }) continue
            picked += Pick(b, d)
            room -= d
            if (room < beat * 2) break
        }
        if (picked.isEmpty()) return StudioPlan(emptyList(), o.vibe)
        val end = picked.firstOrNull { it.b.id == ending && picked.size > 1 }
        val hook = (picked - setOfNotNull(end)).maxBy { it.b.punch + (if (it.b.id in inStory) 0.01f else 0f) }
        val middle = picked.filter { it !== hook && it !== end }.sortedBy { it.b.atMillis }
        val order = if (o.vibe == Vibe.VLOG) (picked - setOfNotNull(end)).sortedBy { it.b.atMillis } + listOfNotNull(end) else listOf(hook) + middle + listOfNotNull(end)
        val segs = ArrayList<Segment>()
        if (o.introOn) segs += TitleSegment(INTRO_MS)
        // A flash of the fastest later moment (the one case a clip shows twice); then it plays in its place.
        if (o.teaser && order.size >= 3) {
            val t = order.drop(1).maxBy { it.b.speedKmh + it.b.punch }
            val d = TEASER_MS.coerceAtMost(t.d)
            segs += ClipSegment(t.b, t.b.inMs + (t.d - d) / 2, d, emptyList(), hook = false, teaser = true)
        }
        order.forEach { p -> segs += ClipSegment(p.b, p.b.inMs, p.d, p.b.lines, hook = p === order.first()) }
        if (o.outro) segs += StatsSegment(OUTRO_MS)
        if (o.loopEnd) {
            val first = segs.filterIsInstance<ClipSegment>().first()
            segs += ClipSegment(first.bit, first.inMs, TAIL_MS.coerceAtMost(first.durMs), emptyList(), hook = false, tail = true)
        }
        return Cards.settle(StudioPlan(segs, o.vibe), Cards.back(o))
    }

    // ---- edits ------------------------------------------------------------------------------

    /** Moves a clip's start or end by [deltaMs], keeping its captions where they were said. */
    fun nudge(plan: StudioPlan, index: Int, startDelta: Long, endDelta: Long): StudioPlan {
        val s = (plan.segments.getOrNull(index) as? ClipSegment)?.takeIf { !it.tail && !it.teaser } ?: return plan
        val newIn = (s.inMs + startDelta).coerceIn(0, s.inMs + s.durMs - 1_000)
        val shift = newIn - s.inMs
        val newDur = (s.durMs - shift + endDelta).coerceIn(1_000, s.bit.clipDurationMs - newIn)
        val lines = s.lines.map { it.copy(startMs = it.startMs - shift, endMs = it.endMs - shift) }.filter { it.endMs > 0 && it.startMs < newDur }
        return plan.copy(segments = plan.segments.toMutableList().also { it[index] = s.copy(inMs = newIn, durMs = newDur, lines = lines) })
    }

    /** Replaces a clip's words with [text], spread over the time the old words took. */
    fun setText(plan: StudioPlan, index: Int, text: String): StudioPlan {
        val s = plan.segments.getOrNull(index) as? ClipSegment ?: return plan
        val t = text.trim()
        val a = s.lines.firstOrNull()?.startMs ?: 300
        val b = s.lines.lastOrNull()?.endMs ?: (s.durMs - 300).coerceAtLeast(a + 800).coerceAtMost(a + 2_500)
        val lines = if (t.isEmpty()) emptyList() else listOf(CaptionLine(a, b, t))
        return plan.copy(segments = plan.segments.toMutableList().also { it[index] = s.copy(lines = lines) })
    }

    fun move(plan: StudioPlan, index: Int, by: Int): StudioPlan {
        val j = index + by
        val segs = plan.segments.toMutableList()
        val a = segs.getOrNull(index) as? ClipSegment
        val b = segs.getOrNull(j) as? ClipSegment
        if (a == null || b == null || a.tail || b.tail || a.teaser || b.teaser) return plan
        segs[index] = b.copy(hook = a.hook)
        segs[j] = a.copy(hook = b.hook)
        return retail(plan.copy(segments = segs))
    }

    fun remove(plan: StudioPlan, index: Int): StudioPlan {
        val s = plan.segments.getOrNull(index) as? ClipSegment
        if (plan.clips.size <= 1 || s == null || s.tail) return plan
        val segs = plan.segments.toMutableList().also { it.removeAt(index) }
        // A teaser of a clip that's gone would show something the Reel never gets to.
        if (!s.teaser) segs.removeAll { it is ClipSegment && it.teaser && it.bit.id == s.bit.id }
        // The next clip opens the Reel if the hook went.
        if (s.hook) segs.indexOfFirst { it is ClipSegment }.takeIf { it >= 0 }?.let { segs[it] = (segs[it] as ClipSegment).copy(hook = true) }
        return retail(plan.copy(segments = segs))
    }

    /** Swaps a clip for the unused bit filmed nearest to it. */
    fun swap(plan: StudioPlan, index: Int, bits: List<Bit>): StudioPlan {
        val s = (plan.segments.getOrNull(index) as? ClipSegment)?.takeIf { !it.tail && !it.teaser } ?: return plan
        val used = plan.clips.map { it.bit.id }.toSet()
        val alt = bits.filter { it.id !in used && it.fromRide == null }.minByOrNull { kotlin.math.abs(it.atMillis - s.bit.atMillis) } ?: return plan
        val seg = ClipSegment(alt, alt.inMs, durationOf(alt, plan.vibe, 0.5), alt.lines, s.hook)
        return retail(plan.copy(segments = plan.segments.toMutableList().also { it[index] = seg }))
    }

    /** Adds a bit (e.g. from another ride) as the last clip, before the stats. */
    fun add(plan: StudioPlan, bit: Bit): StudioPlan {
        if (plan.clips.any { it.bit.id == bit.id }) return plan
        val segs = plan.segments.toMutableList()
        val at = segs.indexOfLast { it is ClipSegment && !it.tail } + 1
        segs.add(at, ClipSegment(bit, bit.inMs, durationOf(bit, plan.vibe, 0.5), bit.lines, hook = plan.clips.isEmpty()))
        return retail(plan.copy(segments = segs))
    }

    /** Keeps the loop tail showing whatever opens the Reel now. */
    private fun retail(plan: StudioPlan): StudioPlan {
        val i = plan.segments.indexOfFirst { it is ClipSegment && it.tail }
        if (i < 0) return plan
        val first = plan.clips.firstOrNull() ?: return plan
        val segs = plan.segments.toMutableList()
        segs[i] = ClipSegment(first.bit, first.inMs, TAIL_MS.coerceAtMost(first.durMs), emptyList(), hook = false, tail = true)
        return plan.copy(segments = segs)
    }
}

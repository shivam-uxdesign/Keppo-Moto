package com.ridetrack.app.studio

import org.json.JSONArray
import org.json.JSONObject
import kotlin.random.Random

/**
 * A style: the full recipe for how a piece looks, sounds and moves. [base] is the built-in look
 * it grows from (fonts, graphics, the camera's moves); everything else is on top.
 */
data class StudioStyle(
    val id: String,
    val name: String,
    val base: Vibe,
    val builtIn: Boolean = false,
    val favourite: Boolean = false,
    /**
     * Built-in: which version of it the app ships (raise it when a built-in style is improved). On a
     * rider's change to a built-in, the version it was changed from. Unused on the rider's own styles.
     */
    val version: Int = 1,
    /** A line saying what it's like ("night ride, neon, punchy"). */
    val about: String = "",
    // Captions and text presets
    val captions: CaptionLook = CaptionLook(),
    val textLook: TextLook = TextLook.STYLE,
    val textColor: Int? = null,
    val textIn: TextAnim = TextAnim.FADE,
    val textOut: TextAnim = TextAnim.FADE,
    val textFont: FontChoice = FontChoice.STYLE,
    /** Text size (0.5–2× normal) and height (0 top … 1 bottom; null = where each text is). */
    val textSize: Float = 1f,
    val textY: Float? = null,
    // Transitions: which, and on every cut or only between sections
    val transition: Transition = Transition(),
    val everyCut: Boolean = false,
    // Pace: riding shots' length (0.6 fast … 1.5 slow)
    val pace: Float = 1f,
    // Camera: a push-in on the words that matter
    val punchIn: Boolean = false,
    // Colour on top of the base's look (or instead of it)
    val color: ClipColor = ClipColor(),
    // Graphics (speed, lean, title and stats cards, map, the mark) aren't part of a style: they're
    // overlays, chosen in one place (Style › On the video).
    // Sound
    val duck: Boolean = true,
    val cleanVoice: Boolean = false,
    /** Your brand kit (logo, handle, font) on the piece. */
    val brand: Boolean = false,
    /** The style's colour (ARGB); null = its own. */
    val accent: Int? = null,
    /**
     * The title goes behind the rider on the first clip: after a Reel is made, Studio looks for the
     * rider there and offers it (never puts it in on its own).
     */
    val titleBehind: Boolean = false,
) {
    /** In words, for Gemini choosing among the rider's styles. */
    fun describe(): String = buildString {
        append("\"$name\" (${base.label.lowercase()}")
        if (about.isNotBlank()) append("; $about")
        append("; ${captions.kind.label.lowercase()} captions")
        if (transition.kind != TransitionKind.STYLE) append("; ${transition.kind.label.lowercase()} cuts")
        if (pace < 0.9f) append("; fast") else if (pace > 1.15f) append("; slow")
        append(")")
    }
}

/** The rider's own fonts, colours, logo and handle, used by styles that turn the brand on. */
data class BrandKit(
    val handle: String = "",
    /** Paths of the uploaded logo (PNG) and font (TTF or OTF), kept in the app's files. */
    val logo: String? = null,
    val font: String? = null,
    val color: Int? = null,
) {
    val empty: Boolean get() = handle.isBlank() && logo == null && font == null && color == null
}

/** Built-in styles, applying a style to an edit, saving a Reel's look as one, and Shuffle. Pure, unit-tested. */
object Styles {
    val builtIns: List<StudioStyle> = listOf(
        // In the order the style swipe goes: Clean, Cinematic, Bold, Playful, Film, Editorial, Native.
        StudioStyle("vlog", "Clean", Vibe.VLOG, builtIn = true, about = "calm and precise, your voice leads"),
        StudioStyle("cine", "Cinematic", Vibe.CINE, builtIn = true, about = "slow, wide, film title", pace = 1.3f),
        StudioStyle("hype", "Bold", Vibe.HYPE, builtIn = true, about = "poster-size words, hard cuts", pace = 0.8f, punchIn = true),
        StudioStyle("chill", "Playful", Vibe.CHILL, builtIn = true, about = "friendly, round, a little pop", pace = 1.15f),
        StudioStyle("film", "Film", Vibe.FILM, builtIn = true, about = "analog, warm, shot on film", pace = 1.15f),
        StudioStyle("editorial", "Editorial", Vibe.EDITORIAL, builtIn = true, about = "printed, crafted, magazine"),
        StudioStyle("native", "Native", Vibe.NATIVE, builtIn = true, about = "like Instagram's own editor"),
        StudioStyle("speedtrap", "Speedtrap", Vibe.SPEEDTRAP, builtIn = true, about = "the bike's dash, the redline lights up", pace = 0.9f),
    )

    /**
     * The options a style sets: its look only (base, colour, brand kit). What's on the video (speed,
     * map, stats, title, the mark) is the rider's, per Reel and as their default, never the style's.
     */
    fun options(o: StudioOptions, s: StudioStyle): StudioOptions =
        o.copy(vibe = s.base, brand = s.brand, accent = s.accent, styleId = s.id, styleVersion = s.version)

    /** The built-in style with [v]'s look (what a Reel made before styles were kept counts as). */
    fun builtInFor(v: Vibe): StudioStyle? = builtIns.firstOrNull { it.base == v }

    /**
     * The Reels made in [s]: the ones that kept its id, and for a built-in also the older Reels in
     * its look that kept no style. Recently deleted ones aren't counted.
     */
    fun reelsOf(s: StudioStyle, reels: List<ReelProject>): List<ReelProject> = reels.filter { r ->
        r.deletedAt == null && (r.options.styleId == s.id || (r.options.styleId == null && s.builtIn && builtInFor(r.vibe)?.id == s.id))
    }

    /** [s] differs from its built-in original (ignoring favourite and the version it came from). */
    fun edited(s: StudioStyle): Boolean {
        val o = builtIns.firstOrNull { it.id == s.id } ?: return false
        return s.copy(favourite = o.favourite, version = o.version) != o
    }

    /** The rider changed built-in [s] and the app has since shipped a newer original. */
    fun originalUpdated(s: StudioStyle): Boolean {
        val o = builtIns.firstOrNull { it.id == s.id } ?: return false
        return edited(s) && o.version > s.version
    }

    /**
     * [plan] in style [s]: its captions, text, transitions, pace, camera, colour, stickers and
     * sound. [newId] names new stickers.
     */
    fun apply(plan: StudioPlan, s: StudioStyle, newId: () -> String): StudioPlan {
        var p = plan.copy(vibe = s.base, captionLook = s.captions.copy(english = s.captions.english || plan.captionLook.english), mix = plan.mix.copy(duck = s.duck, reelClean = plan.mix.reelClean || s.cleanVoice), offerBehind = s.titleBehind)
        // Text presets onto the timeline's text.
        p = p.copy(texts = p.texts.map { it.copy(look = s.textLook, color = s.textColor, animIn = s.textIn, animOut = s.textOut, font = s.textFont, size = s.textSize, y = s.textY ?: it.y) })
        // Pace: riding shots (no words) longer or shorter, within their clip.
        if (s.pace != 1f) {
            p.segments.indices.forEach { i ->
                val seg = p.segments[i] as? ClipSegment ?: return@forEach
                if (seg.tail || seg.still != null || seg.lines.isNotEmpty()) return@forEach
                p = TimelineEdits.trimEnd(p, i, kotlin.math.round(seg.durMs * s.pace - seg.durMs).toLong())
            }
        }
        // Transitions: on every cut, or only between the script's sections (plain cuts inside them).
        p = p.copy(
            segments = p.segments.mapIndexed { i, seg ->
                if (i == 0 || seg !is ClipSegment || seg.tail || seg.still != null) return@mapIndexed seg
                val prev = p.segments[i - 1] as? ClipSegment
                val between = prev == null || prev.section < 0 || prev.section != seg.section
                seg.copy(transition = if (s.everyCut || between) s.transition.takeIf { it.kind != TransitionKind.STYLE || s.everyCut } else null)
            },
        )
        // Colour and the camera.
        p = p.copy(segments = p.segments.map { seg -> if (seg is ClipSegment && !seg.tail) seg.copy(color = s.color) else seg })
        if (s.punchIn) p.segments.indices.forEach { i -> (p.segments[i] as? ClipSegment)?.takeIf { it.frame.isEmpty() && it.lines.isNotEmpty() && !it.tail }?.let { p = ClipTools.punchIn(p, i) } }
        // Speed and lean stickers are the rider's (On the video), not the style's: left as they are.
        return TimelineEdits.normalize(p)
    }

    /** "Save this Reel's look as a style": what [plan] and [o] do, as a new style called [name]. */
    fun fromReel(plan: StudioPlan, o: StudioOptions, id: String, name: String): StudioStyle {
        val clips = plan.clips
        val transitions = clips.drop(1).mapNotNull { it.transition }
        val common = transitions.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: Transition()
        val text = plan.texts.firstOrNull()
        return StudioStyle(
            id = id, name = name, base = plan.vibe,
            captions = plan.captionLook,
            textLook = text?.look ?: TextLook.STYLE, textColor = text?.color, textIn = text?.animIn ?: TextAnim.FADE, textOut = text?.animOut ?: TextAnim.FADE,
            textFont = text?.font ?: FontChoice.STYLE, textSize = text?.size ?: 1f, textY = text?.y,
            transition = common, everyCut = clips.size > 2 && transitions.size == clips.size - 1 && transitions.all { it == common },
            punchIn = clips.any { c -> c.frame.size >= 3 && c.frame.any { it.zoom > 1.05f } },
            color = clips.map { it.color }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: ClipColor(),
            duck = plan.mix.duck, cleanVoice = plan.mix.reelClean, brand = o.brand, accent = o.accent,
        )
    }

    /** Shuffle: a variation within the style (another transition, caption look, pace or colour). */
    fun shuffle(s: StudioStyle, seed: Int): StudioStyle {
        val r = Random(seed)
        val kinds = listOf(TransitionKind.STYLE, TransitionKind.WHIP, TransitionKind.ZOOM, TransitionKind.FLASH, TransitionKind.FADE, TransitionKind.GLITCH)
        val captions = listOf(CaptionKind.STYLE, CaptionKind.PLAIN, CaptionKind.PUNCH, CaptionKind.SERIF, CaptionKind.LABEL, CaptionKind.CHAT)
        return when (r.nextInt(4)) {
            0 -> s.copy(transition = s.transition.copy(kind = kinds.filter { it != s.transition.kind }.random(r)))
            1 -> s.copy(captions = s.captions.copy(kind = captions.filter { it != s.captions.kind }.random(r)))
            2 -> s.copy(pace = (s.pace + listOf(-0.2f, 0.2f).random(r)).coerceIn(0.6f, 1.5f))
            else -> s.copy(color = s.color.copy(warmth = (s.color.warmth + listOf(-0.2f, 0.2f).random(r)).coerceIn(-1f, 1f), saturation = (s.color.saturation + listOf(-0.15f, 0.15f).random(r)).coerceIn(-1f, 1f)))
        }
    }

    /** One part of [s] back to how [original] had it. */
    fun reset(s: StudioStyle, original: StudioStyle, part: StylePart): StudioStyle = when (part) {
        StylePart.CAPTIONS -> s.copy(captions = original.captions)
        StylePart.TEXT -> s.copy(
            textLook = original.textLook, textColor = original.textColor, textIn = original.textIn, textOut = original.textOut,
            textFont = original.textFont, textSize = original.textSize, textY = original.textY, titleBehind = original.titleBehind,
        )
        StylePart.TRANSITIONS -> s.copy(transition = original.transition, everyCut = original.everyCut)
        StylePart.PACE -> s.copy(pace = original.pace)
        StylePart.CAMERA -> s.copy(punchIn = original.punchIn)
        StylePart.COLOUR -> s.copy(color = original.color, accent = original.accent)
        StylePart.OVERLAYS -> s.copy(brand = original.brand)
        StylePart.SOUND -> s.copy(duck = original.duck, cleanVoice = original.cleanVoice)
    }
}

/** The parts of a style, one screen each in the style editor. */
enum class StylePart(val label: String) { CAPTIONS("Captions"), TEXT("Text"), TRANSITIONS("Transitions"), PACE("Pace"), CAMERA("Camera"), COLOUR("Colour"), OVERLAYS("Brand kit"), SOUND("Sound") }

/** Styles ↔ JSON (saved, backed up, shared as a code). Pure, unit-tested. */
object StyleJson {
    private const val CODE = "KEPPO-STYLE:"

    fun write(s: StudioStyle): JSONObject = JSONObject()
        .put("id", s.id).put("name", s.name).put("base", s.base.name).put("fav", s.favourite).put("about", s.about).put("version", s.version)
        .put("captions", LookJson.caption(s.captions))
        .put("textLook", s.textLook.name).put("textColor", s.textColor ?: JSONObject.NULL).put("textIn", s.textIn.name).put("textOut", s.textOut.name)
        .put("textFont", s.textFont.name).put("textSize", s.textSize.toDouble()).put("textY", s.textY?.toDouble() ?: JSONObject.NULL)
        .put("transition", s.transition.kind.name).put("transitionLength", s.transition.length.name).put("transitionMs", s.transition.customMs ?: JSONObject.NULL).put("everyCut", s.everyCut)
        .put("pace", s.pace.toDouble()).put("punchIn", s.punchIn)
        .put("color", JSONObject().put("exp", s.color.exposure.toDouble()).put("con", s.color.contrast.toDouble()).put("sat", s.color.saturation.toDouble()).put("warm", s.color.warmth.toDouble()).put("look", s.color.look))
        .put("duck", s.duck).put("clean", s.cleanVoice).put("brand", s.brand).put("accent", s.accent ?: JSONObject.NULL).put("titleBehind", s.titleBehind)

    fun read(o: JSONObject): StudioStyle? = runCatching {
        val base = Vibe.entries.firstOrNull { it.name == o.optString("base") } ?: Vibe.HYPE
        val cap = o.optJSONObject("captions")
        val col = o.optJSONObject("color")
        StudioStyle(
            id = o.getString("id"), name = o.optString("name").ifBlank { "My style" }.take(40), base = base, favourite = o.optBoolean("fav"), about = o.optString("about").take(120),
            version = o.optInt("version", 1),
            captions = LookJson.caption(cap),
            textLook = TextLook.entries.firstOrNull { it.name == o.optString("textLook") } ?: TextLook.STYLE,
            textColor = if (o.isNull("textColor") || !o.has("textColor")) null else o.getInt("textColor"),
            textIn = TextAnim.entries.firstOrNull { it.name == o.optString("textIn") } ?: TextAnim.FADE,
            textOut = TextAnim.entries.firstOrNull { it.name == o.optString("textOut") } ?: TextAnim.FADE,
            textFont = FontChoice.entries.firstOrNull { it.name == o.optString("textFont") } ?: FontChoice.STYLE,
            textSize = o.optDouble("textSize", 1.0).toFloat().coerceIn(0.5f, 2f),
            textY = if (o.isNull("textY") || !o.has("textY")) null else o.getDouble("textY").toFloat().coerceIn(0f, 1f),
            transition = Transition(
                TransitionKind.entries.firstOrNull { it.name == o.optString("transition") } ?: TransitionKind.STYLE,
                TransitionLength.entries.firstOrNull { it.name == o.optString("transitionLength") } ?: TransitionLength.NORMAL,
                if (o.isNull("transitionMs") || !o.has("transitionMs")) null else o.getLong("transitionMs").coerceIn(100, 2_000),
            ),
            everyCut = o.optBoolean("everyCut"),
            pace = o.optDouble("pace", 1.0).toFloat().coerceIn(0.6f, 1.5f),
            punchIn = o.optBoolean("punchIn"),
            color = col?.let { ClipColor(it.optDouble("exp", 0.0).toFloat(), it.optDouble("con", 0.0).toFloat(), it.optDouble("sat", 0.0).toFloat(), it.optDouble("warm", 0.0).toFloat(), it.optBoolean("look", true)) } ?: ClipColor(),
            // Older styles also held speedBadge/speedSticker/leanSticker/map/intro/outro/watermark: ignored now.
            duck = o.optBoolean("duck", true), cleanVoice = o.optBoolean("clean"), brand = o.optBoolean("brand"),
            accent = if (o.isNull("accent") || !o.has("accent")) null else o.getInt("accent"),
            titleBehind = o.optBoolean("titleBehind"),
        )
    }.getOrNull()

    fun writeAll(list: List<StudioStyle>): String = JSONArray().apply { list.forEach { put(write(it)) } }.toString()

    fun readAll(text: String): List<StudioStyle> = runCatching { JSONArray(text).let { a -> (0 until a.length()).mapNotNull { read(a.getJSONObject(it)) } } }.getOrDefault(emptyList())

    /** A style as a code to send to another rider. */
    fun code(s: StudioStyle): String = CODE + java.util.Base64.getEncoder().encodeToString(write(s.copy(favourite = false)).toString().toByteArray())

    /** A style from a code (pasted, maybe with other text around it); [id] is its new id here. */
    fun fromCode(text: String, id: String): StudioStyle? = runCatching {
        val start = text.indexOf(CODE)
        if (start < 0) return null
        val b64 = text.substring(start + CODE.length).trim().takeWhile { !it.isWhitespace() }
        read(JSONObject(String(java.util.Base64.getDecoder().decode(b64))))?.copy(id = id, favourite = false)
    }.getOrNull()

    /**
     * A style from Gemini's description (words or a reference video): JSON with the fields of
     * [write]; anything missing or unknown keeps the defaults.
     */
    fun fromGemini(reply: String, id: String): StudioStyle? = runCatching {
        val a = reply.indexOf('{')
        val b = reply.lastIndexOf('}')
        val o = JSONObject(reply.substring(a, b + 1))
        o.put("id", id)
        if (!o.has("base")) o.put("base", "HYPE")
        o.put("base", o.optString("base").uppercase().let { if (it == "CINEMATIC") "CINE" else it })
        if (o.has("captions") && o.opt("captions") is String) o.put("captions", JSONObject().put("kind", o.getString("captions").uppercase()))
        listOf("transition", "textLook", "textIn", "textOut").forEach { k -> if (o.has(k)) o.put(k, o.optString(k).uppercase().replace(' ', '_')) }
        read(o)
    }.getOrNull()

    /** What Gemini is asked to fill in for a style. */
    const val SCHEMA = """{"name":"short name","about":"a few words","base":"HYPE|CINE|CHILL|VLOG|FILM|EDITORIAL|NATIVE|SPEEDTRAP","captions":{"kind":"STYLE|PUNCH|SERIF|LABEL|CHAT|PLAIN|CLEAN|TYPE|STRIP|DASH","size":1.0,"karaoke":true},"textLook":"STYLE|PLAIN|OUTLINE|BOX|HAND","textColor":-10496,"textIn":"FADE|POP|TYPE|SLIDE|BOUNCE|NONE","textOut":"FADE|POP|TYPE|SLIDE|BOUNCE|NONE","transition":"STYLE|CUT|FADE|FLASH|ZOOM|WHIP|SLASH|SHUTTER|SUN|CARD|DIP|ZOOM_THROUGH|LIGHT_LEAK|TACH|GEAR|VISOR|MIRROR|EXHAUST|BLIP|SPLIT|BLUR|LUMA","transitionLength":"SHORT|NORMAL|LONG","everyCut":false,"pace":1.0,"punchIn":false,"color":{"exp":0.0,"con":0.0,"sat":0.0,"warm":0.0,"look":true},"duck":true}"""

    /** Asks Gemini for a style from the rider's words. */
    fun wordsPrompt(words: String): String =
        "You design video styles for a motorcycle rider's Reels and Shorts. Make a style for: \"${words.replace("\"", "'")}\". " +
            "Colours are ARGB ints. pace: 0.6 (fast cuts) to 1.5 (slow). color values -1..1 around 0. Reply with JSON only: $SCHEMA"

    /** Asks Gemini for a style that approximates the look and pace of the frames sent with it. */
    const val REFERENCE_PROMPT = "These are frames from a short video a motorcycle rider likes, in order (about a second apart). " +
        "Describe its look and pace as a video style they can use on their own clips: how fast it cuts, the captions and text, the colour, the transitions. " +
        "Colours are ARGB ints. pace: 0.6 (fast) to 1.5 (slow). color values -1..1 around 0. Reply with JSON only: $SCHEMA"
}

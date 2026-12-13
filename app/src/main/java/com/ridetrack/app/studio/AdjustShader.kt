package com.ridetrack.app.studio

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * The adjustments' pixels: one shader, written once ([BODY]) and run two ways so the preview
 * matches the made video: Media3 (GLSL, [AdjustEffect]) and the editor's preview (AGSL, Android 13+).
 */
object AdjustShader {
    /** The shader's numbers for [a], by uniform name (each 4 floats). */
    fun uniforms(a: Adjust): Map<String, FloatArray> {
        val h = a.hsl
        fun wheel(w: ColourWheel): FloatArray {
            val (r, g, b) = hueRgb(w.hue)
            val m = (r + g + b) / 3f
            val k = w.amount * 0.22f
            return floatArrayOf((r - m) * k, (g - m) * k, (b - m) * k, w.lum * 0.15f)
        }
        return mapOf(
            "uA" to floatArrayOf(a.brightness, a.contrast, a.exposure, a.saturation),
            "uB" to floatArrayOf(a.highlights, a.shadows, a.whites, a.blacks),
            "uC" to floatArrayOf(a.clarity, a.vibrance, a.temperature, a.tint),
            "uD" to floatArrayOf(a.sharpen, a.vignette, a.fade, a.noise),
            "uHue0" to floatArrayOf(h[0].hue, h[1].hue, h[2].hue, h[3].hue), "uHue1" to floatArrayOf(h[4].hue, h[5].hue, h[6].hue, h[7].hue),
            "uSat0" to floatArrayOf(h[0].sat, h[1].sat, h[2].sat, h[3].sat), "uSat1" to floatArrayOf(h[4].sat, h[5].sat, h[6].sat, h[7].sat),
            "uLum0" to floatArrayOf(h[0].lum, h[1].lum, h[2].lum, h[3].lum), "uLum1" to floatArrayOf(h[4].lum, h[5].lum, h[6].lum, h[7].lum),
            "uWs" to wheel(a.shadowWheel), "uWm" to wheel(a.midWheel), "uWh" to wheel(a.highlightWheel),
            "uE" to floatArrayOf(if (a.curved) 1f else 0f, 0f, 0f, 0f),
        )
    }

    /** A fully saturated colour at [hue] degrees, 0..1. */
    fun hueRgb(hue: Float): Triple<Float, Float, Float> {
        val h = ((hue % 360f) + 360f) % 360f / 60f
        val x = 1f - kotlin.math.abs(h % 2f - 1f)
        return when (h.toInt()) {
            0 -> Triple(1f, x, 0f); 1 -> Triple(x, 1f, 0f); 2 -> Triple(0f, 1f, x)
            3 -> Triple(0f, x, 1f); 4 -> Triple(x, 0f, 1f); else -> Triple(1f, 0f, x)
        }
    }

    /**
     * The adjustments on one pixel, in GLSL ES 1.0 (turned into AGSL for the preview). Needs:
     * S(offset px) → the picture's colour there; CRV(rgb) → through the curves; UV → 0..1 position;
     * ASPECT → width / height.
     */
    private const val BODY = """
uniform vec4 uA; uniform vec4 uB; uniform vec4 uC; uniform vec4 uD; uniform vec4 uE;
uniform vec4 uHue0; uniform vec4 uHue1; uniform vec4 uSat0; uniform vec4 uSat1; uniform vec4 uLum0; uniform vec4 uLum1;
uniform vec4 uWs; uniform vec4 uWm; uniform vec4 uWh;

float luma(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

vec3 rgb2hsv(vec3 c) {
  vec4 K = vec4(0.0, -1.0 / 3.0, 2.0 / 3.0, -1.0);
  vec4 p = mix(vec4(c.bg, K.wz), vec4(c.gb, K.xy), step(c.b, c.g));
  vec4 q = mix(vec4(p.xyw, c.r), vec4(c.r, p.yzx), step(p.x, c.r));
  float d = q.x - min(q.w, q.y);
  return vec3(abs(q.z + (q.w - q.y) / (6.0 * d + 1e-6)), d / (q.x + 1e-6), q.x);
}

vec3 hsv2rgb(vec3 c) {
  vec3 p = abs(fract(c.xxx + vec3(1.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0);
  return c.z * mix(vec3(1.0), clamp(p - 1.0, 0.0, 1.0), c.y);
}

float band(float h, float centre) {
  float d = abs(h - centre);
  d = min(d, 360.0 - d);
  return clamp(1.0 - d / 40.0, 0.0, 1.0);
}

vec3 adjust(vec3 c) {
  vec3 near = (S(vec2(1.0, 0.0)) + S(vec2(-1.0, 0.0)) + S(vec2(0.0, 1.0)) + S(vec2(0.0, -1.0))) * 0.25;
  // Noise reduction: smooth where neighbours are close (not across edges).
  float edge = smoothstep(0.02, 0.12, length(c - near));
  c = mix(c, near, uD.w * 0.8 * (1.0 - edge));
  // Sharpen: the difference from the neighbours, added back.
  c += (c - near) * uD.x * 1.6;
  // Clarity: local contrast against a wider ring, mostly in the mid-tones.
  if (uC.x != 0.0) {
    vec3 far = (S(vec2(7.0, 0.0)) + S(vec2(-7.0, 0.0)) + S(vec2(0.0, 7.0)) + S(vec2(0.0, -7.0))
      + S(vec2(5.0, 5.0)) + S(vec2(-5.0, 5.0)) + S(vec2(5.0, -5.0)) + S(vec2(-5.0, -5.0))) * 0.125;
    float l0 = luma(c);
    c += (c - far) * uC.x * 0.9 * (1.0 - abs(l0 - 0.5) * 1.4);
  }
  // Exposure (stops), brightness, contrast about mid-grey.
  c *= exp2(uA.z * 1.5);
  c += uA.x * 0.22;
  c = (c - 0.5) * (1.0 + uA.y * (uA.y > 0.0 ? 0.9 : 0.7)) + 0.5;
  // Tones by how light the pixel is.
  float l = clamp(luma(c), 0.0, 1.0);
  c += uB.x * 0.28 * smoothstep(0.45, 1.0, l);
  c += uB.y * 0.28 * (1.0 - smoothstep(0.0, 0.55, l));
  c += uB.z * 0.2 * smoothstep(0.7, 1.0, l);
  c += uB.w * 0.16 * (1.0 - smoothstep(0.0, 0.3, l));
  // White balance: warmer (orange) or cooler (blue); tint toward magenta or green.
  c += vec3(uC.z * 0.09, uC.z * 0.015 - uC.w * 0.07, -uC.z * 0.09) + vec3(uC.w * 0.035, 0.0, uC.w * 0.035);
  // Saturation; vibrance lifts the duller colours more.
  c = clamp(c, 0.0, 1.0);
  float mx = max(c.r, max(c.g, c.b));
  float mn = min(c.r, min(c.g, c.b));
  float sat = mx - mn;
  float s = (1.0 + uA.w) * (1.0 + uC.y * (1.0 - sat) * 1.2);
  l = luma(c);
  c = mix(vec3(l), c, max(s, 0.0));
  // HSL: each colour's hue, saturation and luminance.
  vec3 hsv = rgb2hsv(clamp(c, 0.0, 1.0));
  float h = hsv.x * 360.0;
  vec4 w0 = vec4(band(h, 0.0), band(h, 30.0), band(h, 60.0), band(h, 120.0));
  vec4 w1 = vec4(band(h, 180.0), band(h, 240.0), band(h, 270.0), band(h, 300.0));
  float tot = dot(w0, vec4(1.0)) + dot(w1, vec4(1.0));
  if (tot > 0.0) {
    w0 /= max(tot, 1.0); w1 /= max(tot, 1.0);
    float dh = dot(w0, uHue0) + dot(w1, uHue1);
    float ds = dot(w0, uSat0) + dot(w1, uSat1);
    float dl = dot(w0, uLum0) + dot(w1, uLum1);
    if (dh != 0.0 || ds != 0.0 || dl != 0.0) {
      hsv.x = fract(hsv.x + dh * 30.0 / 360.0 + 1.0);
      hsv.y = clamp(hsv.y * (1.0 + ds), 0.0, 1.0);
      hsv.z = clamp(hsv.z * (1.0 + dl * 0.45 * hsv.y), 0.0, 1.0);
      c = hsv2rgb(hsv);
    }
  }
  // Colour wheels: a tint (and lighter or darker) in the shadows, mid-tones and highlights.
  l = luma(c);
  float ws = 1.0 - smoothstep(0.0, 0.5, l);
  float wh = smoothstep(0.5, 1.0, l);
  float wm = clamp(1.0 - ws - wh, 0.0, 1.0);
  c += (uWs.rgb + uWs.a) * ws + (uWm.rgb + uWm.a) * wm + (uWh.rgb + uWh.a) * wh;
  c = clamp(c, 0.0, 1.0);
  // Tone curves.
  if (uE.x > 0.5) c = CRV(c);
  // Fade: lifted blacks, softer whites.
  c = mix(c, c * 0.82 + 0.12, uD.z);
  // Vignette: darker (or lighter) toward the corners.
  vec2 v = (UV - 0.5) * vec2(ASPECT, 1.0);
  float vig = smoothstep(0.3, 0.85, length(v) * 1.2);
  c = uD.y >= 0.0 ? c * (1.0 - uD.y * vig * 0.75) : c + (1.0 - c) * (-uD.y) * vig * 0.5;
  return clamp(c, 0.0, 1.0);
}
"""

    /** The shader for Media3. */
    val GLSL_FRAGMENT: String = """
precision highp float;
uniform sampler2D uTexSampler;
uniform sampler2D uLut;
uniform vec2 uPx;
varying vec2 vTexSamplingCoord;
vec3 S(vec2 d) { return texture2D(uTexSampler, vTexSamplingCoord + d * uPx).rgb; }
vec3 CRV(vec3 c) { return vec3(texture2D(uLut, vec2(c.r * 255.0 / 256.0 + 0.5 / 256.0, 0.5)).r, texture2D(uLut, vec2(c.g * 255.0 / 256.0 + 0.5 / 256.0, 0.5)).g, texture2D(uLut, vec2(c.b * 255.0 / 256.0 + 0.5 / 256.0, 0.5)).b); }
#define UV vTexSamplingCoord
#define ASPECT (uPx.y / uPx.x)
$BODY
void main() {
  vec4 c = texture2D(uTexSampler, vTexSamplingCoord);
  gl_FragColor = vec4(adjust(c.rgb), c.a);
}
"""

    /** The same shader for the preview (AGSL: no #define, so the names are written out). */
    val AGSL: String = """
uniform shader content;
uniform shader curve;
uniform float2 uSize;
float2 gXy;
vec3 S(vec2 d) { return vec3(content.eval(gXy + d).rgb); }
vec3 CRV(vec3 c) { return vec3(curve.eval(float2(c.r * 255.0 + 0.5, 0.5)).r, curve.eval(float2(c.g * 255.0 + 0.5, 0.5)).g, curve.eval(float2(c.b * 255.0 + 0.5, 0.5)).b); }
${BODY.replace("UV", "(gXy / uSize)").replace("ASPECT", "(uSize.x / uSize.y)")}
half4 main(float2 xy) {
  gXy = xy;
  half4 c = content.eval(xy);
  return half4(half3(adjust(vec3(c.rgb))), c.a);
}
"""
}

/**
 * The adjustments on the made video: [at] gives what applies at a frame (by its timestamp, in
 * µs), null where nothing does (the frame then passes through untouched).
 */
@UnstableApi
internal class AdjustEffect(private val at: (Long) -> Adjust?) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram = AdjustProgram(at)
}

@UnstableApi
private class AdjustProgram(private val at: (Long) -> Adjust?) : BaseGlShaderProgram(false, 1) {
    private val program: GlProgram = try {
        GlProgram(VERTEX, AdjustShader.GLSL_FRAGMENT).apply {
            setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
        }
    } catch (e: GlUtil.GlException) {
        throw VideoFrameProcessingException(e)
    }
    private var w = 1
    private var h = 1
    private var lutTex = 0
    private var lutFor: Map<CurveChannel, List<CurvePoint>>? = null

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        w = inputWidth; h = inputHeight
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            val a = at(presentationTimeUs) ?: Adjust.NONE
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            if (lutTex == 0 || lutFor != a.curves) loadLut(a)
            program.setSamplerTexIdUniform("uLut", lutTex, 1)
            program.setFloatsUniform("uPx", floatArrayOf(1f / w, 1f / h))
            AdjustShader.uniforms(a).forEach { (k, v) -> program.setFloatsUniform(k, v) }
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    /** The curves' table as a 256×1 texture (made again only when the curves change). */
    private fun loadLut(a: Adjust) {
        if (lutTex == 0) {
            val ids = IntArray(1)
            GLES20.glGenTextures(1, ids, 0)
            lutTex = ids[0]
        }
        val bytes = Adjusts.lut(a)
        val buf = ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).also { it.position(0) }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lutTex)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 256, 1, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
        lutFor = a.curves
    }

    override fun release() {
        super.release()
        try {
            program.delete()
            if (lutTex != 0) GLES20.glDeleteTextures(1, intArrayOf(lutTex), 0)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
    }

    companion object {
        const val VERTEX = """
attribute vec4 aFramePosition;
varying vec2 vTexSamplingCoord;
void main() {
  gl_Position = aFramePosition;
  vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
}
"""
    }
}

/** The adjustments on the editor's preview: the same shader where the phone runs them (Android 13+). */
internal object AdjustPreview {
    /** A shader to reuse while the editor is open (null before Android 13). */
    fun shader(): Any? = if (android.os.Build.VERSION.SDK_INT >= 33) runCatching { android.graphics.RuntimeShader(AdjustShader.AGSL) }.getOrNull() else null

    /** The picture effect for [a] on a [w]×[h] view; null when there's nothing to do or the phone can't. */
    fun effect(a: Adjust?, w: Float, h: Float, shader: Any?): android.graphics.RenderEffect? {
        if (a == null || a.plain || android.os.Build.VERSION.SDK_INT < 33 || shader !is android.graphics.RuntimeShader) return null
        AdjustShader.uniforms(a).forEach { (k, v) -> shader.setFloatUniform(k, v) }
        shader.setFloatUniform("uSize", w, h)
        val bytes = Adjusts.lut(a)
        val pixels = IntArray(256) { i -> (255 shl 24) or ((bytes[i * 4].toInt() and 0xFF) shl 16) or ((bytes[i * 4 + 1].toInt() and 0xFF) shl 8) or (bytes[i * 4 + 2].toInt() and 0xFF) }
        val bmp = android.graphics.Bitmap.createBitmap(pixels, 256, 1, android.graphics.Bitmap.Config.ARGB_8888)
        shader.setInputShader("curve", android.graphics.BitmapShader(bmp, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP))
        return android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content")
    }
}

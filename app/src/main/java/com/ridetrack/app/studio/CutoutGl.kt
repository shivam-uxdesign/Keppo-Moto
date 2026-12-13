package com.ridetrack.app.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PorterDuff
import android.opengl.GLES20
import android.opengl.GLUtils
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
import kotlin.math.abs

/** One frame's mask and where it sits on the made frame ([Cutouts.sourceMap]). */
internal class MaskFrame(val w: Int, val h: Int, val bytes: ByteArray, val map: FloatArray, val soft: Float = 0f)

/**
 * The cutout on the made video, in two steps. [CutoutMaskEffect] (after the picture is fitted to
 * the frame, before the camera moves it) puts the rider's mask in the picture's see-through
 * channel, so the camera, crop and looks carry it along. [CutoutLookEffect] (last, under the
 * graphics) changes what's behind the rider, draws the "behind" text there, and makes the picture
 * solid again.
 */
@UnstableApi
internal class CutoutMaskEffect(private val at: (Long) -> MaskFrame?) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram = CutMaskProgram(at)
}

@UnstableApi
internal class CutoutLookEffect(
    private val cut: Cutout,
    /** Draws the text that goes behind the rider at a frame (by its timestamp), on a clear canvas the frame's size. */
    private val behind: ((Canvas, Long) -> Unit)?,
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram = CutLookProgram(cut, behind)
}

@UnstableApi
private class CutMaskProgram(private val at: (Long) -> MaskFrame?) : BaseGlShaderProgram(false, 1) {
    private val program = cutGlProgram(FRAGMENT)
    private var tex = 0
    private var last: ByteArray? = null

    override fun configure(inputWidth: Int, inputHeight: Int): Size = Size(inputWidth, inputHeight)

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            val m = at(presentationTimeUs)
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            if (m != null) {
                if (tex == 0) tex = cutTexture()
                if (last !== m.bytes) {
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex)
                    GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
                    val buf = ByteBuffer.allocateDirect(m.bytes.size).order(ByteOrder.nativeOrder()).put(m.bytes).also { it.position(0) }
                    GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_LUMINANCE, m.w, m.h, 0, GLES20.GL_LUMINANCE, GLES20.GL_UNSIGNED_BYTE, buf)
                    last = m.bytes
                }
                program.setSamplerTexIdUniform("uMask", tex, 1)
                program.setFloatsUniform("uMapU", floatArrayOf(m.map[0], m.map[1], m.map[2]))
                program.setFloatsUniform("uMapV", floatArrayOf(m.map[3], m.map[4], m.map[5]))
                program.setFloatUniform("uOn", 1f)
                // One mask pixel, in the frame's own coordinates (the edge is refined at that reach).
                val mp = m.map
                program.setFloatsUniform("uStep", floatArrayOf(1f / maxOf(abs(mp[0]) * m.w, abs(mp[3]) * m.h, 1f), 1f / maxOf(abs(mp[1]) * m.w, abs(mp[4]) * m.h, 1f)))
                program.setFloatUniform("uSoft", m.soft)
            } else {
                // No mask for this frame: everything counts as the rider (nothing changes).
                program.setSamplerTexIdUniform("uMask", inputTexId, 1)
                program.setFloatsUniform("uMapU", floatArrayOf(1f, 0f, 0f))
                program.setFloatsUniform("uMapV", floatArrayOf(0f, 1f, 0f))
                program.setFloatUniform("uOn", 0f)
                program.setFloatsUniform("uStep", floatArrayOf(0f, 0f))
                program.setFloatUniform("uSoft", 0f)
            }
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        runCatching { program.delete(); if (tex != 0) GLES20.glDeleteTextures(1, intArrayOf(tex), 0) }
    }

    companion object {
        const val FRAGMENT = """
precision mediump float;
uniform sampler2D uTexSampler;
uniform sampler2D uMask;
uniform vec3 uMapU;
uniform vec3 uMapV;
uniform float uOn;
uniform vec2 uStep;
uniform float uSoft;
varying vec2 vTexSamplingCoord;
float maskAt(vec2 uv) {
  vec2 d = vec2(uv.x, 1.0 - uv.y);
  vec2 s = vec2(dot(uMapU, vec3(d, 1.0)), dot(uMapV, vec3(d, 1.0)));
  float inside = step(0.0, s.x) * step(s.x, 1.0) * step(0.0, s.y) * step(s.y, 1.0);
  return texture2D(uMask, s).r * inside;
}
void main() {
  vec2 uv = vTexSamplingCoord;
  vec4 c = texture2D(uTexSampler, uv);
  if (uOn < 0.5) { gl_FragColor = vec4(c.rgb, 1.0); return; }
  float m = maskAt(uv);
  // Near the outline: the mask's neighbours, each counted by how alike its colour is to this
  // pixel's, so the edge lands on the picture's own edge (helmet, shoulder, bars).
  if (m > 0.02 && m < 0.98) {
    float sum = 0.0;
    float wsum = 0.0;
    for (int j = -2; j <= 2; j++) {
      for (int i = -2; i <= 2; i++) {
        vec2 o = vec2(float(i), float(j));
        vec2 p = uv + o * uStep * 0.75;
        vec3 dc = texture2D(uTexSampler, p).rgb - c.rgb;
        float w = exp(-dot(dc, dc) * 40.0 - dot(o, o) / 4.5);
        sum += w * maskAt(p);
        wsum += w;
      }
    }
    m = sum / max(wsum, 0.0001);
  }
  // Sharp by default; the Edge slider widens it.
  float e = mix(0.06, 0.45, uSoft);
  m = smoothstep(0.5 - e, 0.5 + e, m);
  gl_FragColor = vec4(c.rgb, m);
}
"""
    }
}

@UnstableApi
private class CutLookProgram(private val cut: Cutout, private val behind: ((Canvas, Long) -> Unit)?) : BaseGlShaderProgram(false, 1) {
    private val program = cutGlProgram(FRAGMENT)
    private var w = 1
    private var h = 1
    private var textTex = 0
    private var bitmap: Bitmap? = null
    private var canvas: Canvas? = null

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        w = inputWidth; h = inputHeight
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            program.use()
            program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            var hasText = 0f
            if (behind != null) {
                val b = bitmap ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bitmap = it; canvas = Canvas(it) }
                val c = canvas!!
                c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                behind.invoke(c, presentationTimeUs)
                if (textTex == 0) textTex = cutTexture()
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, textTex)
                GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0)
                hasText = 1f
            }
            program.setSamplerTexIdUniform("uText", if (textTex != 0) textTex else inputTexId, 1)
            program.setFloatUniform("uHasText", hasText)
            program.setFloatUniform("uBg", cut.bg.ordinal.toFloat())
            val k = cut.colour
            program.setFloatsUniform("uInk", floatArrayOf(((k shr 16) and 0xFF) / 255f, ((k shr 8) and 0xFF) / 255f, (k and 0xFF) / 255f))
            program.setFloatsUniform("uPx", floatArrayOf(1f / w, 1f / h))
            program.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        runCatching { program.delete(); if (textTex != 0) GLES20.glDeleteTextures(1, intArrayOf(textTex), 0) }
        bitmap?.recycle()
    }

    companion object {
        // uBg: 0 keep, 1 blur, 2 dim, 3 black & white, 4 colour (CutoutBg order).
        const val FRAGMENT = """
precision mediump float;
uniform sampler2D uTexSampler;
uniform sampler2D uText;
uniform float uHasText;
uniform float uBg;
uniform vec3 uInk;
uniform vec2 uPx;
varying vec2 vTexSamplingCoord;
void main() {
  vec2 uv = vTexSamplingCoord;
  vec4 c = texture2D(uTexSampler, uv);
  float m = c.a;
  vec3 bg = c.rgb;
  if (uBg > 0.5 && uBg < 1.5) {
    vec3 acc = vec3(0.0);
    for (int i = 0; i < 16; i++) {
      float fi = float(i);
      float a = fi * 2.39996;
      float d = 18.0 * sqrt((fi + 0.5) / 16.0);
      acc += texture2D(uTexSampler, uv + vec2(cos(a), sin(a)) * d * uPx).rgb;
    }
    bg = acc / 16.0;
  } else if (uBg > 1.5 && uBg < 2.5) {
    bg = c.rgb * 0.35;
  } else if (uBg > 2.5 && uBg < 3.5) {
    bg = vec3(dot(c.rgb, vec3(0.2126, 0.7152, 0.0722)));
  } else if (uBg > 3.5) {
    bg = uInk;
  }
  // The text (drawn upright, rows from the top) over the background, then the rider over both.
  vec4 t = texture2D(uText, vec2(uv.x, 1.0 - uv.y)) * uHasText;
  bg = t.rgb + bg * (1.0 - t.a);
  gl_FragColor = vec4(mix(bg, c.rgb, m), 1.0);
}
"""
    }
}

@UnstableApi
private fun cutGlProgram(fragment: String): GlProgram = try {
    GlProgram(CUT_VERTEX, fragment).apply {
        setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
    }
} catch (e: GlUtil.GlException) {
    throw VideoFrameProcessingException(e)
}

private fun cutTexture(): Int {
    val ids = IntArray(1)
    GLES20.glGenTextures(1, ids, 0)
    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
    GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
    return ids[0]
}

private const val CUT_VERTEX = """
attribute vec4 aFramePosition;
varying vec2 vTexSamplingCoord;
void main() {
  gl_Position = aFramePosition;
  vTexSamplingCoord = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
}
"""

/**
 * The cutout on the editor's preview (Android 13+): the background look as a picture effect on
 * the clip, with the mask laid over it as the video shows it (filled into the view, uncut).
 */
internal object CutoutPreview {
    const val AGSL = """
uniform shader content;
uniform shader mask;
uniform float uBg;
uniform float3 uInk;
uniform float uStep;
uniform float uSoft;
half4 main(float2 xy) {
  half4 c = content.eval(xy);
  float m = mask.eval(xy).a;
  // The same edge as the made video: pulled onto the picture's own edges, then sharp.
  if (m > 0.02 && m < 0.98) {
    float sum = 0.0;
    float wsum = 0.0;
    for (int j = -2; j <= 2; j++) {
      for (int i = -2; i <= 2; i++) {
        float2 o = float2(float(i), float(j));
        float2 p = xy + o * uStep * 0.75;
        float3 dc = float3(content.eval(p).rgb) - float3(c.rgb);
        float w = exp(-dot(dc, dc) * 40.0 - dot(o, o) / 4.5);
        sum += w * mask.eval(p).a;
        wsum += w;
      }
    }
    m = sum / max(wsum, 0.0001);
  }
  float e = mix(0.06, 0.45, uSoft);
  m = smoothstep(0.5 - e, 0.5 + e, m);
  float3 bg = float3(c.rgb);
  if (uBg > 0.5 && uBg < 1.5) {
    float3 acc = float3(0.0);
    for (int i = 0; i < 16; i++) {
      float fi = float(i);
      float a = fi * 2.39996;
      float d = 14.0 * sqrt((fi + 0.5) / 16.0);
      acc += float3(content.eval(xy + float2(cos(a), sin(a)) * d).rgb);
    }
    bg = acc / 16.0;
  } else if (uBg > 1.5 && uBg < 2.5) {
    bg = float3(c.rgb) * 0.35;
  } else if (uBg > 2.5 && uBg < 3.5) {
    bg = float3(dot(float3(c.rgb), float3(0.2126, 0.7152, 0.0722)));
  } else if (uBg > 3.5) {
    bg = uInk;
  }
  return half4(half3(mix(bg, float3(c.rgb), m)), c.a);
}
"""

    fun shader(): Any? = if (android.os.Build.VERSION.SDK_INT >= 33) runCatching { android.graphics.RuntimeShader(AGSL) }.getOrNull() else null

    /** The mask as a see-through picture (rider solid). */
    fun bitmap(w: Int, h: Int, bytes: ByteArray): Bitmap {
        val px = IntArray(w * h) { i -> (bytes[i].toInt() and 0xFF) shl 24 }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Cuts the rider out of what's drawn under it: the mask's edge made as sharp as the video's ([soft] 0 sharp … 1 soft). */
    fun punch(soft: Float): android.graphics.Paint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT)
        // Alpha steepened round the middle: half-sure pixels become sure (wider when soft).
        val k = 1f / (2f * (0.06f + (0.45f - 0.06f) * soft.coerceIn(0f, 1f)))
        colorFilter = android.graphics.ColorMatrixColorFilter(floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, k, 127.5f * (1 - k)))
    }

    /** Where the mask goes on a [vw]×[vh] view showing the clip filled in (cropped at the sides or ends). */
    fun fill(mw: Int, mh: Int, vw: Float, vh: Float): android.graphics.Matrix {
        val k = maxOf(vw / mw, vh / mh)
        return android.graphics.Matrix().apply { setScale(k, k); postTranslate((vw - mw * k) / 2, (vh - mh * k) / 2) }
    }

    /** The effect for [cut] with [mask] on a [w]×[h] view; null when it changes nothing or the phone can't. */
    fun effect(cut: Cutout?, mask: Bitmap?, w: Float, h: Float, shader: Any?): android.graphics.RenderEffect? {
        if (cut == null || mask == null || cut.bg == CutoutBg.KEEP || android.os.Build.VERSION.SDK_INT < 33 || shader !is android.graphics.RuntimeShader) return null
        val s = android.graphics.BitmapShader(mask, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP)
        // Smooth between mask pixels (the default picks the nearest: a stepped edge).
        if (android.os.Build.VERSION.SDK_INT >= 33) s.filterMode = android.graphics.BitmapShader.FILTER_MODE_LINEAR
        s.setLocalMatrix(fill(mask.width, mask.height, w, h))
        shader.setFloatUniform("uStep", maxOf(w / mask.width, h / mask.height))
        shader.setFloatUniform("uSoft", cut.soft)
        shader.setInputShader("mask", s)
        shader.setFloatUniform("uBg", cut.bg.ordinal.toFloat())
        val k = cut.colour
        shader.setFloatUniform("uInk", ((k shr 16) and 0xFF) / 255f, ((k shr 8) and 0xFF) / 255f, (k and 0xFF) / 255f)
        return android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content")
    }
}

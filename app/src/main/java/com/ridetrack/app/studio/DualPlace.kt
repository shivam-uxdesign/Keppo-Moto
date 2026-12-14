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
import com.ridetrack.app.moments.DualLayout
import com.ridetrack.app.moments.DualMotion

/**
 * One camera of a both-camera clip with layout points, drawn where it is at each frame: its box
 * (sliding, growing, rounding between points), cropped to cover it and reframed, clear outside.
 * Output is the whole [outW]×[outH] frame, so the compositor lays the two cameras straight on
 * top of each other. On the top one ([top]), the other camera shows through where it should be
 * in front (a pop-up that becomes the full picture, say). Frame times are ms into the main clip.
 */
@UnstableApi
internal class DualPlace(
    private val camera: String,
    private val points: List<Pair<Long, DualLayout>>,
    private val shape: (Int, Float) -> Float,
    private val outW: Int,
    private val outH: Int,
    private val top: Boolean,
) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram = Program(camera, points, shape, outW, outH, top)

    /** What one frame of [camera] draws, in output pixels (y down); see [DualPlace]. */
    data class Frame(val box: FloatArray, val crop: FloatArray, val radius: Float, val border: Float, val hole: FloatArray?, val holeRadius: Float)

    companion object {
        /** [camera]'s frame at [ms] (a picture of [aspect] = width/height) in an [outW]×[outH] frame. */
        fun frame(points: List<Pair<Long, DualLayout>>, camera: String, ms: Long, aspect: Float, outW: Int, outH: Int, top: Boolean, shape: (Int, Float) -> Float = { _, f -> DualMotion.ease(f) }): Frame? {
            val pose = DualMotion.at(points, ms, outW.toFloat(), outH.toFloat(), shape)
            val part = pose.part(camera) ?: return null
            val b = part.box
            val box = floatArrayOf(b.left * outW, b.top * outH, b.width * outW, b.height * outH)
            // -1..1 (y up) to 0..1 (y up).
            val c = DualLayout.coverCrop(aspect, box[2] / box[3].coerceAtLeast(1f), part.panX, part.panY)
            val crop = floatArrayOf((c[0] + 1f) / 2f, (c[2] + 1f) / 2f, (c[1] + 1f) / 2f, (c[3] + 1f) / 2f)
            val unit = outW / 540f
            val other = pose.parts.firstOrNull { it.camera != camera }
            // Drawn on top but due underneath: the other camera shows through its box.
            val under = top && other != null && pose.parts.first().camera == camera
            val hole = if (under) other!!.box.let { o -> floatArrayOf(o.left * outW, o.top * outH, o.width * outW, o.height * outH) } else null
            return Frame(box, crop, Tok.R_MD * unit * part.round, Tok.BORDER * unit * part.round, hole, if (under) Tok.R_MD * unit * other!!.round else 0f)
        }
    }

    private class Program(
        private val camera: String,
        private val points: List<Pair<Long, DualLayout>>,
        private val shape: (Int, Float) -> Float,
        private val outW: Int,
        private val outH: Int,
        private val top: Boolean,
    ) : BaseGlShaderProgram(false, 1) {
        private val program: GlProgram = try {
            GlProgram(VERTEX, FRAGMENT).apply {
                setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
            }
        } catch (e: GlUtil.GlException) {
            throw VideoFrameProcessingException(e)
        }
        private var aspect = 9f / 16f

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            aspect = inputWidth.toFloat() / inputHeight.coerceAtLeast(1)
            return Size(outW, outH)
        }

        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                val f = frame(points, camera, presentationTimeUs / 1000, aspect, outW, outH, top, shape)
                program.use()
                program.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                program.setFloatsUniform("uSize", floatArrayOf(outW.toFloat(), outH.toFloat()))
                program.setFloatsUniform("uBox", f?.box ?: floatArrayOf(0f, 0f, 0f, 0f))
                program.setFloatsUniform("uCrop", f?.crop ?: floatArrayOf(0f, 0f, 1f, 1f))
                program.setFloatUniform("uRadius", f?.radius ?: 0f)
                program.setFloatUniform("uBorder", f?.border ?: 0f)
                program.setFloatUniform("uBorderA", Tok.BORDER_A)
                program.setFloatsUniform("uHole", f?.hole ?: floatArrayOf(0f, 0f, 0f, 0f))
                program.setFloatUniform("uHoleR", f?.holeRadius ?: 0f)
                program.setFloatUniform("uHoleOn", if (f?.hole != null) 1f else 0f)
                program.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            } catch (e: GlUtil.GlException) {
                throw VideoFrameProcessingException(e, presentationTimeUs)
            }
        }

        override fun release() {
            super.release()
            try {
                program.delete()
            } catch (e: GlUtil.GlException) {
                throw VideoFrameProcessingException(e)
            }
        }
    }
}

private const val VERTEX = """
attribute vec4 aFramePosition;
varying vec2 vPos;
void main() {
  gl_Position = aFramePosition;
  vPos = vec2(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5);
}
"""

// Rounded boxes as distance fields (antialiased edges). uBox / uHole: left, top, width, height in
// output pixels, y down; uCrop: the picture's part shown, left, bottom, right, top in 0..1, y up.
private const val FRAGMENT = """
precision highp float;
uniform sampler2D uTexSampler;
uniform vec2 uSize;
uniform vec4 uBox;
uniform vec4 uCrop;
uniform float uRadius;
uniform float uBorder;
uniform float uBorderA;
uniform vec4 uHole;
uniform float uHoleR;
uniform float uHoleOn;
varying vec2 vPos;
float box(vec2 p, vec4 b, float r) {
  vec2 halfSize = b.zw * 0.5;
  vec2 q = abs(p - (b.xy + halfSize)) - (halfSize - vec2(r));
  return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}
void main() {
  vec2 p = vec2(vPos.x * uSize.x, (1.0 - vPos.y) * uSize.y);
  if (uBox.z < 1.0 || uBox.w < 1.0) { gl_FragColor = vec4(0.0); return; }
  float d = box(p, uBox, uRadius);
  float inside = clamp(0.5 - d, 0.0, 1.0);
  vec2 local = clamp((p - uBox.xy) / uBox.zw, 0.0, 1.0);
  vec2 uv = vec2(mix(uCrop.x, uCrop.z, local.x), mix(uCrop.w, uCrop.y, local.y));
  vec4 c = texture2D(uTexSampler, uv);
  if (uBorder > 0.0) {
    float frame = clamp(d + uBorder + 0.5, 0.0, 1.0);
    c = mix(c, vec4(1.0), frame * uBorderA);
  }
  float a = inside;
  if (uHoleOn > 0.5) a *= clamp(box(p, uHole, uHoleR) + 0.5, 0.0, 1.0);
  gl_FragColor = vec4(c.rgb, a);
}
"""

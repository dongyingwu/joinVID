package com.joinvid.app.media

import android.content.Context
import android.opengl.GLES20
import androidx.annotation.OptIn
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import com.joinvid.app.model.ClipAdjustments

/**
 * Single-pass OpenGL ES 2.0 effect that applies brightness, contrast, tint
 * (green <-> magenta), and Rec.709 saturation using the exact same affine RGB
 * matrix as the Edit screen's Compose ColorFilter preview.
 */
@OptIn(UnstableApi::class)
class ColorAdjustmentEffect(
    private val adjustments: ClipAdjustments
) : GlEffect {

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        return adjustments.isIdentity
    }

    @Throws(VideoFrameProcessingException::class)
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return ColorAdjustmentShaderProgram(adjustments, useHdr)
    }

    private class ColorAdjustmentShaderProgram(
        adjustments: ClipAdjustments,
        useHdr: Boolean
    ) : BaseGlShaderProgram(useHdr, /* inputTexturePoolCapacity = */ 1) {

        private val glProgram: GlProgram
        private var width = 0
        private var height = 0

        init {
            val m = adjustments.toAffineRgb()
            try {
                glProgram = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
                glProgram.setBufferAttribute("aFramePosition", QUAD_VERTICES, 4)
                glProgram.setFloatsUniform("uRow0", floatArrayOf(m[0], m[1], m[2]))
                glProgram.setFloatsUniform("uRow1", floatArrayOf(m[3], m[4], m[5]))
                glProgram.setFloatsUniform("uRow2", floatArrayOf(m[6], m[7], m[8]))
                glProgram.setFloatsUniform("uOffset", floatArrayOf(m[9], m[10], m[11]))
            } catch (e: Exception) {
                throw VideoFrameProcessingException(e)
            }
        }

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            width = inputWidth
            height = inputHeight
            return Size(inputWidth, inputHeight)
        }

        @Throws(VideoFrameProcessingException::class)
        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                glProgram.use()
                glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                glProgram.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                GlUtil.checkGlError()
            } catch (e: Exception) {
                throw VideoFrameProcessingException(e, presentationTimeUs)
            }
        }

        @Throws(VideoFrameProcessingException::class)
        override fun release() {
            super.release()
            try {
                glProgram.delete()
            } catch (e: Exception) {
                throw VideoFrameProcessingException(e)
            }
        }
    }

    companion object {
        private val QUAD_VERTICES = floatArrayOf(
            -1f, -1f, 0f, 1f,
            1f, -1f, 0f, 1f,
            -1f, 1f, 0f, 1f,
            1f, 1f, 0f, 1f
        )

        private const val VERTEX_SHADER = """
            attribute vec4 aFramePosition;
            varying vec2 vTexSamplingCoord;
            void main() {
                gl_Position = aFramePosition;
                vTexSamplingCoord = aFramePosition.xy * 0.5 + 0.5;
            }
        """

        private const val FRAGMENT_SHADER = """
            precision mediump float;
            uniform sampler2D uTexSampler;
            uniform vec3 uRow0;
            uniform vec3 uRow1;
            uniform vec3 uRow2;
            uniform vec3 uOffset;
            varying vec2 vTexSamplingCoord;
            void main() {
                vec4 src = texture2D(uTexSampler, vTexSamplingCoord);
                vec3 rgb = vec3(
                    dot(uRow0, src.rgb),
                    dot(uRow1, src.rgb),
                    dot(uRow2, src.rgb)
                ) + uOffset;
                gl_FragColor = vec4(clamp(rgb, 0.0, 1.0), src.a);
            }
        """
    }
}

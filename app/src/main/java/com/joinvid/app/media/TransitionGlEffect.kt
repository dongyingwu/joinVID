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
import com.joinvid.app.model.TransitionType
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Holds a single outgoing frame RGBA snapshot between clip N and clip N+1
 * during a single-sequence Media3 export, freeing memory immediately after
 * the incoming transition uploads it to an OpenGL texture.
 */
class TransitionFrameStore {
    data class Snapshot(
        val buffer: ByteBuffer,
        val width: Int,
        val height: Int
    )

    @Volatile
    private var snapshot: Snapshot? = null

    fun save(buffer: ByteBuffer, width: Int, height: Int) {
        snapshot = Snapshot(buffer, width, height)
    }

    fun consume(): Snapshot? {
        val current = snapshot
        snapshot = null
        return current
    }

    fun clear() {
        snapshot = null
    }
}

/**
 * Handles clip-boundary transitions in a single EditedMediaItemSequence:
 * - FADE_BLACK / FADE_WHITE: fades outgoing tail and incoming head smoothly.
 * - CROSS_DISSOLVE / WIPE_*: captures the outgoing clip's final rendered frame
 *   via GPU-only glCopyTexSubImage2D + a single glReadPixels at end-of-stream,
 *   then blends/wipes it smoothly with the incoming clip's live video frames.
 */
@OptIn(UnstableApi::class)
class TransitionGlEffect(
    private val clipDurationUs: Long,
    private val incomingType: TransitionType = TransitionType.CUT,
    private val incomingDurationUs: Long = 0L,
    private val incomingStore: TransitionFrameStore? = null,
    private val outgoingFadeType: TransitionType? = null,
    private val outgoingFadeDurationUs: Long = 0L,
    private val outgoingStore: TransitionFrameStore? = null
) : GlEffect {

    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        val hasIncoming = incomingType != TransitionType.CUT && incomingDurationUs > 0L
        val hasOutgoingFade = outgoingFadeType != null && outgoingFadeDurationUs > 0L
        val hasOutgoingCapture = outgoingStore != null
        return !hasIncoming && !hasOutgoingFade && !hasOutgoingCapture
    }

    @Throws(VideoFrameProcessingException::class)
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram {
        return TransitionShaderProgram(
            clipDurationUs = clipDurationUs,
            incomingType = incomingType,
            incomingDurationUs = incomingDurationUs,
            incomingStore = incomingStore,
            outgoingFadeType = outgoingFadeType,
            outgoingFadeDurationUs = outgoingFadeDurationUs,
            outgoingStore = outgoingStore,
            useHdr = useHdr
        )
    }

    private class TransitionShaderProgram(
        private val clipDurationUs: Long,
        private val incomingType: TransitionType,
        private val incomingDurationUs: Long,
        private val incomingStore: TransitionFrameStore?,
        private val outgoingFadeType: TransitionType?,
        private val outgoingFadeDurationUs: Long,
        private val outgoingStore: TransitionFrameStore?,
        private val useHdr: Boolean
    ) : BaseGlShaderProgram(useHdr, /* inputTexturePoolCapacity = */ 1) {

        private val glProgram: GlProgram
        private var width = 0
        private var height = 0

        private var firstFrameTimeUs: Long? = null

        // Incoming transition texture (uploaded once from incomingStore)
        private var incomingTextureAttempted = false
        private var outgoingTexId = 0
        private var fallbackToFadeBlack = false

        // Outgoing tail capture texture (GPU copy during drawFrame, single readback at EOS)
        private var captureTexId = 0
        private var hasCapturedFrame = false

        init {
            try {
                glProgram = GlProgram(VERTEX_SHADER, FRAGMENT_SHADER)
                glProgram.setBufferAttribute("aFramePosition", QUAD_VERTICES, 4)
            } catch (e: Exception) {
                throw VideoFrameProcessingException(e)
            }
        }

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            if (width != inputWidth || height != inputHeight) {
                deleteCaptureTexture()
            }
            width = inputWidth
            height = inputHeight
            return Size(inputWidth, inputHeight)
        }

        @Throws(VideoFrameProcessingException::class)
        override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
            try {
                val startUs = firstFrameTimeUs ?: presentationTimeUs.also { firstFrameTimeUs = it }
                val elapsedUs = (presentationTimeUs - startUs).coerceAtLeast(0L)

                var mode = MODE_PASSTHROUGH
                var progress = 1f

                // 1. Incoming transition takes priority during the first incomingDurationUs
                if (incomingType != TransitionType.CUT && incomingDurationUs > 0L && elapsedUs < incomingDurationUs) {
                    val p = (elapsedUs.toFloat() / incomingDurationUs.toFloat()).coerceIn(0f, 1f)
                    if (incomingType.needsOutgoingSnapshot) {
                        ensureOutgoingTextureLoaded()
                        if (outgoingTexId != 0) {
                            mode = modeForType(incomingType)
                            progress = p
                        } else if (fallbackToFadeBlack) {
                            mode = MODE_FADE_BLACK
                            progress = p
                        }
                    } else {
                        mode = modeForType(incomingType)
                        progress = p
                    }
                } else if (outgoingTexId != 0) {
                    // Incoming transition finished: release outgoing snapshot texture immediately
                    deleteOutgoingTexture()
                }

                // 2. Outgoing fade (only for FADE_BLACK / FADE_WHITE joins)
                if (mode == MODE_PASSTHROUGH &&
                    outgoingFadeType != null &&
                    outgoingFadeDurationUs > 0L &&
                    clipDurationUs > 0L
                ) {
                    val fadeStartUs = (clipDurationUs - outgoingFadeDurationUs).coerceAtLeast(0L)
                    if (elapsedUs >= fadeStartUs) {
                        // progress goes 1.0 (full video) -> 0.0 (black/white)
                        val outFrac = ((elapsedUs - fadeStartUs).toFloat() / outgoingFadeDurationUs.toFloat())
                            .coerceIn(0f, 1f)
                        mode = modeForType(outgoingFadeType)
                        progress = 1f - outFrac
                    }
                }

                glProgram.use()
                glProgram.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
                if (mode >= MODE_CROSS_DISSOLVE && outgoingTexId != 0) {
                    glProgram.setSamplerTexIdUniform("uPrevSampler", outgoingTexId, 1)
                } else {
                    glProgram.setSamplerTexIdUniform("uPrevSampler", inputTexId, 1)
                }
                glProgram.setIntUniform("uMode", mode)
                glProgram.setFloatUniform("uProgress", progress)
                glProgram.bindAttributesAndUniforms()
                GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
                GlUtil.checkGlError()

                // 3. GPU-copy rendered output into captureTexId for the next clip's transition
                if (outgoingStore != null && !useHdr && width > 0 && height > 0) {
                    copyCurrentOutputToCaptureTexture()
                }
            } catch (e: Exception) {
                throw VideoFrameProcessingException(e, presentationTimeUs)
            }
        }

        override fun signalEndOfCurrentInputStream() {
            try {
                val store = outgoingStore
                if (store != null && !useHdr && hasCapturedFrame && captureTexId != 0 && width > 0 && height > 0) {
                    readCaptureTextureIntoStore(store)
                }
            } catch (_: Throwable) {
                // Never stall or abort export if snapshot readback fails; incoming falls back to fade
                outgoingStore?.clear()
            } finally {
                deleteCaptureTexture()
            }
            super.signalEndOfCurrentInputStream()
        }

        override fun flush() {
            firstFrameTimeUs = null
            super.flush()
        }

        @Throws(VideoFrameProcessingException::class)
        override fun release() {
            super.release()
            deleteOutgoingTexture()
            deleteCaptureTexture()
            incomingStore?.clear()
            try {
                glProgram.delete()
            } catch (e: Exception) {
                throw VideoFrameProcessingException(e)
            }
        }

        private fun ensureOutgoingTextureLoaded() {
            if (incomingTextureAttempted) return
            incomingTextureAttempted = true
            if (useHdr) {
                incomingStore?.clear()
                fallbackToFadeBlack = true
                return
            }
            val snap = incomingStore?.consume()
            if (snap == null || snap.width <= 0 || snap.height <= 0) {
                fallbackToFadeBlack = true
                return
            }
            val texIds = IntArray(1)
            GLES20.glGenTextures(1, texIds, 0)
            val texId = texIds[0]
            if (texId == 0) {
                fallbackToFadeBlack = true
                return
            }
            snap.buffer.rewind()
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1)
            GLES20.glTexImage2D(
                GLES20.GL_TEXTURE_2D,
                0,
                GLES20.GL_RGBA,
                snap.width,
                snap.height,
                0,
                GLES20.GL_RGBA,
                GLES20.GL_UNSIGNED_BYTE,
                snap.buffer
            )
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
            outgoingTexId = texId
        }

        private fun copyCurrentOutputToCaptureTexture() {
            if (captureTexId == 0) {
                val texIds = IntArray(1)
                GLES20.glGenTextures(1, texIds, 0)
                val texId = texIds[0]
                if (texId == 0) return
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
                GLES20.glTexImage2D(
                    GLES20.GL_TEXTURE_2D,
                    0,
                    GLES20.GL_RGBA,
                    width,
                    height,
                    0,
                    GLES20.GL_RGBA,
                    GLES20.GL_UNSIGNED_BYTE,
                    null
                )
                captureTexId = texId
            } else {
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, captureTexId)
            }
            GLES20.glCopyTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, 0, 0, width, height)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
            hasCapturedFrame = true
        }

        private fun readCaptureTextureIntoStore(store: TransitionFrameStore) {
            val byteCount = width.toLong() * height.toLong() * 4L
            if (byteCount <= 0L || byteCount > Int.MAX_VALUE) return

            val prevFbo = IntArray(1)
            GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, prevFbo, 0)

            val fboIds = IntArray(1)
            GLES20.glGenFramebuffers(1, fboIds, 0)
            val tempFbo = fboIds[0]
            if (tempFbo == 0) return
            try {
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, tempFbo)
                GLES20.glFramebufferTexture2D(
                    GLES20.GL_FRAMEBUFFER,
                    GLES20.GL_COLOR_ATTACHMENT0,
                    GLES20.GL_TEXTURE_2D,
                    captureTexId,
                    0
                )
                if (GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) != GLES20.GL_FRAMEBUFFER_COMPLETE) {
                    return
                }
                val buffer = ByteBuffer.allocateDirect(byteCount.toInt()).order(ByteOrder.nativeOrder())
                GLES20.glPixelStorei(GLES20.GL_PACK_ALIGNMENT, 1)
                GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buffer)
                buffer.rewind()
                store.save(buffer, width, height)
            } finally {
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, prevFbo[0])
                GLES20.glDeleteFramebuffers(1, fboIds, 0)
            }
        }

        private fun deleteOutgoingTexture() {
            if (outgoingTexId != 0) {
                runCatching { GLES20.glDeleteTextures(1, intArrayOf(outgoingTexId), 0) }
                outgoingTexId = 0
            }
        }

        private fun deleteCaptureTexture() {
            if (captureTexId != 0) {
                runCatching { GLES20.glDeleteTextures(1, intArrayOf(captureTexId), 0) }
                captureTexId = 0
            }
            hasCapturedFrame = false
        }

        private fun modeForType(type: TransitionType): Int = when (type) {
            TransitionType.CUT -> MODE_PASSTHROUGH
            TransitionType.FADE_BLACK -> MODE_FADE_BLACK
            TransitionType.FADE_WHITE -> MODE_FADE_WHITE
            TransitionType.CROSS_DISSOLVE -> MODE_CROSS_DISSOLVE
            TransitionType.WIPE_LEFT -> MODE_WIPE_LEFT
            TransitionType.WIPE_RIGHT -> MODE_WIPE_RIGHT
            TransitionType.WIPE_UP -> MODE_WIPE_UP
            TransitionType.WIPE_DOWN -> MODE_WIPE_DOWN
        }
    }

    companion object {
        private const val MODE_PASSTHROUGH = 0
        private const val MODE_FADE_BLACK = 1
        private const val MODE_FADE_WHITE = 2
        private const val MODE_CROSS_DISSOLVE = 3
        private const val MODE_WIPE_LEFT = 4
        private const val MODE_WIPE_RIGHT = 5
        private const val MODE_WIPE_UP = 6
        private const val MODE_WIPE_DOWN = 7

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
            uniform sampler2D uPrevSampler;
            uniform int uMode;
            uniform float uProgress;
            varying vec2 vTexSamplingCoord;

            void main() {
                vec4 cur = texture2D(uTexSampler, vTexSamplingCoord);
                if (uMode == 0) {
                    gl_FragColor = cur;
                    return;
                }
                float p = smoothstep(0.0, 1.0, clamp(uProgress, 0.0, 1.0));
                if (uMode == 1) {
                    gl_FragColor = vec4(cur.rgb * p, cur.a);
                    return;
                }
                if (uMode == 2) {
                    gl_FragColor = vec4(mix(vec3(1.0), cur.rgb, p), cur.a);
                    return;
                }
                vec4 prev = texture2D(uPrevSampler, vTexSamplingCoord);
                if (uMode == 3) {
                    gl_FragColor = vec4(mix(prev.rgb, cur.rgb, p), 1.0);
                    return;
                }
                float feather = 0.03;
                float mask = p;
                if (uMode == 4) {
                    // Wipe Left: new clip reveals from right edge toward left
                    float edge = mix(1.0 + feather, -feather, p);
                    mask = smoothstep(edge - feather, edge + feather, vTexSamplingCoord.x);
                } else if (uMode == 5) {
                    // Wipe Right: new clip reveals from left edge toward right
                    float edge = mix(-feather, 1.0 + feather, p);
                    mask = 1.0 - smoothstep(edge - feather, edge + feather, vTexSamplingCoord.x);
                } else if (uMode == 6) {
                    // Wipe Up: new clip reveals from bottom edge toward top (GL y=0 is bottom)
                    float edge = mix(-feather, 1.0 + feather, p);
                    mask = 1.0 - smoothstep(edge - feather, edge + feather, vTexSamplingCoord.y);
                } else if (uMode == 7) {
                    // Wipe Down: new clip reveals from top edge toward bottom
                    float edge = mix(1.0 + feather, -feather, p);
                    mask = smoothstep(edge - feather, edge + feather, vTexSamplingCoord.y);
                }
                gl_FragColor = vec4(mix(prev.rgb, cur.rgb, mask), 1.0);
            }
        """
    }
}

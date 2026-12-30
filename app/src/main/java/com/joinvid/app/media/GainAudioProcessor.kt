package com.joinvid.app.media

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.tanh

/**
 * Applies per-clip linear gain with a smooth soft-knee peak limiter above -1 dBFS
 * so quieter clips can be boosted cleanly without digital clipping.
 */
@OptIn(UnstableApi::class)
class GainAudioProcessor(private val gainLinear: Float) : BaseAudioProcessor() {

    override fun onConfigure(
        inputAudioFormat: AudioProcessor.AudioFormat
    ): AudioProcessor.AudioFormat {
        return when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> inputAudioFormat
            else -> throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val out = replaceOutputBuffer(remaining)
        out.order(ByteOrder.LITTLE_ENDIAN)
        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)

        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> {
                while (inputBuffer.remaining() >= 2) {
                    val sample = inputBuffer.getShort().toFloat() / 32768f
                    val limited = softLimit(sample * gainLinear)
                    val pcm = (limited * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                    out.putShort(pcm)
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                while (inputBuffer.remaining() >= 4) {
                    val sample = inputBuffer.getFloat()
                    val limited = softLimit(sample * gainLinear)
                    out.putFloat(limited)
                }
            }
        }
        out.flip()
    }

    private fun softLimit(x: Float): Float {
        val ax = abs(x)
        if (ax <= KNEE_THRESHOLD) return x
        val sign = if (x >= 0f) 1f else -1f
        val excess = (ax - KNEE_THRESHOLD) / (1f - KNEE_THRESHOLD)
        val limited = KNEE_THRESHOLD + (1f - KNEE_THRESHOLD) * tanh(excess.toDouble()).toFloat()
        return sign * limited.coerceAtMost(CEILING)
    }

    companion object {
        private const val KNEE_THRESHOLD = 0.891f // ~ -1.0 dBFS
        private const val CEILING = 0.995f
    }
}

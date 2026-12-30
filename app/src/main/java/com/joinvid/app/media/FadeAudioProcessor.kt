package com.joinvid.app.media

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Applies smooth linear fade-in at the start of a clip and/or fade-out at the
 * end of a clip so audio transitions cleanly without clicks or pops.
 */
@OptIn(UnstableApi::class)
class FadeAudioProcessor(
    private val fadeInDurationUs: Long,
    private val fadeOutDurationUs: Long,
    private val clipDurationUs: Long
) : BaseAudioProcessor() {

    private var processedFrames: Long = 0L
    private var bytesPerSample: Int = 2
    private var channelCount: Int = 2
    private var sampleRate: Int = 48_000

    override fun onConfigure(
        inputAudioFormat: AudioProcessor.AudioFormat
    ): AudioProcessor.AudioFormat {
        return when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> {
                bytesPerSample = 2
                channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
                sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(1)
                inputAudioFormat
            }
            C.ENCODING_PCM_FLOAT -> {
                bytesPerSample = 4
                channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
                sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(1)
                inputAudioFormat
            }
            else -> throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val out = replaceOutputBuffer(remaining)
        out.order(ByteOrder.LITTLE_ENDIAN)
        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)

        val frameBytes = bytesPerSample * channelCount
        val fadeOutStartUs = if (fadeOutDurationUs > 0L && clipDurationUs > 0L) {
            (clipDurationUs - fadeOutDurationUs).coerceAtLeast(0L)
        } else {
            Long.MAX_VALUE
        }

        while (inputBuffer.remaining() >= frameBytes) {
            val timeUs = (processedFrames * 1_000_000L) / sampleRate.toLong()
            var gain = 1f
            if (fadeInDurationUs > 0L && timeUs < fadeInDurationUs) {
                gain *= (timeUs.toFloat() / fadeInDurationUs.toFloat()).coerceIn(0f, 1f)
            }
            if (fadeOutDurationUs > 0L && timeUs >= fadeOutStartUs) {
                val outFrac = ((timeUs - fadeOutStartUs).toFloat() / fadeOutDurationUs.toFloat())
                    .coerceIn(0f, 1f)
                gain *= (1f - outFrac)
            }

            if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT) {
                for (ch in 0 until channelCount) {
                    val sample = inputBuffer.getShort().toFloat() * gain
                    out.putShort(sample.toInt().coerceIn(-32768, 32767).toShort())
                }
            } else {
                for (ch in 0 until channelCount) {
                    out.putFloat(inputBuffer.getFloat() * gain)
                }
            }
            processedFrames++
        }
        out.flip()
    }

    @Deprecated("Deprecated in Java")
    override fun onFlush() {
        processedFrames = 0L
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        processedFrames = 0L
    }

    override fun onReset() {
        processedFrames = 0L
    }
}

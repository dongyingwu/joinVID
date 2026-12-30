package com.joinvid.app.media

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaFormat
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.inspector.MediaExtractorCompat
import com.joinvid.app.model.AudioLevelInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Samples short audio windows across a clip using Media3's MediaExtractorCompat
 * (supports AAC, Opus, Vorbis, FLAC, MP3, AC-3, E-AC-3 in MP4/WebM/MKV/MOV)
 * and decodes them with MediaCodec to measure program-gated RMS loudness and peak dBFS.
 */
@OptIn(UnstableApi::class)
object AudioLevelAnalyzer {

    private const val SILENCE_GATE_LINEAR = 0.00178f // ~ -55 dBFS
    private const val WINDOW_DURATION_US = 1_500_000L // 1.5s per window
    private const val DEQUEUE_TIMEOUT_US = 15_000L
    private const val MAX_INPUT_SAMPLES_PER_WINDOW = 120
    private val SAMPLE_FRACTIONS = floatArrayOf(0.10f, 0.30f, 0.50f, 0.70f, 0.90f)

    suspend fun analyze(
        context: Context,
        uri: Uri,
        durationMs: Long
    ): AudioLevelInfo? = withContext(Dispatchers.IO) {
        runCatching {
            val extractor = MediaExtractorCompat(context)
            var decoder: MediaCodec? = null
            try {
                extractor.setDataSource(uri, 0L)
                var audioTrackIndex = -1
                var audioFormat: MediaFormat? = null
                var mime: String? = null
                for (i in 0 until extractor.trackCount) {
                    val fmt = extractor.getTrackFormat(i)
                    val m = fmt.getString(MediaFormat.KEY_MIME) ?: continue
                    if (m.startsWith("audio/")) {
                        audioTrackIndex = i
                        audioFormat = fmt
                        mime = m
                        break
                    }
                }
                if (audioTrackIndex < 0 || audioFormat == null || mime == null) {
                    return@runCatching null
                }

                extractor.selectTrack(audioTrackIndex)
                decoder = MediaCodec.createDecoderByType(mime)
                decoder.configure(audioFormat, null, null, 0)
                decoder.start()

                val durationUs = (durationMs * 1000L).coerceAtLeast(0L)
                val windows = buildWindowStarts(durationUs)
                val bufferInfo = MediaCodec.BufferInfo()

                var sumSq = 0.0
                var gatedCount = 0L
                var maxPeak = 0f

                for (windowStartUs in windows) {
                    if (windowStartUs > 0L) {
                        extractor.seekTo(windowStartUs, MediaExtractorCompat.SEEK_TO_CLOSEST_SYNC)
                        decoder.flush()
                    }
                    val windowEndUs = windowStartUs + WINDOW_DURATION_US
                    var inputSamples = 0
                    var sawInputEos = false
                    var sawOutputEos = false
                    var idleLoops = 0

                    while (!sawOutputEos && idleLoops < 40) {
                        if (!sawInputEos && inputSamples < MAX_INPUT_SAMPLES_PER_WINDOW) {
                            val inIdx = decoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                            if (inIdx >= 0) {
                                val codecIn = decoder.getInputBuffer(inIdx)
                                if (codecIn != null) {
                                    codecIn.clear()
                                    val size = extractor.readSampleData(codecIn, 0)
                                    val pts = extractor.sampleTime
                                    if (size < 0 || (durationUs > WINDOW_DURATION_US && pts > windowEndUs && inputSamples > 0)) {
                                        decoder.queueInputBuffer(
                                            inIdx, 0, 0, 0L,
                                            MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                        )
                                        sawInputEos = true
                                    } else {
                                        codecIn.limit(size)
                                        decoder.queueInputBuffer(inIdx, 0, size, pts.coerceAtLeast(0L), 0)
                                        extractor.advance()
                                        inputSamples++
                                    }
                                }
                            }
                        } else if (!sawInputEos) {
                            val inIdx = decoder.dequeueInputBuffer(DEQUEUE_TIMEOUT_US)
                            if (inIdx >= 0) {
                                decoder.queueInputBuffer(
                                    inIdx, 0, 0, 0L,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                sawInputEos = true
                            }
                        }

                        val outIdx = decoder.dequeueOutputBuffer(bufferInfo, DEQUEUE_TIMEOUT_US)
                        if (outIdx >= 0) {
                            idleLoops = 0
                            val codecOut = decoder.getOutputBuffer(outIdx)
                            if (codecOut != null && bufferInfo.size > 0) {
                                val outputEncoding = getOutputPcmEncoding(decoder.outputFormat)
                                codecOut.position(bufferInfo.offset)
                                codecOut.limit(bufferInfo.offset + bufferInfo.size)
                                codecOut.order(ByteOrder.LITTLE_ENDIAN)

                                if (outputEncoding == AudioFormat.ENCODING_PCM_FLOAT) {
                                    while (codecOut.remaining() >= 4) {
                                        val s = codecOut.getFloat().coerceIn(-1f, 1f)
                                        val a = abs(s)
                                        if (a > maxPeak) maxPeak = a
                                        if (a >= SILENCE_GATE_LINEAR) {
                                            sumSq += (s * s).toDouble()
                                            gatedCount++
                                        }
                                    }
                                } else {
                                    // Standard PCM 16-bit
                                    while (codecOut.remaining() >= 2) {
                                        val s = codecOut.getShort().toFloat() / 32768f
                                        val a = abs(s)
                                        if (a > maxPeak) maxPeak = a
                                        if (a >= SILENCE_GATE_LINEAR) {
                                            sumSq += (s * s).toDouble()
                                            gatedCount++
                                        }
                                    }
                                }
                            }
                            decoder.releaseOutputBuffer(outIdx, false)
                            if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                                sawOutputEos = true
                            }
                        } else if (outIdx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                            idleLoops++
                        }
                    }
                }

                if (gatedCount < 100L || maxPeak < SILENCE_GATE_LINEAR) {
                    return@runCatching AudioLevelInfo(
                        rmsDb = -60f,
                        peakDb = -60f,
                        hasSignal = false
                    )
                }

                val rmsLinear = sqrt(sumSq / gatedCount.toDouble()).toFloat().coerceAtLeast(1e-6f)
                val rmsDb = (20.0 * log10(rmsLinear.toDouble())).toFloat().coerceIn(-60f, 0f)
                val peakDb = (20.0 * log10(maxPeak.toDouble().coerceAtLeast(1e-6))).toFloat().coerceIn(-60f, 0f)

                AudioLevelInfo(
                    rmsDb = rmsDb,
                    peakDb = peakDb,
                    hasSignal = true
                )
            } finally {
                runCatching { decoder?.stop() }
                runCatching { decoder?.release() }
                runCatching { extractor.release() }
            }
        }.getOrNull()
    }

    private fun buildWindowStarts(durationUs: Long): List<Long> {
        if (durationUs <= WINDOW_DURATION_US * 2L) return listOf(0L)
        return SAMPLE_FRACTIONS
            .map { (durationUs * it).toLong().coerceIn(0L, (durationUs - WINDOW_DURATION_US).coerceAtLeast(0L)) }
            .distinct()
    }

    private fun getOutputPcmEncoding(format: MediaFormat): Int {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
            return runCatching { format.getInteger(MediaFormat.KEY_PCM_ENCODING) }
                .getOrDefault(AudioFormat.ENCODING_PCM_16BIT)
        }
        return AudioFormat.ENCODING_PCM_16BIT
    }
}

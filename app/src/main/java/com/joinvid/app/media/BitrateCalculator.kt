package com.joinvid.app.media

import com.joinvid.app.model.EncodingPlan
import com.joinvid.app.model.QualityPreset
import com.joinvid.app.model.ReferenceSpec
import com.joinvid.app.model.VideoCodecOption
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Computes compact, YouTube-friendly target video and audio bitrates from the
 * reference video's resolution, frame rate, and selected quality preset.
 */
object BitrateCalculator {

    fun createPlan(
        ref: ReferenceSpec,
        totalDurationMs: Long,
        preset: QualityPreset,
        codec: VideoCodecOption
    ): EncodingPlan {
        val pixels = ref.width.toLong() * ref.height.toLong()
        val isHighFps = ref.frameRate > 35

        // YouTube SDR recommended upload bitrate curve (bps)
        // Reference points (pixels -> 30fps / 60fps):
        //   360p (640x360 = 230,400):    1.0 / 1.5 Mbps
        //   480p (854x480 = 409,920):    2.5 / 4.0 Mbps
        //   720p (1280x720 = 921,600):   5.0 / 7.5 Mbps
        //  1080p (1920x1080 = 2,073,600): 8.0 / 12.0 Mbps
        //  1440p (2560x1440 = 3,686,400): 16.0 / 24.0 Mbps
        //  2160p (3840x2160 = 8,294,400): 35.0 / 53.0 Mbps
        val youtubeBaseBps = interpolateYouTubeBitrate(pixels, isHighFps)

        var targetVideoBps = youtubeBaseBps * preset.bitrateFactor * codec.bitrateMultiplier

        // Avoid needlessly inflating low-bitrate inputs (e.g., screen recordings or pre-compressed clips)
        // while keeping a reasonable quality floor.
        if (ref.referenceVideoBitrate > 0 && preset == QualityPreset.COMPACT) {
            val referenceScaled = ref.referenceVideoBitrate * 1.10 * codec.bitrateMultiplier
            val floorBps = (youtubeBaseBps * 0.25 * codec.bitrateMultiplier).coerceAtLeast(350_000.0)
            targetVideoBps = minOf(targetVideoBps, maxOf(floorBps, referenceScaled))
        }

        // Clamp within practical MediaCodec ranges and round to nearest 50 kbps
        val clampedVideoBps = targetVideoBps
            .coerceIn(300_000.0, 60_000_000.0)
            .let { ((it / 50_000.0).roundToInt() * 50_000).coerceAtLeast(300_000) }

        val targetAudioBps = if (ref.hasAudio) {
            val presetAudio = if (ref.channelCount <= 1) {
                preset.monoAudioBitrate
            } else {
                preset.stereoAudioBitrate
            }
            if (ref.referenceAudioBitrate in 32_000..presetAudio && preset == QualityPreset.COMPACT) {
                // Keep low-bitrate source audio compact instead of bloating it
                ((ref.referenceAudioBitrate / 16_000.0).roundToInt() * 16_000)
                    .coerceIn(48_000, presetAudio)
            } else {
                presetAudio
            }
        } else {
            0
        }

        val durationSec = (totalDurationMs / 1000.0).coerceAtLeast(0.0)
        // Include ~2% container/muxing overhead
        val estimatedBytes = ((clampedVideoBps.toLong() + targetAudioBps.toLong()) * durationSec / 8.0 * 1.02).toLong()

        return EncodingPlan(
            videoBitrate = clampedVideoBps,
            audioBitrate = targetAudioBps,
            estimatedSizeBytes = estimatedBytes,
            codec = codec,
            preset = preset
        )
    }

    private fun interpolateYouTubeBitrate(pixels: Long, highFps: Boolean): Double {
        // Anchors sorted by pixel count: (pixels, bitrate30fps, bitrate60fps)
        val anchors = arrayOf(
            Triple(230_400.0, 1_000_000.0, 1_500_000.0),
            Triple(409_920.0, 2_500_000.0, 4_000_000.0),
            Triple(921_600.0, 5_000_000.0, 7_500_000.0),
            Triple(2_073_600.0, 8_000_000.0, 12_000_000.0),
            Triple(3_686_400.0, 16_000_000.0, 24_000_000.0),
            Triple(8_294_400.0, 35_000_000.0, 53_000_000.0)
        )
        val p = pixels.toDouble().coerceAtLeast(100_000.0)
        if (p <= anchors.first().first) {
            val base = if (highFps) anchors.first().third else anchors.first().second
            return base * (p / anchors.first().first).pow(0.75)
        }
        if (p >= anchors.last().first) {
            val base = if (highFps) anchors.last().third else anchors.last().second
            return base * (p / anchors.last().first).pow(0.85)
        }
        for (i in 0 until anchors.lastIndex) {
            val (p0, b30_0, b60_0) = anchors[i]
            val (p1, b30_1, b60_1) = anchors[i + 1]
            if (p in p0..p1) {
                val t = (p - p0) / (p1 - p0)
                val b0 = if (highFps) b60_0 else b30_0
                val b1 = if (highFps) b60_1 else b30_1
                return b0 + (b1 - b0) * t
            }
        }
        return if (highFps) 12_000_000.0 else 8_000_000.0
    }
}

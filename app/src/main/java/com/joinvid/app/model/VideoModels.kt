package com.joinvid.app.model

import android.graphics.Bitmap
import android.net.Uri
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

enum class FrameOption(
    val label: String,
    val aspectHint: String,
    val width: Int?,
    val height: Int?
) {
    FIRST_VIDEO("First video", "Auto", null, null),
    SQUARE_720("720×720", "1:1", 720, 720),
    SQUARE_1080("1080×1080", "1:1", 1080, 1080),
    PORTRAIT_720("720×1280", "9:16", 720, 1280),
    LANDSCAPE_720("1280×720", "16:9", 1280, 720),
    PORTRAIT_1080("1080×1920", "9:16", 1080, 1920),
    LANDSCAPE_1080("1920×1080", "16:9", 1920, 1080);

    val isCustomSize: Boolean
        get() = width != null && height != null
}

enum class QualityPreset(
    val label: String,
    val description: String,
    val bitrateFactor: Double,
    val stereoAudioBitrate: Int,
    val monoAudioBitrate: Int
) {
    COMPACT(
        label = "Compact",
        description = "Smaller YouTube-ready file",
        bitrateFactor = 0.58,
        stereoAudioBitrate = 128_000,
        monoAudioBitrate = 64_000
    ),
    YOUTUBE_STANDARD(
        label = "YouTube",
        description = "Recommended SDR bitrate",
        bitrateFactor = 1.0,
        stereoAudioBitrate = 160_000,
        monoAudioBitrate = 96_000
    ),
    HIGH_QUALITY(
        label = "High",
        description = "Extra detail, larger file",
        bitrateFactor = 1.35,
        stereoAudioBitrate = 192_000,
        monoAudioBitrate = 128_000
    )
}

enum class VideoCodecOption(
    val label: String,
    val mimeType: String,
    val bitrateMultiplier: Double,
    val shortName: String
) {
    H264(
        label = "H.264",
        mimeType = "video/avc",
        bitrateMultiplier = 1.0,
        shortName = "H.264"
    ),
    H265(
        label = "H.265",
        mimeType = "video/hevc",
        bitrateMultiplier = 0.65,
        shortName = "HEVC"
    )
}

enum class AudioLevelMode(
    val label: String,
    val description: String
) {
    AUTO_EVEN(
        label = "Auto Even",
        description = "Levels all clips to -16 dBFS (YouTube-friendly) with peak limiting"
    ),
    MATCH_FIRST(
        label = "Match #1",
        description = "Adjusts other clips to match Video 1's loudness"
    ),
    ORIGINAL(
        label = "Original",
        description = "Keeps every clip's original volume unchanged"
    )
}

/**
 * Measured loudness summary for a clip's audio track (dBFS).
 */
data class AudioLevelInfo(
    val rmsDb: Float,
    val peakDb: Float,
    val hasSignal: Boolean
) {
    fun computeGainDb(targetRmsDb: Float): Float {
        if (!hasSignal) return 0f
        val desiredDb = (targetRmsDb - rmsDb).coerceIn(-MAX_GAIN_DB, MAX_GAIN_DB)
        // Prevent boosting sample peaks past -1.0 dBFS
        val maxSafeDb = (-1.0f - peakDb)
        return minOf(desiredDb, maxSafeDb).coerceAtLeast(-MAX_GAIN_DB)
    }

    fun computeGainLinear(targetRmsDb: Float): Float {
        val db = computeGainDb(targetRmsDb)
        return Math.pow(10.0, db / 20.0).toFloat()
    }

    companion object {
        const val AUTO_EVEN_TARGET_DB = -16.0f
        const val MAX_GAIN_DB = 12.0f
    }
}

/**
 * Per-clip transform inside the output frame created by the first video.
 * - scale = 1f: exact Fit (whole video visible inside frame, centered)
 * - scale > 1f: zoomed in (crops overflow outside frame)
 * - scale < 1f: zoomed out (extra black margin around video)
 * - panX: shift as fraction of frame width (+right, -left)
 * - panY: shift as fraction of frame height (+down, -up)
 */
data class ClipTransform(
    val scale: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f
) {
    val isIdentity: Boolean
        get() = abs(scale - 1f) < 0.001f && abs(panX) < 0.001f && abs(panY) < 0.001f

    companion object {
        const val MIN_SCALE = 0.25f
        const val MAX_SCALE = 5.0f
        const val MAX_PAN = 2.0f
        val DEFAULT = ClipTransform()

        /**
         * Returns the scale factor that completely fills the frame (no black bars)
         * starting from the Fit base scale (1.0f).
         */
        fun fillScaleFor(clipAspect: Float, frameAspect: Float): Float {
            if (clipAspect <= 0f || frameAspect <= 0f) return 1f
            return max(clipAspect / frameAspect, frameAspect / clipAspect)
                .coerceIn(1f, MAX_SCALE)
        }
    }
}

/**
 * Per-clip basic color adjustments (-1f..+1f, 0f = unchanged).
 * Combines brightness, contrast, saturation (Rec.709), and tint (green <-> magenta)
 * into a single affine RGB transform shared identically between the Compose preview
 * and the Media3 OpenGL shader.
 */
data class ClipAdjustments(
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val tint: Float = 0f,
    val saturation: Float = 0f
) {
    val isIdentity: Boolean
        get() = abs(brightness) < 0.005f &&
            abs(contrast) < 0.005f &&
            abs(tint) < 0.005f &&
            abs(saturation) < 0.005f

    /**
     * Returns row-major 3x3 matrix (indices 0..8) and additive offset (indices 9..11, in 0..1 space).
     */
    fun toAffineRgb(): FloatArray {
        val b = brightness.coerceIn(-1f, 1f) * 0.40f
        val ct = contrast.coerceIn(-1f, 1f)
        val c = if (ct >= 0f) 1f + ct * 1.5f else 1f + ct * 0.8f
        val s = (1f + saturation.coerceIn(-1f, 1f)).coerceIn(0f, 2f)
        val tn = tint.coerceIn(-1f, 1f)
        val tintR = 1f + tn * 0.25f
        val tintG = 1f - tn * 0.28f
        val tintB = 1f + tn * 0.25f

        // 1. Brightness: v1 = v + b
        // 2. Contrast:   v2 = c * v1 + (0.5 - 0.5 * c)
        val o12 = c * b + 0.5f * (1f - c)

        // 3. Saturation around Rec.709 luminance
        val invS = 1f - s
        val rw = 0.2126f * invS
        val gw = 0.7152f * invS
        val bw = 0.0722f * invS

        val a00 = (rw + s) * c
        val a01 = gw * c
        val a02 = bw * c
        val a10 = rw * c
        val a11 = (gw + s) * c
        val a12 = bw * c
        val a20 = rw * c
        val a21 = gw * c
        val a22 = (bw + s) * c

        // Since row sums of saturation matrix equal 1.0, offset stays o12 before tint
        return floatArrayOf(
            a00 * tintR, a01 * tintR, a02 * tintR,
            a10 * tintG, a11 * tintG, a12 * tintG,
            a20 * tintB, a21 * tintB, a22 * tintB,
            o12 * tintR, o12 * tintG, o12 * tintB
        )
    }

    /**
     * Converts to Android/Compose 4x5 ColorMatrix (20 floats, offset in 0..255 space).
     */
    fun toAndroidColorMatrix(): FloatArray {
        val m = toAffineRgb()
        return floatArrayOf(
            m[0], m[1], m[2], 0f, m[9] * 255f,
            m[3], m[4], m[5], 0f, m[10] * 255f,
            m[6], m[7], m[8], 0f, m[11] * 255f,
            0f, 0f, 0f, 1f, 0f
        )
    }

    fun clamped(): ClipAdjustments = ClipAdjustments(
        brightness = brightness.coerceIn(-1f, 1f),
        contrast = contrast.coerceIn(-1f, 1f),
        tint = tint.coerceIn(-1f, 1f),
        saturation = saturation.coerceIn(-1f, 1f)
    )

    companion object {
        val DEFAULT = ClipAdjustments()
    }
}

enum class TransitionType(
    val label: String,
    val shortLabel: String,
    val needsOutgoingSnapshot: Boolean
) {
    CUT(label = "Cut", shortLabel = "Cut", needsOutgoingSnapshot = false),
    CROSS_DISSOLVE(label = "Cross Dissolve", shortLabel = "Dissolve", needsOutgoingSnapshot = true),
    FADE_BLACK(label = "Fade", shortLabel = "Fade", needsOutgoingSnapshot = false),
    FADE_WHITE(label = "Fade White", shortLabel = "White", needsOutgoingSnapshot = false),
    WIPE_LEFT(label = "Wipe Left", shortLabel = "Wipe ←", needsOutgoingSnapshot = true),
    WIPE_RIGHT(label = "Wipe Right", shortLabel = "Wipe →", needsOutgoingSnapshot = true),
    WIPE_UP(label = "Wipe Up", shortLabel = "Wipe ↑", needsOutgoingSnapshot = true),
    WIPE_DOWN(label = "Wipe Down", shortLabel = "Wipe ↓", needsOutgoingSnapshot = true)
}

data class ClipTransition(
    val type: TransitionType = TransitionType.CUT,
    val durationMs: Long = DEFAULT_DURATION_MS
) {
    val isCut: Boolean
        get() = type == TransitionType.CUT

    companion object {
        const val DEFAULT_DURATION_MS = 600L
        val DURATION_OPTIONS_MS = listOf(300L, 600L, 900L, 1200L)
        val DEFAULT = ClipTransition()
    }
}

data class VideoClip(
    val id: String,
    val uri: Uri,
    val displayName: String,
    val durationMs: Long,
    val fileSizeBytes: Long,
    val hasVideo: Boolean,
    val rawWidth: Int,
    val rawHeight: Int,
    val rotationDegrees: Int,
    val displayWidth: Int,
    val displayHeight: Int,
    val frameRate: Float,
    val videoMime: String?,
    val videoBitrate: Int,
    val isHdr: Boolean,
    val hasAudio: Boolean,
    val audioMime: String?,
    val sampleRate: Int,
    val channelCount: Int,
    val audioBitrate: Int,
    val thumbnail: Bitmap?,
    val transform: ClipTransform = ClipTransform.DEFAULT,
    val audioLevel: AudioLevelInfo? = null,
    val trimStartMs: Long = 0L,
    val trimEndMs: Long? = null,
    val adjustments: ClipAdjustments = ClipAdjustments.DEFAULT,
    val transitionAfter: ClipTransition = ClipTransition.DEFAULT
) {
    val effectiveTrimEndMs: Long
        get() = (trimEndMs ?: durationMs).coerceIn(0L, durationMs)

    val trimmedDurationMs: Long
        get() = (effectiveTrimEndMs - trimStartMs).coerceAtLeast(0L)

    val isTrimmed: Boolean
        get() = durationMs > 0L && (trimStartMs > 20L || effectiveTrimEndMs < durationMs - 20L)

    val hasColorEdits: Boolean
        get() = !adjustments.isIdentity

    val hasEdits: Boolean
        get() = isTrimmed || hasColorEdits

    val aspectRatio: Float
        get() = if (displayHeight > 0) displayWidth.toFloat() / displayHeight.toFloat() else 16f / 9f

    val videoCodecLabel: String
        get() = when (videoMime?.lowercase(Locale.ROOT)) {
            "video/avc" -> "H.264"
            "video/hevc" -> "H.265"
            "video/mp4v-es" -> "MPEG-4"
            "video/mpeg2" -> "MPEG-2"
            "video/x-vnd.on2.vp9", "video/vp9" -> "VP9"
            "video/x-vnd.on2.vp8", "video/vp8" -> "VP8"
            "video/av01", "video/av1" -> "AV1"
            "video/divx" -> "DivX"
            null -> "No video"
            else -> videoMime.substringAfter('/').uppercase(Locale.ROOT)
        }

    val audioCodecLabel: String
        get() = when (audioMime?.lowercase(Locale.ROOT)) {
            "audio/mp4a-latm" -> "AAC"
            "audio/mpeg", "audio/mpeg-l1", "audio/mpeg-l2" -> "MP3"
            "audio/opus" -> "Opus"
            "audio/vorbis" -> "Vorbis"
            "audio/flac" -> "FLAC"
            "audio/alac" -> "ALAC"
            "audio/ac3" -> "AC-3"
            "audio/eac3", "audio/eac3-joc" -> "E-AC-3"
            "audio/raw", "audio/pcm" -> "PCM"
            "audio/3gpp", "audio/amr-wb" -> "AMR"
            null -> "No audio"
            else -> audioMime.substringAfter('/').uppercase(Locale.ROOT)
        }

    val channelLabel: String
        get() = when (channelCount) {
            0 -> ""
            1 -> "Mono"
            2 -> "Stereo"
            6 -> "5.1"
            8 -> "7.1"
            else -> "${channelCount}ch"
        }

    val aspectRatioLabel: String
        get() = FormatUtils.formatAspectRatio(displayWidth, displayHeight)
}

data class ReferenceSpec(
    val width: Int,
    val height: Int,
    val frameRate: Int,
    val hasAudio: Boolean,
    val sampleRate: Int,
    val channelCount: Int,
    val referenceVideoBitrate: Int,
    val referenceAudioBitrate: Int,
    val aspectRatioLabel: String,
    val videoCodecLabel: String,
    val audioCodecLabel: String
) {
    val aspectRatio: Float
        get() = if (height > 0) width.toFloat() / height.toFloat() else 16f / 9f

    val targetAudioSummary: String
        get() {
            if (!hasAudio) return "No audio"
            val kHz = if (sampleRate % 1000 == 0) {
                "${sampleRate / 1000} kHz"
            } else {
                String.format(Locale.US, "%.1f kHz", sampleRate / 1000.0)
            }
            val ch = when (channelCount) {
                1 -> "Mono"
                2 -> "Stereo"
                else -> "${channelCount}ch"
            }
            return "AAC $kHz $ch"
        }

    companion object {
        fun fromClip(
            clip: VideoClip,
            frameOption: FrameOption = FrameOption.FIRST_VIDEO
        ): ReferenceSpec {
            val width = ensureEven(frameOption.width ?: clip.displayWidth)
            val height = ensureEven(frameOption.height ?: clip.displayHeight)
            val fps = clip.frameRate.takeIf { it > 0f }?.roundToInt()?.coerceIn(15, 60) ?: 30
            val sampleRate = if (clip.hasAudio && clip.sampleRate in 8_000..96_000) {
                clip.sampleRate
            } else {
                48_000
            }
            val channels = if (clip.hasAudio) {
                if (clip.channelCount <= 1) 1 else 2
            } else {
                0
            }
            return ReferenceSpec(
                width = width,
                height = height,
                frameRate = fps,
                hasAudio = clip.hasAudio,
                sampleRate = sampleRate,
                channelCount = channels,
                referenceVideoBitrate = clip.videoBitrate,
                referenceAudioBitrate = clip.audioBitrate,
                aspectRatioLabel = FormatUtils.formatAspectRatio(width, height),
                videoCodecLabel = clip.videoCodecLabel,
                audioCodecLabel = clip.audioCodecLabel
            )
        }

        fun ensureEven(value: Int): Int {
            if (value <= 2) return 2
            return value and 1.inv()
        }
    }
}

data class EncodingPlan(
    val videoBitrate: Int,
    val audioBitrate: Int,
    val estimatedSizeBytes: Long,
    val codec: VideoCodecOption,
    val preset: QualityPreset
)

data class ExportProgress(
    val progressPercent: Int,
    val elapsedMs: Long,
    val estimatedRemainingMs: Long?,
    val statusText: String
)

data class ExportSuccess(
    val savedUri: Uri,
    val displayPath: String,
    val fileName: String,
    val outputSizeBytes: Long,
    val inputTotalSizeBytes: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val codecLabel: String,
    val hasAudio: Boolean
)

data class JoinUiState(
    val clips: List<VideoClip> = emptyList(),
    val selectedIndex: Int = 0,
    val isProbing: Boolean = false,
    val probingMessage: String = "",
    val showJoinDialog: Boolean = false,
    val editingClipIndex: Int? = null,
    val frameOption: FrameOption = FrameOption.FIRST_VIDEO,
    val languageCode: String? = null,
    val themeId: String = "dark",
    val audioLevelMode: AudioLevelMode = AudioLevelMode.AUTO_EVEN,
    val preset: QualityPreset = QualityPreset.COMPACT,
    val codec: VideoCodecOption = VideoCodecOption.H264,
    val outputName: String = "",
    val outputNameEditedByUser: Boolean = false,
    val isExporting: Boolean = false,
    val exportProgress: ExportProgress? = null,
    val exportSuccess: ExportSuccess? = null,
    val errorMessage: String? = null
) {
    val referenceSpec: ReferenceSpec?
        get() = clips.firstOrNull { it.hasVideo }?.let { ReferenceSpec.fromClip(it, frameOption) }

    val activeClip: VideoClip?
        get() = clips.getOrNull(selectedIndex.coerceIn(0, (clips.size - 1).coerceAtLeast(0)))

    val editingClip: VideoClip?
        get() = editingClipIndex?.let { clips.getOrNull(it) }

    val totalDurationMs: Long
        get() = clips.sumOf { it.trimmedDurationMs }

    val totalInputSizeBytes: Long
        get() = clips.sumOf { it.fileSizeBytes }

    val effectiveOutputName: String
        get() {
            val raw = outputName.trim()
            val cleaned = if (raw.isEmpty()) {
                generateDefaultOutputName()
            } else {
                raw.substringBeforeLast(".mp4", raw)
                    .replace(Regex("[\\\\/:*?\"<>|]"), "_")
                    .trim()
                    .take(MAX_OUTPUT_BASE_NAME_LENGTH)
                    .trimEnd(' ', '.', '_', '-')
                    .ifEmpty { generateDefaultOutputName() }
            }
            return "$cleaned.mp4"
        }

    companion object {
        const val MAX_OUTPUT_BASE_NAME_LENGTH = 40

        /**
         * Returns a short timestamp-based default name like "JV1234567"
         * (last 7 digits of Unix epoch seconds — unique across ~115 days).
         */
        fun generateDefaultOutputName(nowMs: Long = System.currentTimeMillis()): String {
            val shortTs = ((nowMs / 1000L) % 10_000_000L)
                .coerceAtLeast(0L)
                .toString()
                .padStart(7, '0')
            return "JV$shortTs"
        }
    }
}

object FormatUtils {
    fun formatDuration(durationMs: Long): String {
        val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }

    fun formatDurationPrecise(durationMs: Long): String {
        val clamped = durationMs.coerceAtLeast(0L)
        val tenths = (clamped % 1000L) / 100L
        val totalSeconds = clamped / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d.%d", hours, minutes, seconds, tenths)
        } else {
            String.format(Locale.US, "%d:%02d.%d", minutes, seconds, tenths)
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatBitrate(bps: Int): String {
        if (bps <= 0) return "-"
        return if (bps >= 1_000_000) {
            String.format(Locale.US, "%.1f Mbps", bps / 1_000_000.0)
        } else {
            "${(bps / 1000.0).roundToInt()} kbps"
        }
    }

    fun formatFps(fps: Float): String {
        if (fps <= 0f) return "-"
        val rounded = fps.roundToInt()
        return if (abs(fps - rounded) < 0.08f) {
            "$rounded fps"
        } else {
            String.format(Locale.US, "%.2f fps", fps)
        }
    }

    fun formatAspectRatio(width: Int, height: Int): String {
        if (width <= 0 || height <= 0) return "-"
        val g = gcd(width, height)
        val w = width / g
        val h = height / g
        if (w <= 21 && h <= 21) return "$w:$h"
        val ratio = width.toFloat() / height.toFloat()
        return when {
            abs(ratio - 16f / 9f) < 0.03f -> "16:9"
            abs(ratio - 9f / 16f) < 0.03f -> "9:16"
            abs(ratio - 4f / 3f) < 0.03f -> "4:3"
            abs(ratio - 3f / 4f) < 0.03f -> "3:4"
            abs(ratio - 1f) < 0.03f -> "1:1"
            abs(ratio - 21f / 9f) < 0.05f -> "21:9"
            abs(ratio - 2.39f) < 0.05f -> "2.39:1"
            abs(ratio - 9f / 21f) < 0.05f -> "9:21"
            else -> String.format(Locale.US, "%.2f:1", ratio)
        }
    }

    private fun gcd(a: Int, b: Int): Int {
        var x = a
        var y = b
        while (y != 0) {
            val t = x % y
            x = y
            y = t
        }
        return x.coerceAtLeast(1)
    }
}

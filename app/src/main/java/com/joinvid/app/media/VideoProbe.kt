package com.joinvid.app.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.inspector.MetadataRetriever
import androidx.media3.inspector.frame.FrameExtractor
import com.google.common.util.concurrent.ListenableFuture
import com.joinvid.app.model.ReferenceSpec
import com.joinvid.app.model.VideoClip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ExecutionException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Inspects video URIs using Media3's MetadataRetriever (primary) so modern YouTube
 * codecs like VP9, AV1, Opus, Vorbis, and FLAC inside MP4/WebM/MKV/MOV are all
 * recognized reliably, with MediaExtractor & MediaMetadataRetriever as fallbacks.
 */
@OptIn(UnstableApi::class)
object VideoProbe {

    suspend fun probe(context: Context, uri: Uri): Result<VideoClip> = withContext(Dispatchers.IO) {
        runCatching {
            val displayName = queryDisplayName(context, uri)
            val fileSize = queryFileSize(context, uri)

            var hasVideo = false
            var rawWidth = 0
            var rawHeight = 0
            var rotation = 0
            var frameRate = 0f
            var videoMime: String? = null
            var videoBitrate = 0
            var isHdr = false

            var hasAudio = false
            var audioMime: String? = null
            var sampleRate = 0
            var channelCount = 0
            var audioBitrate = 0

            var durationMs = 0L

            // 1. Primary probe via Media3 MetadataRetriever (supports VP9, AV1, Opus, H.264, H.265, FLAC, Vorbis in MP4/WebM/MKV/MOV)
            runCatching {
                val mediaItem = MediaItem.fromUri(uri)
                MetadataRetriever.Builder(context, mediaItem).build().use { retriever ->
                    val trackGroups = retriever.retrieveTrackGroups().awaitFuture()
                    for (i in 0 until trackGroups.length) {
                        val format = trackGroups[i].getFormat(0)
                        val mime = normalizeMime(format.sampleMimeType, format.codecs) ?: continue
                        if (!hasVideo && MimeTypes.isVideo(mime)) {
                            hasVideo = true
                            videoMime = mime
                            if (format.width != Format.NO_VALUE && format.width > 0) {
                                rawWidth = format.width
                            }
                            if (format.height != Format.NO_VALUE && format.height > 0) {
                                rawHeight = format.height
                            }
                            if (format.rotationDegrees != Format.NO_VALUE) {
                                rotation = format.rotationDegrees
                            }
                            if (format.frameRate != Format.NO_VALUE.toFloat() && format.frameRate > 0f) {
                                frameRate = format.frameRate
                            }
                            val br = sequenceOf(format.bitrate, format.averageBitrate, format.peakBitrate)
                                .firstOrNull { it != Format.NO_VALUE && it > 0 } ?: 0
                            if (br > 0) videoBitrate = br

                            val transfer = format.colorInfo?.colorTransfer ?: Format.NO_VALUE
                            if (transfer == C.COLOR_TRANSFER_ST2084 || transfer == C.COLOR_TRANSFER_HLG) {
                                isHdr = true
                            }
                        } else if (!hasAudio && MimeTypes.isAudio(mime)) {
                            hasAudio = true
                            audioMime = mime
                            if (format.sampleRate != Format.NO_VALUE && format.sampleRate > 0) {
                                sampleRate = format.sampleRate
                            }
                            if (format.channelCount != Format.NO_VALUE && format.channelCount > 0) {
                                channelCount = format.channelCount
                            }
                            val br = sequenceOf(format.bitrate, format.averageBitrate, format.peakBitrate)
                                .firstOrNull { it != Format.NO_VALUE && it > 0 } ?: 0
                            if (br > 0) audioBitrate = br
                        }
                    }

                    runCatching {
                        val durUs = retriever.retrieveDurationUs().awaitFuture()
                        if (durUs != C.TIME_UNSET && durUs > 0L) {
                            durationMs = maxOf(durationMs, durUs / 1000L)
                        }
                    }
                }
            }

            // 2. Supplement missing fields (or fallback completely) via platform MediaExtractor
            if (!hasVideo || rawWidth <= 0 || rawHeight <= 0 || durationMs <= 0L || (hasAudio && sampleRate <= 0)) {
                val extractor = MediaExtractor()
                try {
                    extractor.setDataSource(context, uri, null)
                    for (i in 0 until extractor.trackCount) {
                        val format = extractor.getTrackFormat(i)
                        val mime = normalizeMime(format.getString(MediaFormat.KEY_MIME), null) ?: continue
                        if (mime.startsWith("video/")) {
                            if (!hasVideo) {
                                hasVideo = true
                                videoMime = mime
                            }
                            if (rawWidth <= 0) rawWidth = format.getIntOrDefault(MediaFormat.KEY_WIDTH, 0)
                            if (rawHeight <= 0) rawHeight = format.getIntOrDefault(MediaFormat.KEY_HEIGHT, 0)
                            if (rotation == 0) rotation = format.getIntOrDefault(MediaFormat.KEY_ROTATION, 0)
                            if (frameRate <= 0f) frameRate = format.getFloatOrIntFrameRate()
                            if (videoBitrate <= 0) videoBitrate = format.getIntOrDefault(MediaFormat.KEY_BIT_RATE, 0)
                            val trackDurUs = format.getLongOrDefault(MediaFormat.KEY_DURATION, 0L)
                            if (trackDurUs > 0L) {
                                durationMs = maxOf(durationMs, trackDurUs / 1000L)
                            }
                            if (!isHdr && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                                val transfer = format.getIntOrDefault(MediaFormat.KEY_COLOR_TRANSFER, 0)
                                if (transfer == MediaFormat.COLOR_TRANSFER_ST2084 ||
                                    transfer == MediaFormat.COLOR_TRANSFER_HLG
                                ) {
                                    isHdr = true
                                }
                            }
                        } else if (mime.startsWith("audio/")) {
                            if (!hasAudio) {
                                hasAudio = true
                                audioMime = mime
                            }
                            if (sampleRate <= 0) sampleRate = format.getIntOrDefault(MediaFormat.KEY_SAMPLE_RATE, 0)
                            if (channelCount <= 0) channelCount = format.getIntOrDefault(MediaFormat.KEY_CHANNEL_COUNT, 0)
                            if (audioBitrate <= 0) audioBitrate = format.getIntOrDefault(MediaFormat.KEY_BIT_RATE, 0)
                            val trackDurUs = format.getLongOrDefault(MediaFormat.KEY_DURATION, 0L)
                            if (trackDurUs > 0L) {
                                durationMs = maxOf(durationMs, trackDurUs / 1000L)
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Ignore platform extractor failures when Media3 already parsed the file
                } finally {
                    extractor.release()
                }
            }

            // 3. Supplement metadata & extract thumbnail via platform MediaMetadataRetriever
            var thumbnail: Bitmap? = null
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                if (rawWidth <= 0) {
                    rawWidth = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                        ?.toIntOrNull() ?: 0
                }
                if (rawHeight <= 0) {
                    rawHeight = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                        ?.toIntOrNull() ?: 0
                }
                if (rotation == 0) {
                    rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                        ?.toIntOrNull() ?: 0
                }
                if (durationMs <= 0L) {
                    durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                }
                if (frameRate <= 0f) {
                    frameRate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                        ?.toFloatOrNull() ?: 0f
                }
                if (videoBitrate <= 0) {
                    val totalBitrate = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                        ?.toIntOrNull() ?: 0
                    if (totalBitrate > 0) {
                        videoBitrate = (totalBitrate - audioBitrate).coerceAtLeast(100_000)
                    }
                }
                if (frameRate <= 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && durationMs > 0L) {
                    val frameCount = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)
                        ?.toLongOrNull() ?: 0L
                    if (frameCount > 0L) {
                        frameRate = (frameCount * 1000f) / durationMs.toFloat()
                    }
                }
                thumbnail = extractPlatformThumbnail(retriever, durationMs)
            } catch (_: Exception) {
                // Keep extracted metadata even if platform retriever fails on VP9/AV1/Opus
            } finally {
                try {
                    retriever.release()
                } catch (_: Exception) {
                }
            }

            if (!hasVideo) {
                throw IllegalArgumentException("\"$displayName\" does not contain a recognized video track.")
            }

            if (rawWidth <= 0 || rawHeight <= 0) {
                throw IllegalArgumentException("Could not determine video dimensions for \"$displayName\".")
            }

            // 4. Fallback thumbnail via Media3 FrameExtractor for VP9 / AV1 / WebM / MKV
            if (thumbnail == null) {
                thumbnail = extractMedia3Thumbnail(context, uri, durationMs)
            }

            // 5. Measure loudness (gated RMS & peak dBFS) for automatic audio leveling
            val audioLevel = if (hasAudio) {
                AudioLevelAnalyzer.analyze(context, uri, durationMs)
            } else {
                null
            }

            val normalizedRot = ((rotation % 360) + 360) % 360
            val swapDimensions = normalizedRot == 90 || normalizedRot == 270
            val displayWidth = ReferenceSpec.ensureEven(if (swapDimensions) rawHeight else rawWidth)
            val displayHeight = ReferenceSpec.ensureEven(if (swapDimensions) rawWidth else rawHeight)

            // Fallback video bitrate from file size and duration if codec metadata omitted it
            if (videoBitrate <= 0 && fileSize > 0L && durationMs > 0L) {
                val totalBps = ((fileSize * 8L * 1000L) / durationMs).toInt()
                videoBitrate = (totalBps - audioBitrate).coerceAtLeast(100_000)
            }

            VideoClip(
                id = UUID.randomUUID().toString(),
                uri = uri,
                displayName = displayName,
                durationMs = durationMs,
                fileSizeBytes = fileSize,
                hasVideo = true,
                rawWidth = rawWidth,
                rawHeight = rawHeight,
                rotationDegrees = normalizedRot,
                displayWidth = displayWidth,
                displayHeight = displayHeight,
                frameRate = frameRate.takeIf { it in 1f..120f } ?: 30f,
                videoMime = videoMime,
                videoBitrate = videoBitrate,
                isHdr = isHdr,
                hasAudio = hasAudio,
                audioMime = audioMime,
                sampleRate = if (hasAudio && sampleRate <= 0 && audioMime == MimeTypes.AUDIO_OPUS) {
                    48_000
                } else {
                    sampleRate
                },
                channelCount = if (hasAudio && channelCount <= 0) 2 else channelCount,
                audioBitrate = audioBitrate,
                thumbnail = thumbnail,
                audioLevel = audioLevel
            )
        }
    }

    private fun normalizeMime(rawMime: String?, codecs: String?): String? {
        val m = rawMime?.lowercase(Locale.ROOT)
        if (m != null && m != "application/octet-stream" && m != "video/unknown") {
            return when (m) {
                "video/vp9" -> MimeTypes.VIDEO_VP9
                "video/vp8" -> MimeTypes.VIDEO_VP8
                "video/av1" -> MimeTypes.VIDEO_AV1
                else -> m
            }
        }
        val c = codecs?.lowercase(Locale.ROOT) ?: return rawMime
        return when {
            c.startsWith("vp09") || c.startsWith("vp9") -> MimeTypes.VIDEO_VP9
            c.startsWith("vp08") || c.startsWith("vp8") -> MimeTypes.VIDEO_VP8
            c.startsWith("av01") -> MimeTypes.VIDEO_AV1
            c.startsWith("avc1") || c.startsWith("avc3") -> MimeTypes.VIDEO_H264
            c.startsWith("hvc1") || c.startsWith("hev1") -> MimeTypes.VIDEO_H265
            c.startsWith("opus") -> MimeTypes.AUDIO_OPUS
            c.startsWith("mp4a") -> MimeTypes.AUDIO_AAC
            c.startsWith("flac") -> MimeTypes.AUDIO_FLAC
            c.startsWith("vorbis") -> MimeTypes.AUDIO_VORBIS
            else -> rawMime
        }
    }

    private suspend fun extractMedia3Thumbnail(
        context: Context,
        uri: Uri,
        durationMs: Long
    ): Bitmap? = withContext(Dispatchers.Main) {
        val posMs = when {
            durationMs > 2_000L -> 1_000L
            durationMs > 200L -> durationMs / 2L
            else -> 0L
        }
        runCatching {
            val mediaItem = MediaItem.fromUri(uri)
            FrameExtractor.Builder(context, mediaItem)
                .setEffects(listOf(Presentation.createForHeight(540)))
                .build()
                .use { extractor ->
                    val frame = extractor.getFrame(posMs).awaitFuture()
                    scaleDownIfNeeded(frame.bitmap, 720, copyIfUnchanged = true)
                }
        }.getOrNull()
    }

    private fun extractPlatformThumbnail(retriever: MediaMetadataRetriever, durationMs: Long): Bitmap? {
        val timeUs = when {
            durationMs > 2_000L -> 1_000_000L
            durationMs > 200L -> (durationMs / 2L) * 1000L
            else -> 0L
        }
        val frame = retriever.getFrameAtTime(timeUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            ?: retriever.getFrameAtTime(0L)
            ?: return null
        return scaleDownIfNeeded(frame, 720, copyIfUnchanged = false)
    }

    private fun scaleDownIfNeeded(
        frame: Bitmap,
        maxSide: Int,
        copyIfUnchanged: Boolean
    ): Bitmap {
        val w = frame.width
        val h = frame.height
        if (w <= maxSide && h <= maxSide) {
            return if (copyIfUnchanged) {
                frame.copy(frame.config ?: Bitmap.Config.ARGB_8888, false)
            } else {
                frame
            }
        }
        val scale = maxSide.toFloat() / maxOf(w, h).toFloat()
        val scaledW = (w * scale).toInt().coerceAtLeast(1)
        val scaledH = (h * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(frame, scaledW, scaledH, true)
        if (!copyIfUnchanged && scaled !== frame) {
            frame.recycle()
        }
        return scaled
    }

    private suspend fun <T> ListenableFuture<T>.awaitFuture(): T =
        suspendCancellableCoroutine { cont ->
            addListener(
                {
                    if (isCancelled) {
                        cont.cancel()
                        return@addListener
                    }
                    try {
                        @Suppress("UNCHECKED_CAST")
                        cont.resume(get())
                    } catch (e: ExecutionException) {
                        cont.resumeWithException(e.cause ?: e)
                    } catch (t: Throwable) {
                        cont.resumeWithException(t)
                    }
                },
                { runnable -> runnable.run() }
            )
            cont.invokeOnCancellation { cancel(false) }
        }

    private fun queryDisplayName(context: Context, uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else null
                }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "video.mp4"
    }

    private fun queryFileSize(context: Context, uri: Uri): Long {
        val queried = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (idx >= 0 && !cursor.isNull(idx)) cursor.getLong(idx) else -1L
                    } else -1L
                }
        }.getOrNull() ?: -1L
        if (queried > 0L) return queried

        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
        }.getOrDefault(0L).coerceAtLeast(0L)
    }

    private fun MediaFormat.getIntOrDefault(key: String, default: Int): Int {
        return if (containsKey(key)) {
            runCatching { getInteger(key) }.getOrDefault(default)
        } else {
            default
        }
    }

    private fun MediaFormat.getLongOrDefault(key: String, default: Long): Long {
        return if (containsKey(key)) {
            runCatching { getLong(key) }.getOrDefault(default)
        } else {
            default
        }
    }

    private fun MediaFormat.getFloatOrIntFrameRate(): Float {
        if (!containsKey(MediaFormat.KEY_FRAME_RATE)) return 0f
        return runCatching { getFloat(MediaFormat.KEY_FRAME_RATE) }
            .getOrElse {
                runCatching { getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }
                    .getOrDefault(0f)
            }
    }
}

package com.joinvid.app.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.inspector.frame.FrameExtractor
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.concurrent.ExecutionException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Extracts single preview frames and timeline filmstrips for the Edit screen,
 * using MediaMetadataRetriever primarily and Media3 FrameExtractor as a fallback
 * for codecs like VP9/AV1/WebM/MKV.
 */
@OptIn(UnstableApi::class)
object FramePreviewExtractor {

    suspend fun extractFrame(
        context: Context,
        uri: Uri,
        timeMs: Long,
        durationMs: Long,
        maxSide: Int = 720,
        exact: Boolean = true
    ): Bitmap? = withContext(Dispatchers.IO) {
        val clampedMs = timeMs.coerceIn(0L, (durationMs - 30L).coerceAtLeast(0L))
        val platform = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                val option = if (exact) {
                    MediaMetadataRetriever.OPTION_CLOSEST
                } else {
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                }
                val frame = retriever.getFrameAtTime(clampedMs * 1000L, option)
                    ?: retriever.getFrameAtTime(clampedMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                frame?.let { scaleDown(it, maxSide, copyIfUnchanged = false) }
            } finally {
                runCatching { retriever.release() }
            }
        }.getOrNull()

        if (platform != null) return@withContext platform
        if (!currentCoroutineContext().isActive) return@withContext null

        extractMedia3Frame(context, uri, clampedMs, maxSide)
    }

    suspend fun extractFilmstrip(
        context: Context,
        uri: Uri,
        durationMs: Long,
        count: Int = 8,
        thumbMaxSide: Int = 140
    ): List<Bitmap> = withContext(Dispatchers.IO) {
        if (count <= 0 || durationMs <= 0L) return@withContext emptyList()
        val timesMs = (0 until count).map { idx ->
            if (count == 1) 0L
            else ((durationMs - 40L).coerceAtLeast(0L) * idx) / (count - 1)
        }

        val results = mutableListOf<Bitmap>()
        val platformOk = runCatching {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(context, uri)
                for (t in timesMs) {
                    if (!currentCoroutineContext().isActive) break
                    val frame = retriever.getFrameAtTime(
                        t * 1000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                    ) ?: continue
                    results.add(scaleDown(frame, thumbMaxSide, copyIfUnchanged = false))
                }
            } finally {
                runCatching { retriever.release() }
            }
            results.isNotEmpty()
        }.getOrDefault(false)

        if (platformOk) return@withContext results
        if (!currentCoroutineContext().isActive) return@withContext emptyList()

        // Fallback via Media3 FrameExtractor (VP9 / AV1 / WebM / MKV)
        withContext(Dispatchers.Main) {
            runCatching {
                val mediaItem = MediaItem.fromUri(uri)
                FrameExtractor.Builder(context, mediaItem)
                    .setEffects(listOf(Presentation.createForHeight(160)))
                    .build()
                    .use { extractor ->
                        val fallback = mutableListOf<Bitmap>()
                        for (t in timesMs) {
                            if (!currentCoroutineContext().isActive) break
                            val frame = extractor.getFrame(t).awaitFuture()
                            fallback.add(scaleDown(frame.bitmap, thumbMaxSide, copyIfUnchanged = true))
                        }
                        fallback
                    }
            }.getOrDefault(emptyList())
        }
    }

    private suspend fun extractMedia3Frame(
        context: Context,
        uri: Uri,
        timeMs: Long,
        maxSide: Int
    ): Bitmap? = withContext(Dispatchers.Main) {
        runCatching {
            val mediaItem = MediaItem.fromUri(uri)
            FrameExtractor.Builder(context, mediaItem)
                .setEffects(listOf(Presentation.createForHeight(minOf(maxSide, 540))))
                .build()
                .use { extractor ->
                    val frame = extractor.getFrame(timeMs).awaitFuture()
                    scaleDown(frame.bitmap, maxSide, copyIfUnchanged = true)
                }
        }.getOrNull()
    }

    private fun scaleDown(frame: Bitmap, maxSide: Int, copyIfUnchanged: Boolean): Bitmap {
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
}

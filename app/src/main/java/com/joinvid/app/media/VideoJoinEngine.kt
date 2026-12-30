package com.joinvid.app.media

import android.content.Context
import android.graphics.Matrix
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.metrics.LogSessionId
import android.os.Handler
import android.os.Looper
import android.view.Surface
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.Clock
import androidx.media3.common.util.Size
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.Presentation
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.transformer.AudioEncoderSettings
import androidx.media3.transformer.Codec
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultAssetLoaderFactory
import androidx.media3.transformer.DefaultDecoderFactory
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.InAppMp4Muxer
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.joinvid.app.model.AudioLevelInfo
import com.joinvid.app.model.AudioLevelMode
import com.joinvid.app.model.ClipTransform
import com.joinvid.app.model.EncodingPlan
import com.joinvid.app.model.ExportProgress
import com.joinvid.app.model.ReferenceSpec
import com.joinvid.app.model.TransitionType
import com.joinvid.app.model.VideoClip
import com.joinvid.app.ui.AppStrings
import java.io.File
import kotlin.math.abs

/**
 * Orchestrates Media3 Transformer to recode and concatenate video clips using the
 * first video's frame size, FPS, and audio track as the reference, applying each
 * clip's exact user-chosen scale and pan transform inside the frame.
 */
@OptIn(UnstableApi::class)
class VideoJoinEngine(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private var transformer: Transformer? = null
    private var currentOutputFile: File? = null
    private var startTimeMs: Long = 0L
    private var isActive: Boolean = false
    private val progressHolder = ProgressHolder()

    private var onProgressCallback: ((ExportProgress) -> Unit)? = null

    private val progressRunnable = object : Runnable {
        override fun run() {
            val activeTransformer = transformer ?: return
            if (!isActive) return

            val state = activeTransformer.getProgress(progressHolder)
            val elapsed = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(0L)
            val percent = when (state) {
                Transformer.PROGRESS_STATE_AVAILABLE -> progressHolder.progress.coerceIn(0, 100)
                else -> 0
            }
            val etaMs = if (percent in 2..99 && elapsed > 1_000L) {
                ((elapsed * (100L - percent)) / percent).coerceAtLeast(0L)
            } else {
                null
            }
            val s = AppStrings.current
            val statusText = when {
                state == Transformer.PROGRESS_STATE_WAITING_FOR_AVAILABILITY -> s.preparingClips
                percent == 0 -> s.initializingEncoder
                percent >= 99 -> s.finalizingMp4
                else -> s.recodingAndJoining
            }
            onProgressCallback?.invoke(
                ExportProgress(
                    progressPercent = percent,
                    elapsedMs = elapsed,
                    estimatedRemainingMs = etaMs,
                    statusText = statusText
                )
            )
            mainHandler.postDelayed(this, PROGRESS_POLL_MS)
        }
    }

    private enum class DecoderStrategy {
        DEFAULT,
        HARDWARE_ONLY,
        PREFER_SOFTWARE
    }

    private data class AttemptConfig(
        val decoderStrategy: DecoderStrategy,
        val relaxVideoFormat: Boolean,
        val startsAtKeyFrame: Boolean
    ) {
        fun shortLabel(): String = buildString {
            append(
                when (decoderStrategy) {
                    DecoderStrategy.DEFAULT -> "default"
                    DecoderStrategy.HARDWARE_ONLY -> "hw-only"
                    DecoderStrategy.PREFER_SOFTWARE -> "sw"
                }
            )
            if (relaxVideoFormat) append("+relaxed")
            if (startsAtKeyFrame) append("+keyframe")
        }
    }

    private class RelaxedVideoDecoderFactory(
        private val delegate: DefaultDecoderFactory
    ) : Codec.DecoderFactory {
        override fun createForAudioDecoding(
            format: Format,
            logSessionId: LogSessionId?
        ): Codec = delegate.createForAudioDecoding(format, logSessionId)

        override fun createForVideoDecoding(
            format: Format,
            outputSurface: Surface,
            requestSdrToneMapping: Boolean,
            logSessionId: LogSessionId?
        ): Codec {
            val relaxed = format.buildUpon()
                .setCodecs(null)
                .setMaxInputSize(Format.NO_VALUE)
                .build()
            return delegate.createForVideoDecoding(
                relaxed,
                outputSurface,
                requestSdrToneMapping,
                logSessionId
            )
        }
    }

    fun start(
        clips: List<VideoClip>,
        reference: ReferenceSpec,
        plan: EncodingPlan,
        audioLevelMode: AudioLevelMode,
        onProgress: (ExportProgress) -> Unit,
        onSuccess: (File) -> Unit,
        onError: (String) -> Unit
    ) {
        cancel()
        if (clips.isEmpty()) {
            onError("Load at least one video to export.")
            return
        }

        val outputFile = File(context.cacheDir, "joinvid_${System.currentTimeMillis()}.mp4")
        currentOutputFile = outputFile
        onProgressCallback = onProgress
        startTimeMs = System.currentTimeMillis()
        isActive = true

        startAttempt(
            clips = clips,
            reference = reference,
            plan = plan,
            audioLevelMode = audioLevelMode,
            outputFile = outputFile,
            attempt = AttemptConfig(
                decoderStrategy = DecoderStrategy.DEFAULT,
                relaxVideoFormat = false,
                startsAtKeyFrame = false
            ),
            attemptedStrategies = emptySet(),
            attemptLogs = emptyList(),
            onProgress = onProgress,
            onSuccess = onSuccess,
            onError = onError
        )
    }

    private fun startAttempt(
        clips: List<VideoClip>,
        reference: ReferenceSpec,
        plan: EncodingPlan,
        audioLevelMode: AudioLevelMode,
        outputFile: File,
        attempt: AttemptConfig,
        attemptedStrategies: Set<AttemptConfig>,
        attemptLogs: List<String>,
        onProgress: (ExportProgress) -> Unit,
        onSuccess: (File) -> Unit,
        onError: (String) -> Unit
    ) {
        if (!isActive) return
        val seenAttempts = attemptedStrategies + attempt
        safeDelete(outputFile)

        try {
            val targetRmsDb: Float? = when (audioLevelMode) {
                AudioLevelMode.ORIGINAL -> null
                AudioLevelMode.AUTO_EVEN -> AudioLevelInfo.AUTO_EVEN_TARGET_DB
                AudioLevelMode.MATCH_FIRST -> clips.firstOrNull { it.hasAudio }
                    ?.audioLevel
                    ?.takeIf { it.hasSignal }
                    ?.rmsDb
                    ?.coerceIn(-26f, -10f)
                    ?: AudioLevelInfo.AUTO_EVEN_TARGET_DB
            }

            // Pre-compute effective transition specs for each boundary (clip[i] -> clip[i+1])
            val boundaryCount = (clips.size - 1).coerceAtLeast(0)
            val joinTypes = Array(boundaryCount) { TransitionType.CUT }
            val joinDurationsUs = LongArray(boundaryCount)
            val joinStores = arrayOfNulls<TransitionFrameStore>(boundaryCount)

            for (i in 0 until boundaryCount) {
                val clipA = clips[i]
                val clipB = clips[i + 1]
                val raw = clipA.transitionAfter
                val minClipMs = minOf(clipA.trimmedDurationMs, clipB.trimmedDurationMs)
                if (!raw.isCut && minClipMs >= 400L) {
                    val maxSafeMs = (minClipMs * 0.45f).toLong().coerceAtLeast(150L)
                    val effMs = minOf(raw.durationMs, maxSafeMs)
                    joinTypes[i] = raw.type
                    joinDurationsUs[i] = effMs * 1_000L
                    if (raw.type.needsOutgoingSnapshot) {
                        joinStores[i] = TransitionFrameStore()
                    }
                }
            }

            val editedItems = clips.mapIndexed { idx, clip ->
                val gainLinear = if (reference.hasAudio && targetRmsDb != null && clip.hasAudio) {
                    val info = clip.audioLevel
                    if (info != null && info.hasSignal) {
                        val db = info.computeGainDb(targetRmsDb)
                        if (abs(db) >= 0.3f) info.computeGainLinear(targetRmsDb) else 1f
                    } else {
                        1f
                    }
                } else {
                    1f
                }

                // Incoming transition (from boundary idx - 1)
                var inType = TransitionType.CUT
                var inDurUs = 0L
                var inStore: TransitionFrameStore? = null
                var audioFadeInUs = 0L
                if (idx > 0 && joinTypes[idx - 1] != TransitionType.CUT) {
                    val t = joinTypes[idx - 1]
                    val d = joinDurationsUs[idx - 1]
                    when (t) {
                        TransitionType.FADE_BLACK, TransitionType.FADE_WHITE -> {
                            inType = t
                            inDurUs = d / 2L
                            audioFadeInUs = d / 2L
                        }
                        else -> {
                            inType = t
                            inDurUs = d
                            inStore = joinStores[idx - 1]
                            audioFadeInUs = minOf(300_000L, d)
                        }
                    }
                }

                // Outgoing transition (toward boundary idx)
                var outFadeType: TransitionType? = null
                var outFadeDurUs = 0L
                var outStore: TransitionFrameStore? = null
                var audioFadeOutUs = 0L
                if (idx < boundaryCount && joinTypes[idx] != TransitionType.CUT) {
                    val t = joinTypes[idx]
                    val d = joinDurationsUs[idx]
                    when (t) {
                        TransitionType.FADE_BLACK, TransitionType.FADE_WHITE -> {
                            outFadeType = t
                            outFadeDurUs = d / 2L
                            audioFadeOutUs = d / 2L
                        }
                        else -> {
                            outStore = joinStores[idx]
                            audioFadeOutUs = minOf(200_000L, d / 2L)
                        }
                    }
                }

                buildEditedMediaItem(
                    clip = clip,
                    ref = reference,
                    gainLinear = gainLinear,
                    startsAtKeyFrame = attempt.startsAtKeyFrame,
                    incomingType = inType,
                    incomingDurationUs = inDurUs,
                    incomingStore = inStore,
                    outgoingFadeType = outFadeType,
                    outgoingFadeDurationUs = outFadeDurUs,
                    outgoingStore = outStore,
                    audioFadeInUs = audioFadeInUs,
                    audioFadeOutUs = audioFadeOutUs
                )
            }

            val trackTypes = if (reference.hasAudio) {
                setOf(C.TRACK_TYPE_VIDEO, C.TRACK_TYPE_AUDIO)
            } else {
                setOf(C.TRACK_TYPE_VIDEO)
            }

            val sequence = EditedMediaItemSequence.Builder(trackTypes)
                .addItems(editedItems)
                .build()

            val composition = Composition.Builder(sequence)
                .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
                .build()

            val videoEncoderSettings = VideoEncoderSettings.Builder()
                .setBitrate(plan.videoBitrate)
                .setBitrateMode(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
                .build()

            val encoderFactoryBuilder = DefaultEncoderFactory.Builder(context)
                .setRequestedVideoEncoderSettings(videoEncoderSettings)
                .setEnableFallback(true)

            if (reference.hasAudio && plan.audioBitrate > 0) {
                val audioEncoderSettings = AudioEncoderSettings.Builder()
                    .setBitrate(plan.audioBitrate)
                    .build()
                encoderFactoryBuilder.setRequestedAudioEncoderSettings(audioEncoderSettings)
            }

            val muxerFactory = InAppMp4Muxer.Factory()
                .setAttemptStreamableOutputEnabled(true)

            val selector = when (attempt.decoderStrategy) {
                DecoderStrategy.DEFAULT -> MediaCodecSelector.DEFAULT
                DecoderStrategy.HARDWARE_ONLY -> MediaCodecSelector { mimeType, requiresSecure, requiresTunneling ->
                    val list = MediaCodecSelector.DEFAULT.getDecoderInfos(mimeType, requiresSecure, requiresTunneling)
                    if (!MimeTypes.isVideo(mimeType)) {
                        list
                    } else {
                        val hwOnly = list.filterNot { isSoftwareCodecName(it.name) || it.softwareOnly }
                        hwOnly.ifEmpty { list }
                    }
                }
                DecoderStrategy.PREFER_SOFTWARE -> MediaCodecSelector.PREFER_SOFTWARE
            }

            val baseDecoderFactory = DefaultDecoderFactory.Builder(context)
                .setMediaCodecSelector(selector)
                .setEnableDecoderFallback(attempt.decoderStrategy != DecoderStrategy.HARDWARE_ONLY)
                .setShouldConfigureOperatingRate(false)
                .build()

            val decoderFactory: Codec.DecoderFactory = if (attempt.relaxVideoFormat) {
                RelaxedVideoDecoderFactory(baseDecoderFactory)
            } else {
                baseDecoderFactory
            }

            val assetLoaderFactory = DefaultAssetLoaderFactory(
                context,
                decoderFactory,
                Clock.DEFAULT,
                /* logSessionId = */ null
            )

            val newTransformer = Transformer.Builder(context)
                .setAssetLoaderFactory(assetLoaderFactory)
                .setVideoMimeType(plan.codec.mimeType)
                .apply {
                    if (reference.hasAudio) {
                        setAudioMimeType(MimeTypes.AUDIO_AAC)
                    }
                }
                .setEncoderFactory(encoderFactoryBuilder.build())
                .setMuxerFactory(muxerFactory)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        stopPolling()
                        isActive = false
                        transformer = null
                        onSuccess(outputFile)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        stopPolling()
                        transformer = null
                        val updatedLogs = attemptLogs + formatAttemptFailure(attempt, exportException)
                        if (isActive) {
                            val nextAttempt = pickRetryAttempt(
                                error = exportException,
                                hasTrimmedClips = clips.any { it.isTrimmed },
                                attempted = seenAttempts
                            )
                            if (nextAttempt != null) {
                                mainHandler.post {
                                    if (!isActive) return@post
                                    onProgress(
                                        ExportProgress(
                                            progressPercent = 0,
                                            elapsedMs = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(0L),
                                            estimatedRemainingMs = null,
                                            statusText = AppStrings.current.preparingClips
                                        )
                                    )
                                    startAttempt(
                                        clips = clips,
                                        reference = reference,
                                        plan = plan,
                                        audioLevelMode = audioLevelMode,
                                        outputFile = outputFile,
                                        attempt = nextAttempt,
                                        attemptedStrategies = seenAttempts,
                                        attemptLogs = updatedLogs,
                                        onProgress = onProgress,
                                        onSuccess = onSuccess,
                                        onError = onError
                                    )
                                }
                                return
                            }
                        }
                        isActive = false
                        safeDelete(outputFile)
                        currentOutputFile = null
                        onError(friendlyError(exportException, updatedLogs))
                    }
                })
                .build()

            transformer = newTransformer
            onProgress(
                ExportProgress(
                    progressPercent = 0,
                    elapsedMs = (System.currentTimeMillis() - startTimeMs).coerceAtLeast(0L),
                    estimatedRemainingMs = null,
                    statusText = AppStrings.current.startingExport
                )
            )
            newTransformer.start(composition, outputFile.absolutePath)
            mainHandler.postDelayed(progressRunnable, PROGRESS_POLL_MS)
        } catch (e: Exception) {
            stopPolling()
            isActive = false
            transformer = null
            safeDelete(outputFile)
            currentOutputFile = null
            onError(e.message ?: "Failed to start video encoding.")
        }
    }

    private fun isSoftwareCodecName(name: String?): Boolean {
        val lower = name?.lowercase() ?: return false
        return lower.startsWith("c2.android.") || lower.startsWith("omx.google.")
    }

    private fun didFailOnSoftwareDecoder(error: ExportException): Boolean {
        val codecName = error.codecInfo?.name
        if (isSoftwareCodecName(codecName)) return true
        val combined = buildString {
            append(error.localizedMessage ?: "")
            append(' ')
            append(error.cause?.message ?: "")
        }.lowercase()
        return combined.contains("c2.android.") || combined.contains("omx.google.")
    }

    private fun formatAttemptFailure(attempt: AttemptConfig, ex: ExportException): String {
        val codec = ex.codecInfo?.name?.takeIf { it.isNotBlank() } ?: "unknown"
        val code = ex.errorCodeName.replace("ERROR_CODE_", "")
        val cause = when (val c = ex.cause) {
            is MediaCodec.CodecException -> "CodecException(${c.errorCode}${if (c.isTransient) ", transient" else ""}${if (c.isRecoverable) ", recoverable" else ""})"
            else -> c?.javaClass?.simpleName
        }
        return if (cause != null) "${attempt.shortLabel()}: $codec [$code, $cause]" else "${attempt.shortLabel()}: $codec [$code]"
    }

    private fun pickRetryAttempt(
        error: ExportException,
        hasTrimmedClips: Boolean,
        attempted: Set<AttemptConfig>
    ): AttemptConfig? {
        if (error.errorCode != ExportException.ERROR_CODE_DECODING_FAILED &&
            error.errorCode != ExportException.ERROR_CODE_DECODER_INIT_FAILED
        ) {
            return null
        }
        val failedOnSoftware = didFailOnSoftwareDecoder(error)

        val candidates = buildList {
            if (failedOnSoftware) {
                // Media3 re-sorts decoders by isFormatSupported() after our selector, so an over-declared
                // profile/level tag like avc1.640033 (Level 5.1 on 1080p30) can push HW decoders behind
                // c2.android.avc.decoder. Force hardware-only with relaxed codecs/maxInputSize metadata.
                add(AttemptConfig(DecoderStrategy.HARDWARE_ONLY, relaxVideoFormat = true, startsAtKeyFrame = hasTrimmedClips))
                if (hasTrimmedClips) {
                    add(AttemptConfig(DecoderStrategy.DEFAULT, relaxVideoFormat = true, startsAtKeyFrame = true))
                }
                add(AttemptConfig(DecoderStrategy.PREFER_SOFTWARE, relaxVideoFormat = true, startsAtKeyFrame = hasTrimmedClips))
            } else {
                if (hasTrimmedClips) {
                    add(AttemptConfig(DecoderStrategy.DEFAULT, relaxVideoFormat = false, startsAtKeyFrame = true))
                }
                add(AttemptConfig(DecoderStrategy.HARDWARE_ONLY, relaxVideoFormat = true, startsAtKeyFrame = hasTrimmedClips))
                add(AttemptConfig(DecoderStrategy.PREFER_SOFTWARE, relaxVideoFormat = true, startsAtKeyFrame = hasTrimmedClips))
            }
        }
        return candidates.firstOrNull { it !in attempted }
    }

    fun cancel() {
        stopPolling()
        isActive = false
        val active = transformer
        transformer = null
        if (active != null) {
            runCatching { active.cancel() }
        }
        currentOutputFile?.let { safeDelete(it) }
        currentOutputFile = null
        onProgressCallback = null
    }

    private fun buildEditedMediaItem(
        clip: VideoClip,
        ref: ReferenceSpec,
        gainLinear: Float,
        startsAtKeyFrame: Boolean,
        incomingType: TransitionType,
        incomingDurationUs: Long,
        incomingStore: TransitionFrameStore?,
        outgoingFadeType: TransitionType?,
        outgoingFadeDurationUs: Long,
        outgoingStore: TransitionFrameStore?,
        audioFadeInUs: Long,
        audioFadeOutUs: Long
    ): EditedMediaItem {
        val clipDurationUs = clip.trimmedDurationMs * 1_000L

        val videoEffects = buildList {
            // 1. Place clip at exact Fit baseline (scale = 1.0, centered) inside reference frame
            add(
                Presentation.createForWidthAndHeight(
                    ref.width,
                    ref.height,
                    Presentation.LAYOUT_SCALE_TO_FIT
                )
            )
            // 2. Apply user's scale & pan directly in NDC [-1, 1] space
            if (!clip.transform.isIdentity) {
                add(ScalePanTransformation(clip.transform))
            }
            // 3. Apply brightness, contrast, tint, and saturation adjustments in a single GL pass
            if (!clip.adjustments.isIdentity) {
                add(ColorAdjustmentEffect(clip.adjustments))
            }
            // 4. Drop excess frames if source FPS exceeds reference FPS
            if (clip.frameRate > ref.frameRate + 1f) {
                add(FrameDropEffect.createDefaultFrameDropEffect(ref.frameRate.toFloat()))
            }
            // 5. Apply join transitions (fade, cross dissolve, wipe) / outgoing frame capture
            val transitionEffect = TransitionGlEffect(
                clipDurationUs = clipDurationUs,
                incomingType = incomingType,
                incomingDurationUs = incomingDurationUs,
                incomingStore = incomingStore,
                outgoingFadeType = outgoingFadeType,
                outgoingFadeDurationUs = outgoingFadeDurationUs,
                outgoingStore = outgoingStore
            )
            if (!transitionEffect.isNoOp(ref.width, ref.height)) {
                add(transitionEffect)
            }
        }

        val audioProcessors: List<AudioProcessor> = if (ref.hasAudio) {
            buildAudioMatchingProcessors(
                ref = ref,
                gainLinear = gainLinear,
                fadeInUs = audioFadeInUs,
                fadeOutUs = audioFadeOutUs,
                clipDurationUs = clipDurationUs
            )
        } else {
            emptyList()
        }

        val mediaItem = if (clip.isTrimmed) {
            val clipBuilder = MediaItem.ClippingConfiguration.Builder()
                .setStartPositionMs(clip.trimStartMs.coerceIn(0L, clip.durationMs))
                .setStartsAtKeyFrame(startsAtKeyFrame)
            if (clip.effectiveTrimEndMs < clip.durationMs - 20L) {
                clipBuilder.setEndPositionMs(clip.effectiveTrimEndMs)
            }
            MediaItem.Builder()
                .setUri(clip.uri)
                .setClippingConfiguration(clipBuilder.build())
                .build()
        } else {
            MediaItem.fromUri(clip.uri)
        }

        val builder = EditedMediaItem.Builder(mediaItem)
            .setEffects(Effects(audioProcessors, videoEffects))

        if (!ref.hasAudio) {
            builder.setRemoveAudio(true)
        }
        return builder.build()
    }

    /**
     * Applies uniform scale around center and NDC translation matching the Compose preview.
     * In OpenGL NDC [-1, 1], +X is right (+2 * panX) and +Y is up (-2 * panY).
     */
    private class ScalePanTransformation(
        private val transform: ClipTransform
    ) : MatrixTransformation {
        private val matrix = Matrix()

        override fun configure(inputWidth: Int, inputHeight: Int): Size {
            return Size(inputWidth, inputHeight)
        }

        override fun getMatrix(presentationTimeUs: Long): Matrix {
            matrix.reset()
            matrix.postScale(transform.scale, transform.scale)
            matrix.postTranslate(2f * transform.panX, -2f * transform.panY)
            return matrix
        }
    }

    private fun buildAudioMatchingProcessors(
        ref: ReferenceSpec,
        gainLinear: Float,
        fadeInUs: Long,
        fadeOutUs: Long,
        clipDurationUs: Long
    ): List<AudioProcessor> {
        val targetChannels = ref.channelCount.coerceIn(1, 2)
        val channelMixer = ChannelMixingAudioProcessor().apply {
            putChannelMixingMatrix(ChannelMixingMatrix.createForConstantPower(1, targetChannels))
            putChannelMixingMatrix(ChannelMixingMatrix.createForConstantPower(2, targetChannels))
            putChannelMixingMatrix(createMultichannelToTargetMatrix(4, targetChannels))
            putChannelMixingMatrix(createMultichannelToTargetMatrix(6, targetChannels))
            putChannelMixingMatrix(createMultichannelToTargetMatrix(8, targetChannels))
        }

        val sonic = SonicAudioProcessor().apply {
            setOutputSampleRateHz(ref.sampleRate)
        }

        return buildList {
            add(channelMixer)
            add(sonic)
            if (abs(gainLinear - 1f) >= 0.02f) {
                add(GainAudioProcessor(gainLinear))
            }
            if (fadeInUs > 0L || fadeOutUs > 0L) {
                add(FadeAudioProcessor(fadeInUs, fadeOutUs, clipDurationUs))
            }
        }
    }

    private fun createMultichannelToTargetMatrix(
        inputChannels: Int,
        outputChannels: Int
    ): ChannelMixingMatrix {
        val coeffs = FloatArray(inputChannels * outputChannels)
        if (outputChannels == 1) {
            val gain = 1f / inputChannels.toFloat()
            for (ch in 0 until inputChannels) {
                coeffs[ch] = gain
            }
        } else {
            when (inputChannels) {
                4 -> {
                    setGain(coeffs, 2, 0, 0, 0.5f)
                    setGain(coeffs, 2, 1, 1, 0.5f)
                    setGain(coeffs, 2, 2, 0, 0.5f)
                    setGain(coeffs, 2, 3, 1, 0.5f)
                }
                6 -> {
                    setGain(coeffs, 2, 0, 0, 0.45f)
                    setGain(coeffs, 2, 1, 1, 0.45f)
                    setGain(coeffs, 2, 2, 0, 0.32f)
                    setGain(coeffs, 2, 2, 1, 0.32f)
                    setGain(coeffs, 2, 4, 0, 0.32f)
                    setGain(coeffs, 2, 5, 1, 0.32f)
                }
                8 -> {
                    setGain(coeffs, 2, 0, 0, 0.40f)
                    setGain(coeffs, 2, 1, 1, 0.40f)
                    setGain(coeffs, 2, 2, 0, 0.28f)
                    setGain(coeffs, 2, 2, 1, 0.28f)
                    setGain(coeffs, 2, 4, 0, 0.25f)
                    setGain(coeffs, 2, 5, 1, 0.25f)
                    setGain(coeffs, 2, 6, 0, 0.25f)
                    setGain(coeffs, 2, 7, 1, 0.25f)
                }
                else -> {
                    val gain = 1f / (inputChannels / 2f).coerceAtLeast(1f)
                    for (ch in 0 until inputChannels) {
                        setGain(coeffs, 2, ch, ch % 2, gain)
                    }
                }
            }
        }
        return ChannelMixingMatrix(inputChannels, outputChannels, coeffs)
    }

    private fun setGain(
        coeffs: FloatArray,
        outputChannels: Int,
        inputChannel: Int,
        outputChannel: Int,
        gain: Float
    ) {
        coeffs[inputChannel * outputChannels + outputChannel] = gain
    }

    private fun stopPolling() {
        mainHandler.removeCallbacks(progressRunnable)
    }

    private fun safeDelete(file: File) {
        runCatching {
            if (file.exists()) file.delete()
        }
    }

    private fun friendlyError(
        ex: ExportException,
        attemptLogs: List<String> = emptyList()
    ): String {
        val base = ex.errorCodeName.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }
        val detail = ex.localizedMessage?.takeIf { it.isNotBlank() }
        val causeDetail = when (val c = ex.cause) {
            is MediaCodec.CodecException -> {
                val diag = c.diagnosticInfo.takeIf { it.isNotBlank() }
                diag ?: "CodecException errorCode=${c.errorCode} transient=${c.isTransient} recoverable=${c.isRecoverable}"
            }
            else -> c?.message?.takeIf { it.isNotBlank() && it != detail }
        }
        val codecInfo = ex.codecInfo
        val isAudioDecoder = codecInfo != null && codecInfo.isDecoder && !codecInfo.isVideo
        val isSoftwareDecoder = isSoftwareCodecName(codecInfo?.name)
        val hint = when (ex.errorCode) {
            ExportException.ERROR_CODE_DECODING_FAILED -> when {
                isAudioDecoder ->
                    " (An audio decoder failed on one of the clips. Try exporting each clip individually to identify it.)"
                isSoftwareDecoder ->
                    " (Software video decoder ${codecInfo?.name} failed. One clip may have a damaged frame, an incompatible codec profile/level tag, or a stream quirk that the software decoder cannot handle.)"
                else ->
                    " (A video decoder failed on one of the clips — possibly due to a damaged frame, an incompatible codec profile/level tag, or unsupported color format. Try exporting each clip individually to identify it.)"
            }
            ExportException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED,
            ExportException.ERROR_CODE_DECODER_INIT_FAILED ->
                " (This device may lack a compatible decoder for one of the input codecs, such as VP9 10-bit or AV1.)"
            else -> ""
        }
        val main = if (detail != null && !detail.equals(base, ignoreCase = true)) {
            "$base: $detail"
        } else {
            base
        }
        val extra = if (causeDetail != null) "\nCause: $causeDetail" else ""
        val attempts = if (attemptLogs.size > 1) {
            "\nAttempts:\n- " + attemptLogs.joinToString("\n- ")
        } else {
            ""
        }
        return "$main$extra$attempts$hint"
    }

    companion object {
        private const val PROGRESS_POLL_MS = 200L
    }
}

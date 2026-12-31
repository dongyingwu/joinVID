package com.joinvid.app

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.joinvid.app.media.BitrateCalculator
import com.joinvid.app.media.MediaSaver
import com.joinvid.app.media.VideoJoinEngine
import com.joinvid.app.media.VideoProbe
import com.joinvid.app.model.AudioLevelMode
import com.joinvid.app.model.ClipAdjustments
import com.joinvid.app.model.ClipTransform
import com.joinvid.app.model.ClipTransition
import com.joinvid.app.model.EncodingPlan
import com.joinvid.app.model.ExportSuccess
import com.joinvid.app.model.FrameOption
import com.joinvid.app.model.JoinUiState
import com.joinvid.app.model.QualityPreset
import com.joinvid.app.model.VideoClip
import com.joinvid.app.model.VideoCodecOption
import com.joinvid.app.ui.AppLanguage
import com.joinvid.app.ui.AppStrings
import com.joinvid.app.ui.theme.AppThemeOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

class JoinViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val initialLanguage = AppLanguage.fromCode(prefs.getString(KEY_LANGUAGE, null))
    private val initialTheme = AppThemeOption.fromId(prefs.getString(KEY_THEME, null))
    private val engine = VideoJoinEngine(application)
    private val _uiState = MutableStateFlow(
        JoinUiState(
            languageCode = initialLanguage.code,
            themeId = initialTheme.id
        )
    )
    val uiState: StateFlow<JoinUiState> = _uiState.asStateFlow()

    init {
        AppStrings.current = AppStrings.forLanguage(initialLanguage)
    }

    fun toggleLanguage() {
        val current = AppLanguage.fromCode(_uiState.value.languageCode)
        val next = current.next()
        prefs.edit().putString(KEY_LANGUAGE, next.code).apply()
        AppStrings.current = AppStrings.forLanguage(next)
        _uiState.update { it.copy(languageCode = next.code) }
    }

    fun toggleTheme() {
        val current = AppThemeOption.fromId(_uiState.value.themeId)
        val next = current.toggled()
        prefs.edit().putString(KEY_THEME, next.id).apply()
        _uiState.update { it.copy(themeId = next.id) }
    }

    fun addVideos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val context = getApplication<Application>()

        uris.forEach { uri ->
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProbing = true,
                    probingMessage = if (uris.size == 1) {
                        AppStrings.current.loadingVideo
                    } else {
                        AppStrings.current.loadingVideos(uris.size)
                    },
                    errorMessage = null
                )
            }

            val added = mutableListOf<VideoClip>()
            val failures = mutableListOf<String>()
            for ((index, uri) in uris.withIndex()) {
                _uiState.update {
                    it.copy(probingMessage = AppStrings.current.loadingProgress(index + 1, uris.size))
                }
                VideoProbe.probe(context, uri)
                    .onSuccess { clip -> added.add(clip) }
                    .onFailure { err -> failures.add(err.message ?: "Unreadable video file") }
            }

            _uiState.update { state ->
                val newClips = state.clips + added
                val nextSelected = if (added.isNotEmpty()) {
                    // Select the newly added video so the user can scale & pan it right away
                    state.clips.size
                } else {
                    state.selectedIndex.coerceIn(0, (newClips.size - 1).coerceAtLeast(0))
                }
                val newOutputName = if (!state.outputNameEditedByUser && state.clips.isEmpty() && newClips.isNotEmpty()) {
                    JoinUiState.generateDefaultOutputName()
                } else {
                    state.outputName
                }
                state.copy(
                    clips = newClips,
                    selectedIndex = nextSelected,
                    outputName = newOutputName,
                    isProbing = false,
                    probingMessage = "",
                    errorMessage = if (failures.isNotEmpty()) failures.joinToString("\n") else null
                )
            }
        }
    }

    fun selectClip(index: Int) {
        _uiState.update { state ->
            if (index in state.clips.indices) state.copy(selectedIndex = index) else state
        }
    }

    fun updateActiveClipTransform(transform: ClipTransform) {
        _uiState.update { state ->
            val idx = state.selectedIndex
            if (idx !in state.clips.indices) return@update state
            val clamped = transform.copy(
                scale = transform.scale.coerceIn(ClipTransform.MIN_SCALE, ClipTransform.MAX_SCALE),
                panX = transform.panX.coerceIn(-ClipTransform.MAX_PAN, ClipTransform.MAX_PAN),
                panY = transform.panY.coerceIn(-ClipTransform.MAX_PAN, ClipTransform.MAX_PAN)
            )
            val updated = state.clips.toMutableList()
            updated[idx] = updated[idx].copy(transform = clamped)
            state.copy(clips = updated)
        }
    }

    fun setActiveScale(scale: Float) {
        val current = _uiState.value.activeClip?.transform ?: return
        updateActiveClipTransform(current.copy(scale = scale))
    }

    fun fitActiveClip() {
        updateActiveClipTransform(ClipTransform.DEFAULT)
    }

    fun fillActiveClip() {
        val state = _uiState.value
        val ref = state.referenceSpec ?: return
        val clip = state.activeClip ?: return
        val fillScale = ClipTransform.fillScaleFor(clip.aspectRatio, ref.aspectRatio)
        updateActiveClipTransform(ClipTransform(scale = fillScale, panX = 0f, panY = 0f))
    }

    fun centerActiveClip() {
        val current = _uiState.value.activeClip?.transform ?: return
        updateActiveClipTransform(current.copy(panX = 0f, panY = 0f))
    }

    fun resetActiveClip() {
        updateActiveClipTransform(ClipTransform.DEFAULT)
    }

    fun openEditScreen(index: Int = _uiState.value.selectedIndex) {
        _uiState.update { state ->
            if (state.isExporting || state.isProbing || index !in state.clips.indices) return@update state
            state.copy(selectedIndex = index, editingClipIndex = index)
        }
    }

    fun closeEditScreen() {
        _uiState.update { it.copy(editingClipIndex = null) }
    }

    fun applyClipEdits(
        index: Int,
        trimStartMs: Long,
        trimEndMs: Long?,
        adjustments: ClipAdjustments,
        transitionAfter: ClipTransition?,
        transitionBefore: ClipTransition?
    ) {
        _uiState.update { state ->
            if (index !in state.clips.indices) return@update state.copy(editingClipIndex = null)
            val updated = state.clips.toMutableList()
            val target = updated[index]
            val minDuration = minOf(250L, target.durationMs)
            val safeEnd = (trimEndMs ?: target.durationMs).coerceIn(minDuration, target.durationMs)
            val safeStart = trimStartMs.coerceIn(0L, (safeEnd - minDuration).coerceAtLeast(0L))
            val normalizedEnd = if (safeEnd >= target.durationMs - 20L) null else safeEnd
            updated[index] = target.copy(
                trimStartMs = if (safeStart <= 20L) 0L else safeStart,
                trimEndMs = normalizedEnd,
                adjustments = adjustments.clamped(),
                transitionAfter = transitionAfter ?: target.transitionAfter
            )
            if (transitionBefore != null && index > 0) {
                updated[index - 1] = updated[index - 1].copy(transitionAfter = transitionBefore)
            }
            state.copy(clips = updated, editingClipIndex = null)
        }
    }

    fun setTransitionAfter(clipIndex: Int, transition: ClipTransition) {
        _uiState.update { state ->
            if (clipIndex !in 0 until state.clips.lastIndex) return@update state
            val updated = state.clips.toMutableList()
            updated[clipIndex] = updated[clipIndex].copy(transitionAfter = transition)
            state.copy(clips = updated)
        }
    }

    fun moveClipLeft(index: Int) {
        _uiState.update { state ->
            if (index <= 0 || index >= state.clips.size) return@update state
            val mutable = state.clips.toMutableList()
            val item = mutable.removeAt(index)
            mutable.add(index - 1, item)
            val updatedName = state.outputName
            val newSelected = when (state.selectedIndex) {
                index -> index - 1
                index - 1 -> index
                else -> state.selectedIndex
            }
            state.copy(clips = mutable, selectedIndex = newSelected, outputName = updatedName)
        }
    }

    fun moveClipRight(index: Int) {
        _uiState.update { state ->
            if (index < 0 || index >= state.clips.lastIndex) return@update state
            val mutable = state.clips.toMutableList()
            val item = mutable.removeAt(index)
            mutable.add(index + 1, item)
            val updatedName = state.outputName
            val newSelected = when (state.selectedIndex) {
                index -> index + 1
                index + 1 -> index
                else -> state.selectedIndex
            }
            state.copy(clips = mutable, selectedIndex = newSelected, outputName = updatedName)
        }
    }

    fun removeClip(index: Int) {
        _uiState.update { state ->
            if (index !in state.clips.indices) return@update state
            val mutable = state.clips.toMutableList()
            mutable.removeAt(index)
            val updatedName = when {
                mutable.isEmpty() -> ""
                else -> state.outputName
            }
            val newSelected = if (mutable.isEmpty()) 0 else index.coerceAtMost(mutable.lastIndex)
            state.copy(
                clips = mutable,
                selectedIndex = newSelected,
                editingClipIndex = null,
                outputName = updatedName,
                outputNameEditedByUser = if (mutable.isEmpty()) false else state.outputNameEditedByUser
            )
        }
    }

    fun clearAll() {
        if (_uiState.value.isExporting) return
        _uiState.update {
            JoinUiState(
                frameOption = it.frameOption,
                languageCode = it.languageCode,
                audioLevelMode = it.audioLevelMode,
                preset = it.preset,
                codec = it.codec
            )
        }
    }

    fun setFrameOption(option: FrameOption) {
        _uiState.update { it.copy(frameOption = option) }
    }

    fun setAudioLevelMode(mode: AudioLevelMode) {
        _uiState.update { it.copy(audioLevelMode = mode) }
    }

    fun openJoinDialog() {
        if (_uiState.value.clips.isEmpty() || _uiState.value.isExporting) return
        _uiState.update { state ->
            val nextName = if (!state.outputNameEditedByUser && state.outputName.isBlank()) {
                JoinUiState.generateDefaultOutputName()
            } else {
                state.outputName
            }
            state.copy(showJoinDialog = true, outputName = nextName)
        }
    }

    fun dismissJoinDialog() {
        _uiState.update { it.copy(showJoinDialog = false) }
    }

    fun setPreset(preset: QualityPreset) {
        _uiState.update { it.copy(preset = preset) }
    }

    fun setCodec(codec: VideoCodecOption) {
        _uiState.update { it.copy(codec = codec) }
    }

    fun setOutputName(name: String) {
        val limited = name.take(JoinUiState.MAX_OUTPUT_BASE_NAME_LENGTH)
        _uiState.update { it.copy(outputName = limited, outputNameEditedByUser = true) }
    }

    fun currentEncodingPlan(state: JoinUiState): EncodingPlan? {
        val ref = state.referenceSpec ?: return null
        return BitrateCalculator.createPlan(
            ref = ref,
            totalDurationMs = state.totalDurationMs,
            preset = state.preset,
            codec = state.codec
        )
    }

    fun startJoin() {
        val state = _uiState.value
        if (state.isExporting) return
        val ref = state.referenceSpec
        if (state.clips.isEmpty() || ref == null) {
            _uiState.update { it.copy(errorMessage = AppStrings.current.loadAtLeastOne) }
            return
        }
        val plan = BitrateCalculator.createPlan(
            ref = ref,
            totalDurationMs = state.totalDurationMs,
            preset = state.preset,
            codec = state.codec
        )
        val requestedName = state.effectiveOutputName
        val totalInputBytes = state.totalInputSizeBytes
        val totalDurationMs = state.totalDurationMs

        _uiState.update {
            it.copy(
                showJoinDialog = false,
                isExporting = true,
                exportSuccess = null,
                errorMessage = null
            )
        }

        engine.start(
            clips = state.clips,
            reference = ref,
            plan = plan,
            audioLevelMode = state.audioLevelMode,
            onProgress = { progress ->
                _uiState.update { it.copy(exportProgress = progress) }
            },
            onSuccess = { tempFile ->
                handleExportComplete(
                    tempFile = tempFile,
                    requestedName = requestedName,
                    totalInputBytes = totalInputBytes,
                    durationMs = totalDurationMs,
                    width = ref.width,
                    height = ref.height,
                    codecLabel = plan.codec.shortName,
                    hasAudio = ref.hasAudio
                )
            },
            onError = { message ->
                _uiState.update {
                    it.copy(
                        isExporting = false,
                        exportProgress = null,
                        errorMessage = message
                    )
                }
            }
        )
    }

    private fun handleExportComplete(
        tempFile: File,
        requestedName: String,
        totalInputBytes: Long,
        durationMs: Long,
        width: Int,
        height: Int,
        codecLabel: String,
        hasAudio: Boolean
    ) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            val fileSize = tempFile.length()
            MediaSaver.saveToMovies(context, tempFile, requestedName)
                .onSuccess { saved ->
                    runCatching { tempFile.delete() }
                    _uiState.update {
                        it.copy(
                            isExporting = false,
                            exportProgress = null,
                            exportSuccess = ExportSuccess(
                                savedUri = saved.uri,
                                displayPath = saved.displayPath,
                                fileName = saved.fileName,
                                outputSizeBytes = fileSize,
                                inputTotalSizeBytes = totalInputBytes,
                                durationMs = durationMs,
                                width = width,
                                height = height,
                                codecLabel = codecLabel,
                                hasAudio = hasAudio
                            )
                        )
                    }
                }
                .onFailure { err ->
                    runCatching { tempFile.delete() }
                    _uiState.update {
                        it.copy(
                            isExporting = false,
                            exportProgress = null,
                            errorMessage = "Video encoded, but saving failed: ${err.message}"
                        )
                    }
                }
        }
    }

    fun copyExportTo(destUri: Uri, onResult: (Boolean, String) -> Unit) {
        val sourceUri = _uiState.value.exportSuccess?.savedUri ?: return
        val context = getApplication<Application>()
        viewModelScope.launch {
            MediaSaver.copyToUri(context, sourceUri, destUri)
                .onSuccess { onResult(true, AppStrings.current.copySavedOk) }
                .onFailure { e -> onResult(false, e.message ?: AppStrings.current.copySavedFail) }
        }
    }

    fun cancelExport() {
        engine.cancel()
        _uiState.update {
            it.copy(
                isExporting = false,
                exportProgress = null
            )
        }
    }

    fun dismissSuccess() {
        _uiState.update { it.copy(exportSuccess = null) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    override fun onCleared() {
        engine.cancel()
        super.onCleared()
    }

    companion object {
        private const val PREFS_NAME = "joinvid_prefs"
        private const val KEY_LANGUAGE = "language"
        private const val KEY_THEME = "theme"
    }
}

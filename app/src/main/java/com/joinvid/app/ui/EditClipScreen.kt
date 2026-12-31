package com.joinvid.app.ui

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.joinvid.app.media.FramePreviewExtractor
import com.joinvid.app.model.ClipAdjustments
import com.joinvid.app.model.ClipTransition
import com.joinvid.app.model.FormatUtils
import com.joinvid.app.model.ReferenceSpec
import com.joinvid.app.model.TransitionType
import com.joinvid.app.model.VideoClip
import com.joinvid.app.ui.theme.AccentAmber
import com.joinvid.app.ui.theme.AccentCyan
import com.joinvid.app.ui.theme.AccentRed
import com.joinvid.app.ui.theme.AppBg
import com.joinvid.app.ui.theme.LocalJoinPalette
import com.joinvid.app.ui.theme.OnAccent
import com.joinvid.app.ui.theme.SurfaceCard
import com.joinvid.app.ui.theme.SurfaceElevated
import com.joinvid.app.ui.theme.SurfaceStroke
import com.joinvid.app.ui.theme.TextMuted
import com.joinvid.app.ui.theme.TextPrimary
import com.joinvid.app.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class EditTab(val label: String) {
    TRIM("Trim"),
    ADJUST("Adjust"),
    TRANSITION("Transition")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditClipScreen(
    clip: VideoClip,
    clipIndex: Int,
    totalClips: Int,
    prevClip: VideoClip?,
    nextClip: VideoClip?,
    reference: ReferenceSpec,
    onToggleTheme: () -> Unit,
    onDone: (
        trimStartMs: Long,
        trimEndMs: Long?,
        adjustments: ClipAdjustments,
        transitionAfter: ClipTransition?,
        transitionBefore: ClipTransition?
    ) -> Unit,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current

    BackHandler(onBack = onCancel)

    var selectedTab by remember { mutableStateOf(EditTab.TRIM) }

    var startMs by remember(clip.id) { mutableLongStateOf(clip.trimStartMs) }
    var endMs by remember(clip.id) { mutableLongStateOf(clip.effectiveTrimEndMs) }
    var adjustments by remember(clip.id) { mutableStateOf(clip.adjustments) }
    var transitionAfter by remember(clip.id) { mutableStateOf(clip.transitionAfter) }
    var transitionBefore by remember(clip.id, prevClip?.id) {
        mutableStateOf(prevClip?.transitionAfter ?: ClipTransition.DEFAULT)
    }

    var showOriginal by remember { mutableStateOf(false) }

    // Preview frame scrubbing state
    var previewTimeMs by remember(clip.id) { mutableLongStateOf(clip.trimStartMs) }
    var isPreviewStart by remember(clip.id) { mutableStateOf(true) }
    var previewBitmap by remember(clip.id) { mutableStateOf(clip.thumbnail) }
    var isLoadingFrame by remember(clip.id) { mutableStateOf(false) }
    var filmstrip by remember(clip.id) { mutableStateOf<List<Bitmap>>(emptyList()) }
    var filmstripLoading by remember(clip.id) { mutableStateOf(true) }

    // Load filmstrip thumbnails once for this clip
    LaunchedEffect(clip.id) {
        filmstripLoading = true
        val frames = FramePreviewExtractor.extractFilmstrip(
            context = context,
            uri = clip.uri,
            durationMs = clip.durationMs,
            count = 8,
            thumbMaxSide = 140
        )
        filmstrip = frames
        filmstripLoading = false
    }

    // Extract preview frame whenever previewTimeMs changes (debounced for smooth scrubbing)
    LaunchedEffect(clip.id, previewTimeMs) {
        delay(65L)
        isLoadingFrame = true
        val bmp = FramePreviewExtractor.extractFrame(
            context = context,
            uri = clip.uri,
            timeMs = previewTimeMs,
            durationMs = clip.durationMs,
            maxSide = 720,
            exact = true
        )
        if (bmp != null) {
            previewBitmap = bmp
        }
        isLoadingFrame = false
    }

    val minDurationMs = remember(clip.durationMs) { minOf(250L, clip.durationMs) }
    val hasTrimEdits = clip.durationMs > 0L && (startMs > 20L || endMs < clip.durationMs - 20L)
    val hasColorEdits = !adjustments.isIdentity
    val hasTransitionEdits =
        (nextClip != null && !transitionAfter.isCut) ||
            (prevClip != null && !transitionBefore.isCut)

    val updateStart: (Long) -> Unit = { candidate ->
        val safe = candidate.coerceIn(0L, (endMs - minDurationMs).coerceAtLeast(0L))
        startMs = safe
        previewTimeMs = safe
        isPreviewStart = true
    }

    val updateEnd: (Long) -> Unit = { candidate ->
        val safe = candidate.coerceIn(
            (startMs + minDurationMs).coerceAtMost(clip.durationMs),
            clip.durationMs
        )
        endMs = safe
        previewTimeMs = safe
        isPreviewStart = false
    }

    Scaffold(
        containerColor = AppBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AppBg,
                    titleContentColor = TextPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = onCancel) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = strings.cancel,
                            tint = TextSecondary
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = strings.editVideoTitle(clipIndex + 1),
                            style = MaterialTheme.typography.titleLarge,
                            fontSize = 17.sp
                        )
                        Text(
                            text = clip.displayName,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    val isDarkTheme = LocalJoinPalette.current.option.isDark
                    IconButton(onClick = onToggleTheme) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = if (isDarkTheme) "Light theme" else "Dark theme",
                            tint = AccentCyan
                        )
                    }
                    Button(
                        onClick = {
                            onDone(
                                startMs,
                                if (endMs >= clip.durationMs - 20L) null else endMs,
                                adjustments,
                                if (nextClip != null) transitionAfter else null,
                                if (prevClip != null) transitionBefore else null
                            )
                        },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentRed),
                        modifier = Modifier
                            .padding(end = 10.dp)
                            .height(36.dp)
                    ) {
                        Text(strings.done, fontWeight = FontWeight.SemiBold, color = OnAccent, fontSize = 14.sp)
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            // Live video preview frame with exact transform + color adjustments
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.42f)
                    .padding(vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                EditPreviewFrame(
                    clip = clip,
                    reference = reference,
                    frameBitmap = previewBitmap,
                    adjustments = if (showOriginal) ClipAdjustments.DEFAULT else adjustments,
                    previewLabel = if (isPreviewStart) strings.previewStart else strings.previewEnd,
                    previewTimeMs = previewTimeMs,
                    isLoading = isLoadingFrame,
                    canCompare = hasColorEdits,
                    showOriginal = showOriginal,
                    onToggleOriginal = { showOriginal = !showOriginal }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Tab selector: Trim | Adjust | Transition
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceCard)
                    .border(1.dp, SurfaceStroke, RoundedCornerShape(12.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                EditTab.entries.forEach { tab ->
                    val selected = tab == selectedTab
                    val hasDot = when (tab) {
                        EditTab.TRIM -> hasTrimEdits
                        EditTab.ADJUST -> hasColorEdits
                        EditTab.TRANSITION -> hasTransitionEdits
                    }
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (selected) SurfaceElevated else Color.Transparent,
                        border = if (selected) BorderStroke(1.dp, AccentCyan.copy(alpha = 0.55f)) else null,
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .clickable { selectedTab = tab }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            Icon(
                                imageVector = when (tab) {
                                    EditTab.TRIM -> Icons.Rounded.ContentCut
                                    EditTab.ADJUST -> Icons.Rounded.Tune
                                    EditTab.TRANSITION -> Icons.Rounded.SwapHoriz
                                },
                                contentDescription = null,
                                tint = if (selected) AccentCyan else TextSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = when (tab) {
                                    EditTab.TRIM -> strings.tabTrim
                                    EditTab.ADJUST -> strings.tabAdjust
                                    EditTab.TRANSITION -> strings.tabTransition
                                },
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (selected) TextPrimary else TextSecondary
                            )
                            if (hasDot) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(AccentAmber)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Tab body (scrollable for smaller screens)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.58f)
            ) {
                when (selectedTab) {
                    EditTab.TRIM -> TrimTabContent(
                        durationMs = clip.durationMs,
                        startMs = startMs,
                        endMs = endMs,
                        filmstrip = filmstrip,
                        filmstripLoading = filmstripLoading,
                        onStartChange = updateStart,
                        onEndChange = updateEnd,
                        onResetTrim = {
                            startMs = 0L
                            endMs = clip.durationMs
                            previewTimeMs = 0L
                            isPreviewStart = true
                        },
                        hasTrimEdits = hasTrimEdits
                    )

                    EditTab.ADJUST -> AdjustTabContent(
                        adjustments = adjustments,
                        onAdjustmentsChange = { adjustments = it },
                        onReset = {
                            adjustments = ClipAdjustments.DEFAULT
                            showOriginal = false
                        }
                    )

                    EditTab.TRANSITION -> TransitionTabContent(
                        clip = clip,
                        clipIndex = clipIndex,
                        totalClips = totalClips,
                        prevClip = prevClip,
                        nextClip = nextClip,
                        transitionAfter = transitionAfter,
                        transitionBefore = transitionBefore,
                        onTransitionAfterChange = { transitionAfter = it },
                        onTransitionBeforeChange = { transitionBefore = it }
                    )
                }
            }
        }
    }
}

@Composable
private fun EditPreviewFrame(
    clip: VideoClip,
    reference: ReferenceSpec,
    frameBitmap: Bitmap?,
    adjustments: ClipAdjustments,
    previewLabel: String,
    previewTimeMs: Long,
    isLoading: Boolean,
    canCompare: Boolean,
    showOriginal: Boolean,
    onToggleOriginal: () -> Unit
) {
    val frameAspect = reference.aspectRatio.coerceIn(0.35f, 3.0f)
    val clipAspect = clip.aspectRatio.coerceIn(0.1f, 10f)
    val baseW = if (clipAspect >= frameAspect) 1f else clipAspect / frameAspect
    val baseH = if (clipAspect >= frameAspect) frameAspect / clipAspect else 1f
    val colorFilter = remember(adjustments) {
        if (adjustments.isIdentity) null
        else ColorFilter.colorMatrix(ColorMatrix(adjustments.toAndroidColorMatrix()))
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        val density = LocalDensity.current
        val availW = with(density) { maxWidth.toPx() }
        val availH = with(density) { maxHeight.toPx() }
        val framePxW: Float
        val framePxH: Float
        if (availW / availH.coerceAtLeast(1f) > frameAspect) {
            framePxH = availH
            framePxW = framePxH * frameAspect
        } else {
            framePxW = availW
            framePxH = framePxW / frameAspect
        }

        val frameDpW = with(density) { framePxW.toDp() }
        val frameDpH = with(density) { framePxH.toDp() }

        val visW = baseW * clip.transform.scale
        val visH = baseH * clip.transform.scale
        val leftFrac = 0.5f + clip.transform.panX - visW / 2f
        val topFrac = 0.5f + clip.transform.panY - visH / 2f

        Box(
            modifier = Modifier
                .width(frameDpW)
                .height(frameDpH)
                .clip(RoundedCornerShape(10.dp))
                .background(Color.Black)
                .border(1.5.dp, AccentCyan.copy(alpha = 0.55f), RoundedCornerShape(10.dp))
                .clipToBounds()
        ) {
            if (frameBitmap != null) {
                val bmp = remember(frameBitmap) { frameBitmap.asImageBitmap() }
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val dstX = (leftFrac * size.width).roundToInt()
                    val dstY = (topFrac * size.height).roundToInt()
                    val dstW = (visW * size.width).roundToInt().coerceAtLeast(1)
                    val dstH = (visH * size.height).roundToInt().coerceAtLeast(1)
                    drawImage(
                        image = bmp,
                        dstOffset = IntOffset(dstX, dstY),
                        dstSize = IntSize(dstW, dstH),
                        colorFilter = colorFilter
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Rounded.Movie,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier
                        .size(40.dp)
                        .align(Alignment.Center)
                )
            }

            // Preview time badge
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xBB0E1116))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(10.dp),
                            strokeWidth = 1.5.dp,
                            color = AccentCyan
                        )
                    }
                    Text(
                        text = "$previewLabel · ${FormatUtils.formatDurationPrecise(previewTimeMs)}",
                        fontSize = 10.sp,
                        color = TextPrimary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Compare Original / Adjusted button when color edits are active
            if (canCompare) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (showOriginal) AccentAmber.copy(alpha = 0.85f) else Color(0xBB0E1116),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(onClick = onToggleOriginal)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Compare,
                            contentDescription = LocalAppStrings.current.compareOriginalDesc,
                            tint = if (showOriginal) Color.Black else AccentCyan,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (showOriginal) LocalAppStrings.current.previewOriginal else LocalAppStrings.current.previewEdited,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (showOriginal) Color.Black else TextPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TrimTabContent(
    durationMs: Long,
    startMs: Long,
    endMs: Long,
    filmstrip: List<Bitmap>,
    filmstripLoading: Boolean,
    onStartChange: (Long) -> Unit,
    onEndChange: (Long) -> Unit,
    onResetTrim: () -> Unit,
    hasTrimEdits: Boolean
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Start / Kept / End summary row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TrimReadoutCard(
                label = strings.startLabel,
                value = FormatUtils.formatDurationPrecise(startMs),
                accent = AccentCyan,
                modifier = Modifier.weight(1f)
            )
            TrimReadoutCard(
                label = strings.clipLengthLabel,
                value = FormatUtils.formatDurationPrecise((endMs - startMs).coerceAtLeast(0L)),
                accent = if (hasTrimEdits) AccentAmber else TextPrimary,
                modifier = Modifier.weight(1f)
            )
            TrimReadoutCard(
                label = strings.endLabel,
                value = FormatUtils.formatDurationPrecise(endMs),
                accent = AccentCyan,
                modifier = Modifier.weight(1f)
            )
        }

        // Visual Filmstrip Range Trimmer
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, SurfaceStroke),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.dragHandlesHint,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    Text(
                        text = strings.fullDurationLabel(FormatUtils.formatDurationPrecise(durationMs)),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                FilmstripRangeBar(
                    durationMs = durationMs,
                    startMs = startMs,
                    endMs = endMs,
                    filmstrip = filmstrip,
                    isLoading = filmstripLoading,
                    onStartChange = onStartChange,
                    onEndChange = onEndChange
                )
            }
        }

        // Fine-tune nudge controls for exact cuts
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, SurfaceStroke),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NudgeRow(
                    label = strings.startLabel,
                    onNudge = { delta -> onStartChange(startMs + delta) }
                )
                NudgeRow(
                    label = strings.endLabel,
                    onNudge = { delta -> onEndChange(endMs + delta) }
                )
            }
        }

        if (hasTrimEdits) {
            OutlinedButton(
                onClick = onResetTrim,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, SurfaceStroke)
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.resetTrim, color = TextSecondary, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun TrimReadoutCard(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SurfaceCard,
        border = BorderStroke(1.dp, SurfaceStroke),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = accent
            )
        }
    }
}

@Composable
private fun FilmstripRangeBar(
    durationMs: Long,
    startMs: Long,
    endMs: Long,
    filmstrip: List<Bitmap>,
    isLoading: Boolean,
    onStartChange: (Long) -> Unit,
    onEndChange: (Long) -> Unit
) {
    val handleWidthDp = 16.dp
    val barHeightDp = 58.dp
    val safeDuration = durationMs.coerceAtLeast(1L)
    val startFrac = (startMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    val endFrac = (endMs.toFloat() / safeDuration.toFloat()).coerceIn(startFrac, 1f)

    val currentStartMs by rememberUpdatedState(startMs)
    val currentEndMs by rememberUpdatedState(endMs)
    val currentOnStart by rememberUpdatedState(onStartChange)
    val currentOnEnd by rememberUpdatedState(onEndChange)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(barHeightDp)
    ) {
        val density = LocalDensity.current
        val handleWpx = with(density) { handleWidthDp.toPx() }
        val totalWpx = with(density) { maxWidth.toPx() }
        val trackWpx = (totalWpx - handleWpx * 2f).coerceAtLeast(1f)

        val startOffsetPx = handleWpx + startFrac * trackWpx
        val endOffsetPx = handleWpx + endFrac * trackWpx

        // Thumbnail strip background
        Box(
            modifier = Modifier
                .padding(horizontal = handleWidthDp)
                .fillMaxSize()
                .clip(RoundedCornerShape(6.dp))
                .background(Color.Black)
        ) {
            if (filmstrip.isNotEmpty()) {
                Row(modifier = Modifier.fillMaxSize()) {
                    filmstrip.forEach { bmp ->
                        val img = remember(bmp) { bmp.asImageBitmap() }
                        Image(
                            bitmap = img,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }
                }
            } else if (isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = AccentCyan
                    )
                }
            }

            // Dimmed excluded regions (left of start, right of end)
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(with(density) { (startFrac * trackWpx).toDp() })
                    .background(Color(0xBB000000))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(with(density) { ((1f - endFrac) * trackWpx).toDp() })
                    .background(Color(0xBB000000))
            )
        }

        // Active range top/bottom highlight border
        Box(
            modifier = Modifier
                .offset { IntOffset(startOffsetPx.roundToInt(), 0) }
                .width(with(density) { ((endFrac - startFrac) * trackWpx).coerceAtLeast(0f).toDp() })
                .fillMaxHeight()
                .border(2.dp, AccentCyan)
        )

        // Start handle (left)
        Box(
            modifier = Modifier
                .offset { IntOffset((startOffsetPx - handleWpx).roundToInt(), 0) }
                .width(handleWidthDp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp))
                .background(AccentCyan)
                .pointerInput(safeDuration, trackWpx) {
                    detectHorizontalDragGestures { _, dragAmount ->
                        val deltaMs = ((dragAmount / trackWpx) * safeDuration).toLong()
                        currentOnStart(currentStartMs + deltaMs)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(22.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF062535))
            )
        }

        // End handle (right)
        Box(
            modifier = Modifier
                .offset { IntOffset(endOffsetPx.roundToInt(), 0) }
                .width(handleWidthDp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
                .background(AccentCyan)
                .pointerInput(safeDuration, trackWpx) {
                    detectHorizontalDragGestures { _, dragAmount ->
                        val deltaMs = ((dragAmount / trackWpx) * safeDuration).toLong()
                        currentOnEnd(currentEndMs + deltaMs)
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(22.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF062535))
            )
        }
    }
}

@Composable
private fun NudgeRow(
    label: String,
    onNudge: (Long) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = TextSecondary,
            modifier = Modifier.width(38.dp)
        )
        listOf(-500L to "−0.5s", -100L to "−0.1s", 100L to "+0.1s", 500L to "+0.5s").forEach { (delta, text) ->
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = SurfaceElevated,
                border = BorderStroke(1.dp, SurfaceStroke),
                modifier = Modifier
                    .weight(1f)
                    .height(32.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onNudge(delta) }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = text,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun AdjustTabContent(
    adjustments: ClipAdjustments,
    onAdjustmentsChange: (ClipAdjustments) -> Unit,
    onReset: () -> Unit
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, SurfaceStroke),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AdjustmentSliderRow(
                    icon = Icons.Rounded.BrightnessMedium,
                    label = strings.brightnessLabel,
                    value = adjustments.brightness,
                    hintLeft = strings.hintDarker,
                    hintRight = strings.hintBrighter,
                    onValueChange = { onAdjustmentsChange(adjustments.copy(brightness = it)) }
                )
                AdjustmentSliderRow(
                    icon = Icons.Rounded.Contrast,
                    label = strings.contrastLabel,
                    value = adjustments.contrast,
                    hintLeft = strings.hintSofter,
                    hintRight = strings.hintPunchier,
                    onValueChange = { onAdjustmentsChange(adjustments.copy(contrast = it)) }
                )
                AdjustmentSliderRow(
                    icon = Icons.Rounded.Palette,
                    label = strings.tintLabel,
                    value = adjustments.tint,
                    hintLeft = strings.hintGreen,
                    hintRight = strings.hintMagenta,
                    activeColor = AccentAmber,
                    onValueChange = { onAdjustmentsChange(adjustments.copy(tint = it)) }
                )
                AdjustmentSliderRow(
                    icon = Icons.Rounded.AutoAwesome,
                    label = strings.saturationLabel,
                    value = adjustments.saturation,
                    hintLeft = strings.hintBW,
                    hintRight = strings.hintVivid,
                    onValueChange = { onAdjustmentsChange(adjustments.copy(saturation = it)) }
                )
            }
        }

        if (!adjustments.isIdentity) {
            OutlinedButton(
                onClick = onReset,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, SurfaceStroke)
            ) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.resetAdjustments, color = TextSecondary, fontSize = 13.sp)
            }
        } else {
            Text(
                text = strings.doubleTapResetHint,
                style = MaterialTheme.typography.labelSmall,
                color = TextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun AdjustmentSliderRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    value: Float,
    hintLeft: String,
    hintRight: String,
    activeColor: Color = AccentCyan,
    onValueChange: (Float) -> Unit
) {
    val pct = (value * 100f).roundToInt()
    val sign = if (pct > 0) "+" else ""
    val isModified = abs(value) >= 0.005f

    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { onValueChange(0f) })
                },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isModified) activeColor else TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary
                )
            }
            Text(
                text = "$sign$pct",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (isModified) activeColor else TextMuted
            )
        }
        Slider(
            value = value.coerceIn(-1f, 1f),
            onValueChange = { raw ->
                // Light snap to center 0
                val snapped = if (abs(raw) < 0.03f) 0f else raw
                onValueChange(snapped)
            },
            valueRange = -1f..1f,
            colors = SliderDefaults.colors(
                thumbColor = if (isModified) activeColor else TextSecondary,
                activeTrackColor = activeColor.copy(alpha = 0.85f),
                inactiveTrackColor = SurfaceElevated
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = hintLeft, fontSize = 10.sp, color = TextMuted)
            Text(text = hintRight, fontSize = 10.sp, color = TextMuted)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TransitionTabContent(
    clip: VideoClip,
    clipIndex: Int,
    totalClips: Int,
    prevClip: VideoClip?,
    nextClip: VideoClip?,
    transitionAfter: ClipTransition,
    transitionBefore: ClipTransition,
    onTransitionAfterChange: (ClipTransition) -> Unit,
    onTransitionBeforeChange: (ClipTransition) -> Unit
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (totalClips <= 1) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SurfaceCard,
                border = BorderStroke(1.dp, SurfaceStroke),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapHoriz,
                        contentDescription = null,
                        tint = AccentCyan.copy(alpha = 0.7f),
                        modifier = Modifier.size(30.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = strings.noJoinYetTitle,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = strings.noJoinYetSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
            return
        }

        if (nextClip != null) {
            TransitionSelectorCard(
                title = strings.transitionToVideo(clipIndex + 2),
                fromBitmap = clip.thumbnail,
                toBitmap = nextClip.thumbnail,
                transition = transitionAfter,
                onChange = onTransitionAfterChange
            )
        }

        if (prevClip != null) {
            TransitionSelectorCard(
                title = strings.transitionFromVideo(clipIndex),
                fromBitmap = prevClip.thumbnail,
                toBitmap = clip.thumbnail,
                transition = transitionBefore,
                onChange = onTransitionBeforeChange
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransitionSelectorCard(
    title: String,
    fromBitmap: Bitmap?,
    toBitmap: Bitmap?,
    transition: ClipTransition,
    onChange: (ClipTransition) -> Unit
) {
    val strings = LocalAppStrings.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SurfaceCard,
        border = BorderStroke(1.dp, SurfaceStroke),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 14.sp
                )
                Text(
                    text = if (transition.isCut) {
                        strings.transitionLabel(TransitionType.CUT)
                    } else {
                        "${strings.transitionLabel(transition.type)} · ${String.format(Locale.US, "%.1fs", transition.durationMs / 1000f)}"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (transition.isCut) TextMuted else AccentCyan
                )
            }

            TransitionAnimatedPreview(
                fromBitmap = fromBitmap,
                toBitmap = toBitmap,
                type = transition.type,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TransitionType.entries.forEach { type ->
                    val selected = type == transition.type
                    FilterChip(
                        selected = selected,
                        onClick = { onChange(transition.copy(type = type)) },
                        label = { Text(strings.transitionLabel(type), fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AccentCyan.copy(alpha = 0.2f),
                            selectedLabelColor = AccentCyan,
                            containerColor = SurfaceElevated,
                            labelColor = TextSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = SurfaceStroke,
                            selectedBorderColor = AccentCyan.copy(alpha = 0.65f)
                        )
                    )
                }
            }

            if (!transition.isCut) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = strings.transitionDurationLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(end = 4.dp)
                    )
                    ClipTransition.DURATION_OPTIONS_MS.forEach { ms ->
                        val selected = transition.durationMs == ms
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (selected) AccentAmber.copy(alpha = 0.2f) else SurfaceElevated,
                            border = BorderStroke(
                                1.dp,
                                if (selected) AccentAmber.copy(alpha = 0.65f) else SurfaceStroke
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onChange(transition.copy(durationMs = ms)) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = String.format(Locale.US, "%.1fs", ms / 1000f),
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) AccentAmber else TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransitionAnimatedPreview(
    fromBitmap: Bitmap?,
    toBitmap: Bitmap?,
    type: TransitionType,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "transitionPreview")
    val rawT by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "t"
    )
    // Hold clip A briefly (0..0.2), animate transition (0.2..0.8), hold clip B briefly (0.8..1.0)
    val p = ((rawT - 0.2f) / 0.6f).coerceIn(0f, 1f)

    val fromImg = remember(fromBitmap) { fromBitmap?.asImageBitmap() }
    val toImg = remember(toBitmap) { toBitmap?.asImageBitmap() }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color.Black)
            .border(1.dp, SurfaceStroke, RoundedCornerShape(10.dp))
            .clipToBounds()
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width.roundToInt().coerceAtLeast(1)
            val h = size.height.roundToInt().coerceAtLeast(1)
            val dstSize = IntSize(w, h)

            fun drawClipA(alpha: Float = 1f) {
                if (fromImg != null) {
                    drawImage(image = fromImg, dstSize = dstSize, alpha = alpha)
                } else {
                    drawRect(color = Color(0xFF1F3A52), alpha = alpha)
                }
            }

            fun drawClipB(alpha: Float = 1f) {
                if (toImg != null) {
                    drawImage(image = toImg, dstSize = dstSize, alpha = alpha)
                } else {
                    drawRect(color = Color(0xFF52231F), alpha = alpha)
                }
            }

            when (type) {
                TransitionType.CUT -> {
                    if (p < 0.5f) drawClipA() else drawClipB()
                }
                TransitionType.CROSS_DISSOLVE -> {
                    drawClipA(1f)
                    drawClipB(p)
                }
                TransitionType.FADE_BLACK -> {
                    if (p < 0.5f) {
                        drawRect(Color.Black)
                        drawClipA(1f - p * 2f)
                    } else {
                        drawRect(Color.Black)
                        drawClipB((p - 0.5f) * 2f)
                    }
                }
                TransitionType.FADE_WHITE -> {
                    if (p < 0.5f) {
                        drawRect(Color.White)
                        drawClipA(1f - p * 2f)
                    } else {
                        drawRect(Color.White)
                        drawClipB((p - 0.5f) * 2f)
                    }
                }
                TransitionType.WIPE_LEFT -> {
                    drawClipA()
                    clipRect(left = size.width * (1f - p)) { drawClipB() }
                }
                TransitionType.WIPE_RIGHT -> {
                    drawClipA()
                    clipRect(right = size.width * p) { drawClipB() }
                }
                TransitionType.WIPE_UP -> {
                    drawClipA()
                    clipRect(top = size.height * (1f - p)) { drawClipB() }
                }
                TransitionType.WIPE_DOWN -> {
                    drawClipA()
                    clipRect(bottom = size.height * p) { drawClipB() }
                }
            }
        }
    }
}

@Composable
fun JoinTransitionDialog(
    fromIndex: Int,
    fromClip: VideoClip,
    toClip: VideoClip,
    onSelect: (ClipTransition) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SurfaceElevated,
            border = BorderStroke(1.dp, SurfaceStroke),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TransitionSelectorCard(
                    title = strings.joinPairTitle(fromIndex + 1, fromIndex + 2),
                    fromBitmap = fromClip.thumbnail,
                    toBitmap = toClip.thumbnail,
                    transition = fromClip.transitionAfter,
                    onChange = onSelect
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(strings.done, color = AccentCyan, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

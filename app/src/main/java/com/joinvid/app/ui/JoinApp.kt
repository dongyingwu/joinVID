package com.joinvid.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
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
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.joinvid.app.JoinViewModel
import com.joinvid.app.model.AudioLevelInfo
import com.joinvid.app.model.AudioLevelMode
import com.joinvid.app.model.ClipTransform
import com.joinvid.app.model.ClipTransition
import com.joinvid.app.model.EncodingPlan
import com.joinvid.app.model.ExportProgress
import com.joinvid.app.model.ExportSuccess
import com.joinvid.app.model.FormatUtils
import com.joinvid.app.model.FrameOption
import com.joinvid.app.model.JoinUiState
import com.joinvid.app.model.QualityPreset
import com.joinvid.app.model.ReferenceSpec
import com.joinvid.app.model.VideoClip
import com.joinvid.app.model.VideoCodecOption
import com.joinvid.app.ui.theme.AccentAmber
import com.joinvid.app.ui.theme.AccentCyan
import com.joinvid.app.ui.theme.AccentGreen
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
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JoinApp(
    state: JoinUiState,
    viewModel: JoinViewModel
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val appLanguage = AppLanguage.fromCode(state.languageCode)
    val strings = remember(appLanguage) { AppStrings.forLanguage(appLanguage) }

    CompositionLocalProvider(LocalAppStrings provides strings) {
        JoinAppContent(
            state = state,
            viewModel = viewModel,
            context = context,
            scope = scope,
            snackbarHostState = snackbarHostState,
            strings = strings
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun JoinAppContent(
    state: JoinUiState,
    viewModel: JoinViewModel,
    context: Context,
    scope: kotlinx.coroutines.CoroutineScope,
    snackbarHostState: SnackbarHostState,
    strings: AppStrings
) {

    val pickVideosLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addVideos(uris)
        }
    }

    val saveCopyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4")
    ) { destUri ->
        if (destUri != null) {
            viewModel.copyExportTo(destUri) { _, msg ->
                scope.launch { snackbarHostState.showSnackbar(msg) }
            }
        }
    }

    val legacyPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startJoin()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar(strings.storagePermissionNeeded)
            }
        }
    }

    val startExportWithPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            if (granted) {
                viewModel.startJoin()
            } else {
                legacyPermissionLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        } else {
            viewModel.startJoin()
        }
    }

    val openPicker: () -> Unit = {
        pickVideosLauncher.launch(SUPPORTED_VIDEO_MIME_TYPES)
    }

    val reference = state.referenceSpec
    val activeClip = state.activeClip
    val plan = viewModel.currentEncodingPlan(state)

    var transitionDialogIndex by remember { mutableStateOf<Int?>(null) }
    var showFrameOptionDialog by remember { mutableStateOf(false) }

    val editingIdx = state.editingClipIndex
    val editingClip = state.editingClip
    if (editingIdx != null && editingClip != null && reference != null) {
        EditClipScreen(
            clip = editingClip,
            clipIndex = editingIdx,
            totalClips = state.clips.size,
            prevClip = state.clips.getOrNull(editingIdx - 1),
            nextClip = state.clips.getOrNull(editingIdx + 1),
            reference = reference,
            onToggleTheme = { viewModel.toggleTheme() },
            onDone = { startMs, endMs, adjustments, after, before ->
                viewModel.applyClipEdits(
                    index = editingIdx,
                    trimStartMs = startMs,
                    trimEndMs = endMs,
                    adjustments = adjustments,
                    transitionAfter = after,
                    transitionBefore = before
                )
            },
            onCancel = { viewModel.closeEditScreen() }
        )
        return
    }

    Scaffold(
        containerColor = AppBg,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AppBg,
                    titleContentColor = TextPrimary
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(AccentRed.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Movie,
                                contentDescription = null,
                                tint = AccentRed,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "joinVID",
                                style = MaterialTheme.typography.titleLarge,
                                fontSize = 18.sp
                            )
                            if (reference != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(enabled = !state.isExporting) { showFrameOptionDialog = true }
                                        .padding(end = 4.dp)
                                ) {
                                    Text(
                                        text = strings.frameSummary(
                                            reference.width,
                                            reference.height,
                                            reference.frameRate,
                                            strings.targetAudioSummary(
                                                reference.hasAudio,
                                                reference.sampleRate,
                                                reference.channelCount
                                            )
                                        ),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AccentCyan,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowDropDown,
                                        contentDescription = strings.changeFrameSize,
                                        tint = AccentCyan,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                },
                actions = {
                    val isDarkTheme = LocalJoinPalette.current.option.isDark
                    IconButton(onClick = { viewModel.toggleTheme() }) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = if (isDarkTheme) "Light theme" else "Dark theme",
                            tint = AccentCyan
                        )
                    }
                    if (!state.isExporting) {
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = SurfaceCard,
                            border = BorderStroke(1.dp, SurfaceStroke),
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .clickable { viewModel.toggleLanguage() }
                        ) {
                            Text(
                                text = strings.language.toggleLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AccentCyan,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                maxLines = 1
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = if (state.frameOption.isCustomSize) AccentCyan.copy(alpha = 0.16f) else SurfaceCard,
                            border = BorderStroke(
                                1.dp,
                                if (state.frameOption.isCustomSize) AccentCyan.copy(alpha = 0.65f) else SurfaceStroke
                            ),
                            modifier = Modifier
                                .padding(end = if (state.clips.isNotEmpty()) 2.dp else 10.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .clickable { showFrameOptionDialog = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AspectRatio,
                                    contentDescription = strings.framePillDefault,
                                    tint = if (state.frameOption.isCustomSize) AccentCyan else TextSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (state.frameOption == FrameOption.FIRST_VIDEO) {
                                        strings.framePillDefault
                                    } else {
                                        state.frameOption.label
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (state.frameOption.isCustomSize) AccentCyan else TextPrimary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    if (state.clips.isNotEmpty() && !state.isExporting) {
                        IconButton(onClick = { viewModel.clearAll() }) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = strings.startOver,
                                tint = TextSecondary
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (state.clips.isEmpty() || reference == null || activeClip == null) {
                EmptyStartScreen(
                    frameOption = state.frameOption,
                    onFrameOptionSelected = viewModel::setFrameOption,
                    onLoadFirst = openPicker
                )
            } else {
                FrameEditorScreen(
                    clips = state.clips,
                    selectedIndex = state.selectedIndex.coerceIn(0, state.clips.lastIndex),
                    activeClip = activeClip,
                    reference = reference,
                    isBusy = state.isProbing || state.isExporting,
                    onSelectClip = viewModel::selectClip,
                    onUpdateTransform = viewModel::updateActiveClipTransform,
                    onScaleChange = viewModel::setActiveScale,
                    onFit = viewModel::fitActiveClip,
                    onFill = viewModel::fillActiveClip,
                    onCenter = viewModel::centerActiveClip,
                    onReset = viewModel::resetActiveClip,
                    onMoveLeft = { viewModel.moveClipLeft(state.selectedIndex) },
                    onMoveRight = { viewModel.moveClipRight(state.selectedIndex) },
                    onRemove = { viewModel.removeClip(state.selectedIndex) },
                    onAddClick = openPicker,
                    onEditClick = { viewModel.openEditScreen(state.selectedIndex) },
                    onJoinClick = { viewModel.openJoinDialog() },
                    onJoinBadgeClick = { idx -> transitionDialogIndex = idx }
                )
            }

            AnimatedVisibility(
                visible = state.isProbing,
                modifier = Modifier.align(Alignment.Center)
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = SurfaceElevated,
                    border = BorderStroke(1.dp, SurfaceStroke),
                    tonalElevation = 6.dp
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.5.dp,
                            color = AccentCyan
                        )
                        Text(
                            text = state.probingMessage.ifEmpty { strings.loadingVideo },
                            color = TextPrimary,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
        }
    }

    if (showFrameOptionDialog) {
        FrameOptionDialog(
            selected = state.frameOption,
            firstClip = state.clips.firstOrNull { it.hasVideo },
            onSelect = { option ->
                viewModel.setFrameOption(option)
                showFrameOptionDialog = false
            },
            onDismiss = { showFrameOptionDialog = false }
        )
    }

    transitionDialogIndex?.let { fromIdx ->
        val fromClip = state.clips.getOrNull(fromIdx)
        val toClip = state.clips.getOrNull(fromIdx + 1)
        if (fromClip != null && toClip != null) {
            JoinTransitionDialog(
                fromIndex = fromIdx,
                fromClip = fromClip,
                toClip = toClip,
                onSelect = { transition -> viewModel.setTransitionAfter(fromIdx, transition) },
                onDismiss = { transitionDialogIndex = null }
            )
        } else {
            transitionDialogIndex = null
        }
    }

    if (state.showJoinDialog && reference != null && plan != null) {
        JoinExportDialog(
            state = state,
            reference = reference,
            plan = plan,
            onOutputNameChange = viewModel::setOutputName,
            onAudioLevelModeSelected = viewModel::setAudioLevelMode,
            onPresetSelected = viewModel::setPreset,
            onCodecSelected = viewModel::setCodec,
            onConfirmExport = startExportWithPermission,
            onDismiss = { viewModel.dismissJoinDialog() }
        )
    }

    if (state.isExporting) {
        ExportProgressDialog(
            progress = state.exportProgress,
            outputName = state.effectiveOutputName,
            onCancel = { viewModel.cancelExport() }
        )
    }

    state.exportSuccess?.let { result ->
        ExportSuccessDialog(
            result = result,
            onPlay = { openVideo(context, result) },
            onShare = { shareVideo(context, result, strings.shareMp4Title) },
            onSaveCopy = { saveCopyLauncher.launch(result.fileName) },
            onDismiss = { viewModel.dismissSuccess() }
        )
    }

    state.errorMessage?.let { message ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissError() },
            containerColor = SurfaceElevated,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = AccentRed
                )
            },
            title = { Text(strings.notice, color = TextPrimary) },
            text = { Text(message, color = TextSecondary, style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissError() }) {
                    Text(strings.ok, color = AccentRed, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyStartScreen(
    frameOption: FrameOption,
    onFrameOptionSelected: (FrameOption) -> Unit,
    onLoadFirst: () -> Unit
) {
    val strings = LocalAppStrings.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(80.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(SurfaceCard)
                .border(1.dp, SurfaceStroke, RoundedCornerShape(22.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.VideoLibrary,
                contentDescription = null,
                tint = AccentRed,
                modifier = Modifier.size(38.dp)
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = strings.loadFirstTitle,
            style = MaterialTheme.typography.titleLarge,
            fontSize = 22.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = strings.loadFirstSubtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(18.dp))
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, SurfaceStroke),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AspectRatio,
                        contentDescription = null,
                        tint = AccentCyan,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = strings.outputFrame,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = strings.frameOptionLabel(frameOption),
                        style = MaterialTheme.typography.labelSmall,
                        color = AccentCyan
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FrameOption.entries.forEach { option ->
                        val selected = option == frameOption
                        FilterChip(
                            selected = selected,
                            onClick = { onFrameOptionSelected(option) },
                            leadingIcon = {
                                AspectRatioGlyph(
                                    option = option,
                                    color = if (selected) AccentCyan else TextMuted
                                )
                            },
                            label = { Text(strings.frameOptionLabel(option), fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentCyan.copy(alpha = 0.18f),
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
            }
        }
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onLoadFirst,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AccentRed)
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = strings.loadFirstButton,
                fontWeight = FontWeight.SemiBold,
                fontSize = 16.sp
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = strings.supportedFormatsHint,
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun AspectRatioGlyph(
    option: FrameOption,
    color: Color
) {
    val (w, h) = when {
        option.width == null || option.height == null -> 13.dp to 10.dp
        option.width == option.height -> 11.dp to 11.dp
        option.width > option.height -> 14.dp to 8.dp
        else -> 8.dp to 14.dp
    }
    Box(
        modifier = Modifier.size(16.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .width(w)
                .height(h)
                .border(1.3.dp, color, RoundedCornerShape(2.dp))
        )
    }
}

@Composable
private fun FrameOptionDialog(
    selected: FrameOption,
    firstClip: VideoClip?,
    onSelect: (FrameOption) -> Unit,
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
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AspectRatio,
                        contentDescription = null,
                        tint = AccentCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = strings.outputFrameSizeTitle,
                        style = MaterialTheme.typography.titleLarge,
                        fontSize = 18.sp
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                FrameOption.entries.forEach { option ->
                    val isSelected = option == selected
                    val detailText = if (option == FrameOption.FIRST_VIDEO) {
                        if (firstClip != null) {
                            "${ReferenceSpec.ensureEven(firstClip.displayWidth)}×${ReferenceSpec.ensureEven(firstClip.displayHeight)} (${firstClip.aspectRatioLabel})"
                        } else {
                            strings.matchVideo1
                        }
                    } else {
                        option.aspectHint
                    }
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) AccentCyan.copy(alpha = 0.16f) else SurfaceCard,
                        border = BorderStroke(
                            1.dp,
                            if (isSelected) AccentCyan.copy(alpha = 0.7f) else SurfaceStroke
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(option) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            AspectRatioGlyph(
                                option = option,
                                color = if (isSelected) AccentCyan else TextSecondary
                            )
                            Text(
                                text = strings.frameOptionLabel(option),
                                fontSize = 14.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) AccentCyan else TextPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = detailText,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) AccentCyan.copy(alpha = 0.9f) else TextMuted
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(strings.close, color = TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun FrameEditorScreen(
    clips: List<VideoClip>,
    selectedIndex: Int,
    activeClip: VideoClip,
    reference: ReferenceSpec,
    isBusy: Boolean,
    onSelectClip: (Int) -> Unit,
    onUpdateTransform: (ClipTransform) -> Unit,
    onScaleChange: (Float) -> Unit,
    onFit: () -> Unit,
    onFill: () -> Unit,
    onCenter: () -> Unit,
    onReset: () -> Unit,
    onMoveLeft: () -> Unit,
    onMoveRight: () -> Unit,
    onRemove: () -> Unit,
    onAddClick: () -> Unit,
    onEditClick: () -> Unit,
    onJoinClick: () -> Unit,
    onJoinBadgeClick: (Int) -> Unit
) {
    val strings = LocalAppStrings.current
    val listState = rememberLazyListState()
    LaunchedEffect(selectedIndex, clips.size) {
        if (selectedIndex in clips.indices) {
            listState.animateScrollToItem(selectedIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        // Step strip: quick switch between loaded videos + tappable join transition badges
        LazyRow(
            state = listState,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            contentPadding = PaddingValues(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            itemsIndexed(clips, key = { _, c -> c.id }) { idx, clip ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ClipStripChip(
                        index = idx,
                        clip = clip,
                        selected = idx == selectedIndex,
                        enabled = !isBusy,
                        onClick = { onSelectClip(idx) }
                    )
                    if (idx < clips.lastIndex) {
                        JoinTransitionBadge(
                            transition = clip.transitionAfter,
                            enabled = !isBusy,
                            onClick = { onJoinBadgeClick(idx) }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Active clip info + reorder / remove controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (selectedIndex == 0) {
                        strings.video1Reference
                    } else {
                        strings.videoIndexOf(selectedIndex + 1, clips.size)
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (selectedIndex == 0) AccentCyan else TextPrimary
                )
                val levelText = if (activeClip.hasAudio && activeClip.audioLevel?.hasSignal == true) {
                    " · ${String.format(Locale.US, "%.0f dB", activeClip.audioLevel.rmsDb)}"
                } else if (!activeClip.hasAudio) {
                    " · ${strings.noAudio}"
                } else {
                    ""
                }
                val editTags = buildList {
                    if (activeClip.isTrimmed) add(strings.tagTrimmed)
                    if (activeClip.hasColorEdits) add(strings.tagAdjusted)
                }
                val editSuffix = if (editTags.isNotEmpty()) " · ${editTags.joinToString(", ")}" else ""
                Text(
                    text = "${activeClip.displayName} · ${activeClip.displayWidth}×${activeClip.displayHeight} · ${activeClip.videoCodecLabel} · ${FormatUtils.formatDuration(activeClip.trimmedDurationMs)}$levelText$editSuffix",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onMoveLeft,
                enabled = !isBusy && selectedIndex > 0,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = strings.moveEarlier,
                    tint = if (selectedIndex > 0) TextSecondary else SurfaceStroke,
                    modifier = Modifier.size(16.dp)
                )
            }
            IconButton(
                onClick = onMoveRight,
                enabled = !isBusy && selectedIndex < clips.lastIndex,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = strings.moveLater,
                    tint = if (selectedIndex < clips.lastIndex) TextSecondary else SurfaceStroke,
                    modifier = Modifier.size(16.dp)
                )
            }
            IconButton(
                onClick = onRemove,
                enabled = !isBusy,
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = strings.removeVideo,
                    tint = AccentRed.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Main interactive scale & pan frame preview (always exact aspect ratio of Video 1)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center
        ) {
            InteractiveVideoFrame(
                clip = activeClip,
                reference = reference,
                enabled = !isBusy,
                onTransformChange = onUpdateTransform,
                onDoubleTapReset = onReset
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Scale slider + quick helper actions
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = SurfaceCard,
            border = BorderStroke(1.dp, SurfaceStroke),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.scaleLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    Text(
                        text = strings.scalePanSummary(
                            (activeClip.transform.scale * 100f).roundToInt(),
                            (activeClip.transform.panX * 100f).roundToInt(),
                            (activeClip.transform.panY * 100f).roundToInt()
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = AccentCyan
                    )
                }
                Slider(
                    value = activeClip.transform.scale.coerceIn(ClipTransform.MIN_SCALE, 4.0f),
                    onValueChange = onScaleChange,
                    valueRange = ClipTransform.MIN_SCALE..4.0f,
                    enabled = !isBusy,
                    colors = SliderDefaults.colors(
                        thumbColor = AccentCyan,
                        activeTrackColor = AccentCyan,
                        inactiveTrackColor = SurfaceElevated
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(30.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionPill(strings.fit, enabled = !isBusy, modifier = Modifier.weight(1f), onClick = onFit)
                    QuickActionPill(strings.fill, enabled = !isBusy, modifier = Modifier.weight(1f), onClick = onFill)
                    QuickActionPill(strings.center, enabled = !isBusy, modifier = Modifier.weight(1f), onClick = onCenter)
                    QuickActionPill(strings.reset, enabled = !isBusy, modifier = Modifier.weight(1f), onClick = onReset)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Primary action controls: Append Video / Edit Clip, plus full-width Export CTA
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onAddClick,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.5.dp, AccentCyan.copy(alpha = 0.8f))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = AccentCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.appendVideo,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AccentCyan,
                        maxLines = 1
                    )
                }

                OutlinedButton(
                    onClick = onEditClick,
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.5.dp,
                        if (activeClip.hasEdits) AccentAmber.copy(alpha = 0.9f) else SurfaceStroke
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        tint = if (activeClip.hasEdits) AccentAmber else TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = strings.editClip,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (activeClip.hasEdits) AccentAmber else TextPrimary,
                        maxLines = 1
                    )
                }
            }

            Button(
                onClick = onJoinClick,
                enabled = !isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = AccentRed)
            ) {
                Text(
                    text = strings.exportVideosButton(clips.size),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = OnAccent,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun InteractiveVideoFrame(
    clip: VideoClip,
    reference: ReferenceSpec,
    enabled: Boolean,
    onTransformChange: (ClipTransform) -> Unit,
    onDoubleTapReset: () -> Unit
) {
    val currentTransform by rememberUpdatedState(clip.transform)
    val currentCallback by rememberUpdatedState(onTransformChange)

    val frameAspect = reference.aspectRatio.coerceIn(0.35f, 3.0f)
    val clipAspect = clip.aspectRatio.coerceIn(0.1f, 10f)

    // Base Fit dimensions as fraction of frame (scale = 1.0f, centered)
    val baseW = if (clipAspect >= frameAspect) 1f else clipAspect / frameAspect
    val baseH = if (clipAspect >= frameAspect) frameAspect / clipAspect else 1f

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
                .border(
                    width = 1.5.dp,
                    color = AccentCyan.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(10.dp)
                )
                .clipToBounds()
                .pointerInput(clip.id, enabled) {
                    if (!enabled) return@pointerInput
                    detectTapGestures(
                        onDoubleTap = { onDoubleTapReset() }
                    )
                }
                .pointerInput(clip.id, enabled, framePxW, framePxH) {
                    if (!enabled) return@pointerInput
                    detectTransformGestures { _, pan, zoom, _ ->
                        val t = currentTransform
                        val nextScale = (t.scale * zoom).coerceIn(
                            ClipTransform.MIN_SCALE,
                            ClipTransform.MAX_SCALE
                        )
                        var nextPanX = (t.panX + pan.x / framePxW.coerceAtLeast(1f))
                            .coerceIn(-ClipTransform.MAX_PAN, ClipTransform.MAX_PAN)
                        var nextPanY = (t.panY + pan.y / framePxH.coerceAtLeast(1f))
                            .coerceIn(-ClipTransform.MAX_PAN, ClipTransform.MAX_PAN)

                        // Light snap to center when very close
                        if (abs(nextPanX) < 0.012f && abs(pan.x) < 12f) nextPanX = 0f
                        if (abs(nextPanY) < 0.012f && abs(pan.y) < 12f) nextPanY = 0f

                        currentCallback(
                            ClipTransform(
                                scale = nextScale,
                                panX = nextPanX,
                                panY = nextPanY
                            )
                        )
                    }
                }
        ) {
            if (clip.thumbnail != null) {
                val bmp = remember(clip.thumbnail) { clip.thumbnail.asImageBitmap() }
                val colorFilter = remember(clip.adjustments) {
                    if (clip.adjustments.isIdentity) null
                    else ColorFilter.colorMatrix(ColorMatrix(clip.adjustments.toAndroidColorMatrix()))
                }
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
                        .size(44.dp)
                        .align(Alignment.Center)
                )
            }

            // Center alignment guide lines
            val showCenterV = abs(clip.transform.panX) < 0.005f
            val showCenterH = abs(clip.transform.panY) < 0.005f
            if (showCenterV || showCenterH) {
                val guideColor = AccentCyan.copy(alpha = 0.28f)
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (showCenterV) {
                        drawLine(
                            color = guideColor,
                            start = Offset(size.width / 2f, 0f),
                            end = Offset(size.width / 2f, size.height),
                            strokeWidth = 1.5f
                        )
                    }
                    if (showCenterH) {
                        drawLine(
                            color = guideColor,
                            start = Offset(0f, size.height / 2f),
                            end = Offset(size.width, size.height / 2f),
                            strokeWidth = 1.5f
                        )
                    }
                }
            }

            // Subtle helper pill
            val strings = LocalAppStrings.current
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xAA0E1116))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = strings.frameGestureHint,
                    fontSize = 10.sp,
                    color = TextSecondary
                )
            }
        }
    }
}

@Composable
private fun ClipStripChip(
    index: Int,
    clip: VideoClip,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) SurfaceElevated else SurfaceCard,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) AccentCyan else SurfaceStroke
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(46.dp)
                    .height(30.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                if (clip.thumbnail != null) {
                    Image(
                        bitmap = clip.thumbnail.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.Movie,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            val strings = LocalAppStrings.current
            Column(modifier = Modifier.padding(end = 6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = if (index == 0) strings.chipRefLabel else "#${index + 1}",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) AccentCyan else TextPrimary
                    )
                    if (clip.hasEdits) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(AccentAmber)
                        )
                    }
                }
                Text(
                    text = FormatUtils.formatDuration(clip.trimmedDurationMs),
                    fontSize = 9.sp,
                    color = TextMuted
                )
            }
        }
    }
}

@Composable
private fun JoinTransitionBadge(
    transition: ClipTransition,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val active = !transition.isCut
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (active) AccentAmber.copy(alpha = 0.16f) else SurfaceCard,
        border = BorderStroke(
            width = 1.dp,
            color = if (active) AccentAmber.copy(alpha = 0.65f) else SurfaceStroke
        ),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.SwapHoriz,
                contentDescription = strings.joinTransitionDesc,
                tint = if (active) AccentAmber else TextMuted,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = strings.transitionShortLabel(transition.type),
                fontSize = 9.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = if (active) AccentAmber else TextMuted
            )
        }
    }
}

@Composable
private fun QuickActionPill(
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = SurfaceElevated,
        border = BorderStroke(1.dp, SurfaceStroke)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = if (enabled) TextPrimary else TextMuted
            )
        }
    }
}

@Composable
private fun JoinExportDialog(
    state: JoinUiState,
    reference: ReferenceSpec,
    plan: EncodingPlan,
    onOutputNameChange: (String) -> Unit,
    onAudioLevelModeSelected: (AudioLevelMode) -> Unit,
    onPresetSelected: (QualityPreset) -> Unit,
    onCodecSelected: (VideoCodecOption) -> Unit,
    onConfirmExport: () -> Unit,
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
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = strings.exportVideosButton(state.clips.size),
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "${reference.width}×${reference.height} · ${reference.frameRate} fps · ${FormatUtils.formatDuration(state.totalDurationMs)} · ~${FormatUtils.formatBytes(plan.estimatedSizeBytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = AccentCyan
                )
                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = state.outputName,
                    onValueChange = onOutputNameChange,
                    singleLine = true,
                    label = { Text(strings.fileNameLabel) },
                    suffix = { Text(".mp4", color = TextMuted) },
                    placeholder = { Text(state.effectiveOutputName.removeSuffix(".mp4"), color = TextMuted) },
                    trailingIcon = {
                        if (state.outputName.isNotEmpty()) {
                            IconButton(
                                onClick = { onOutputNameChange("") },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = strings.reset,
                                    tint = TextMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    },
                    supportingText = {
                        Text(
                            text = "${state.outputName.length}/${JoinUiState.MAX_OUTPUT_BASE_NAME_LENGTH}",
                            color = TextMuted,
                            fontSize = 10.sp,
                            textAlign = TextAlign.End,
                            modifier = Modifier.fillMaxWidth()
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AccentCyan,
                        unfocusedBorderColor = SurfaceStroke,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary,
                        focusedLabelColor = AccentCyan,
                        unfocusedLabelColor = TextSecondary
                    )
                )

                if (reference.hasAudio) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(strings.audioVolumeLabel, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AudioLevelMode.entries.forEach { mode ->
                            FilterChip(
                                selected = mode == state.audioLevelMode,
                                onClick = { onAudioLevelModeSelected(mode) },
                                label = { Text(strings.audioLevelLabel(mode), fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AccentCyan.copy(alpha = 0.2f),
                                    selectedLabelColor = AccentCyan,
                                    containerColor = SurfaceCard,
                                    labelColor = TextSecondary
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = mode == state.audioLevelMode,
                                    borderColor = SurfaceStroke,
                                    selectedBorderColor = AccentCyan.copy(alpha = 0.6f)
                                )
                            )
                        }
                    }
                    val adjustmentSummary = remember(state.clips, state.audioLevelMode, strings.language) {
                        buildAudioAdjustmentSummary(state.clips, state.audioLevelMode, strings)
                    }
                    Text(
                        text = adjustmentSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(strings.sizeAndQualityLabel, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QualityPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = preset == state.preset,
                            onClick = { onPresetSelected(preset) },
                            label = { Text(strings.presetLabel(preset), fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentRed.copy(alpha = 0.2f),
                                selectedLabelColor = AccentRed,
                                containerColor = SurfaceCard,
                                labelColor = TextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = preset == state.preset,
                                borderColor = SurfaceStroke,
                                selectedBorderColor = AccentRed.copy(alpha = 0.6f)
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(strings.codecLabel, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    VideoCodecOption.entries.forEach { codec ->
                        FilterChip(
                            selected = codec == state.codec,
                            onClick = { onCodecSelected(codec) },
                            label = {
                                Text(
                                    if (codec == VideoCodecOption.H264) strings.h264OptionLabel else strings.h265OptionLabel,
                                    fontSize = 12.sp
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentCyan.copy(alpha = 0.2f),
                                selectedLabelColor = AccentCyan,
                                containerColor = SurfaceCard,
                                labelColor = TextSecondary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = codec == state.codec,
                                borderColor = SurfaceStroke,
                                selectedBorderColor = AccentCyan.copy(alpha = 0.6f)
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = strings.savesToPath(state.effectiveOutputName),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SurfaceStroke)
                    ) {
                        Text(strings.cancel, color = TextSecondary)
                    }
                    Button(
                        onClick = onConfirmExport,
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentRed)
                    ) {
                        Text(strings.exportMp4Button, fontWeight = FontWeight.SemiBold, color = OnAccent)
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportProgressDialog(
    progress: ExportProgress?,
    outputName: String,
    onCancel: () -> Unit
) {
    val strings = LocalAppStrings.current
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SurfaceElevated,
            border = BorderStroke(1.dp, SurfaceStroke),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = progress?.statusText ?: strings.preparingFallback,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${progress?.progressPercent ?: 0}%",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = AccentRed
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = outputName,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(16.dp))
                val fraction = ((progress?.progressPercent ?: 0) / 100f).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { fraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape),
                    color = AccentRed,
                    trackColor = SurfaceCard
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val elapsed = FormatUtils.formatDuration(progress?.elapsedMs ?: 0L)
                    Text(
                        text = strings.elapsedLabel(elapsed),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    val etaText = progress?.estimatedRemainingMs?.let {
                        strings.etaLabel(FormatUtils.formatDuration(it))
                    } ?: strings.calculatingEta
                    Text(
                        text = etaText,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                TextButton(
                    onClick = onCancel,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(strings.cancel, color = TextSecondary)
                }
            }
        }
    }
}

@Composable
private fun ExportSuccessDialog(
    result: ExportSuccess,
    onPlay: () -> Unit,
    onShare: () -> Unit,
    onSaveCopy: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = SurfaceElevated,
            border = BorderStroke(1.dp, AccentGreen.copy(alpha = 0.4f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = AccentGreen,
                    modifier = Modifier.size(44.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = strings.exportComplete,
                    style = MaterialTheme.typography.titleLarge
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = result.displayPath,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SurfaceCard,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val ratioText = if (result.inputTotalSizeBytes > 0L) {
                            val pct = ((1.0 - result.outputSizeBytes.toDouble() / result.inputTotalSizeBytes.toDouble()) * 100.0).toInt()
                            if (pct > 0) strings.smallerPercent(pct) else ""
                        } else ""
                        SummaryRow(strings.sizeLabel, "${FormatUtils.formatBytes(result.outputSizeBytes)}$ratioText")
                        SummaryRow(strings.durationLabel, FormatUtils.formatDuration(result.durationMs))
                        SummaryRow(strings.formatLabel, "${result.width}×${result.height} · ${result.codecLabel}")
                        SummaryRow(strings.audioLabel, if (result.hasAudio) strings.aacMatched else strings.noneLabel)
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onPlay,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentRed)
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.playButton, fontWeight = FontWeight.SemiBold)
                    }
                    OutlinedButton(
                        onClick = onShare,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SurfaceStroke)
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = TextPrimary)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.shareButton, color = TextPrimary)
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onSaveCopy) {
                        Icon(
                            imageVector = Icons.Rounded.FileDownload,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = AccentCyan
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.saveCopyButton, color = AccentCyan)
                    }
                    TextButton(onClick = onDismiss) {
                        Text(strings.done, color = TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Text(text = value, style = MaterialTheme.typography.labelSmall, color = TextPrimary, fontWeight = FontWeight.Medium)
    }
}

private fun buildAudioAdjustmentSummary(
    clips: List<VideoClip>,
    mode: AudioLevelMode,
    strings: AppStrings
): String {
    if (mode == AudioLevelMode.ORIGINAL) return strings.audioLevelDescription(mode)
    val targetDb = when (mode) {
        AudioLevelMode.AUTO_EVEN -> AudioLevelInfo.AUTO_EVEN_TARGET_DB
        AudioLevelMode.MATCH_FIRST -> clips.firstOrNull { it.hasAudio }
            ?.audioLevel
            ?.takeIf { it.hasSignal }
            ?.rmsDb
            ?.coerceIn(-26f, -10f)
            ?: AudioLevelInfo.AUTO_EVEN_TARGET_DB
        AudioLevelMode.ORIGINAL -> return strings.audioLevelDescription(mode)
    }
    val parts = clips.mapIndexedNotNull { idx, clip ->
        val info = clip.audioLevel ?: return@mapIndexedNotNull null
        if (!clip.hasAudio || !info.hasSignal) return@mapIndexedNotNull null
        val gain = info.computeGainDb(targetDb)
        val sign = if (gain >= 0f) "+" else ""
        "#${idx + 1}: $sign${String.format(Locale.US, "%.1f", gain)} dB"
    }
    return if (parts.isEmpty()) {
        strings.audioLevelDescription(mode)
    } else {
        "${strings.audioLevelDescription(mode)}\n${parts.joinToString(" · ")}"
    }
}

private val SUPPORTED_VIDEO_MIME_TYPES = arrayOf(
    "video/*",
    "video/mp4",
    "video/webm",
    "video/x-matroska",
    "video/mkv",
    "application/x-matroska",
    "application/octet-stream"
)

private fun openVideo(context: Context, result: ExportSuccess) {
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(result.savedUri, "video/mp4")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { context.startActivity(intent) }
}

private fun shareVideo(context: Context, result: ExportSuccess, chooserTitle: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, result.savedUri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }
}

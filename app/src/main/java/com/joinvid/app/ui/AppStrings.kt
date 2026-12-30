package com.joinvid.app.ui

import androidx.compose.runtime.staticCompositionLocalOf
import com.joinvid.app.model.AudioLevelMode
import com.joinvid.app.model.FrameOption
import com.joinvid.app.model.QualityPreset
import com.joinvid.app.model.TransitionType
import java.util.Locale

enum class AppLanguage(val code: String, val toggleLabel: String) {
    EN("en", "中文"),
    ZH("zh", "EN");

    fun next(): AppLanguage = if (this == EN) ZH else EN

    companion object {
        fun fromCode(code: String?): AppLanguage = when (code?.lowercase(Locale.ROOT)) {
            "zh" -> ZH
            "en" -> EN
            else -> systemDefault()
        }

        fun systemDefault(): AppLanguage {
            val lang = Locale.getDefault().language.lowercase(Locale.ROOT)
            return if (lang.startsWith("zh")) ZH else EN
        }
    }
}

val LocalAppStrings = staticCompositionLocalOf<AppStrings> { EnglishStrings }

interface AppStrings {
    val language: AppLanguage

    // Top bar & common
    val startOver: String
    val framePillDefault: String
    val changeFrameSize: String
    val cancel: String
    val close: String
    val done: String
    val ok: String
    val notice: String
    val noAudio: String
    fun frameSummary(width: Int, height: Int, fps: Int, audioSummary: String): String
    fun targetAudioSummary(hasAudio: Boolean, sampleRate: Int, channelCount: Int): String

    // Probing & export status
    val loadingVideo: String
    fun loadingVideos(count: Int): String
    fun loadingProgress(index: Int, total: Int): String
    val startingExport: String
    val preparingClips: String
    val initializingEncoder: String
    val finalizingMp4: String
    val recodingAndJoining: String
    val loadAtLeastOne: String

    // Start screen
    val loadFirstTitle: String
    val loadFirstSubtitle: String
    val outputFrame: String
    val loadFirstButton: String
    val supportedFormatsHint: String

    // Frame option dialog
    val outputFrameSizeTitle: String
    val matchVideo1: String
    fun frameOptionLabel(option: FrameOption): String

    // Main editor
    val video1Reference: String
    fun videoIndexOf(index1: Int, total: Int): String
    val tagTrimmed: String
    val tagAdjusted: String
    val moveEarlier: String
    val moveLater: String
    val removeVideo: String
    val scaleLabel: String
    fun scalePanSummary(scalePct: Int, panXPct: Int, panYPct: Int): String
    val fit: String
    val fill: String
    val center: String
    val reset: String
    val appendVideo: String
    val editClip: String
    fun exportVideosButton(count: Int): String
    val frameGestureHint: String
    val chipRefLabel: String
    val joinTransitionDesc: String

    // Export dialog
    val fileNameLabel: String
    val audioVolumeLabel: String
    val sizeAndQualityLabel: String
    val codecLabel: String
    val h264OptionLabel: String
    val h265OptionLabel: String
    fun savesToPath(fileName: String): String
    val exportMp4Button: String
    fun audioLevelLabel(mode: AudioLevelMode): String
    fun audioLevelDescription(mode: AudioLevelMode): String
    fun presetLabel(preset: QualityPreset): String

    // Progress & success dialogs
    val preparingFallback: String
    fun elapsedLabel(time: String): String
    fun etaLabel(time: String): String
    val calculatingEta: String
    val exportComplete: String
    val sizeLabel: String
    val durationLabel: String
    val formatLabel: String
    val audioLabel: String
    val aacMatched: String
    val noneLabel: String
    fun smallerPercent(pct: Int): String
    val playButton: String
    val shareButton: String
    val saveCopyButton: String
    val shareMp4Title: String
    val storagePermissionNeeded: String
    val copySavedOk: String
    val copySavedFail: String

    // Edit screen
    fun editVideoTitle(index1: Int): String
    val tabTrim: String
    val tabAdjust: String
    val tabTransition: String
    val previewStart: String
    val previewEnd: String
    val previewOriginal: String
    val previewEdited: String
    val compareOriginalDesc: String
    val startLabel: String
    val endLabel: String
    val clipLengthLabel: String
    val dragHandlesHint: String
    fun fullDurationLabel(time: String): String
    val resetTrim: String
    val brightnessLabel: String
    val contrastLabel: String
    val tintLabel: String
    val saturationLabel: String
    val hintDarker: String
    val hintBrighter: String
    val hintSofter: String
    val hintPunchier: String
    val hintGreen: String
    val hintMagenta: String
    val hintBW: String
    val hintVivid: String
    val resetAdjustments: String
    val doubleTapResetHint: String
    val noJoinYetTitle: String
    val noJoinYetSubtitle: String
    fun transitionToVideo(nextIndex1: Int): String
    fun transitionFromVideo(prevIndex1: Int): String
    fun joinPairTitle(fromIndex1: Int, toIndex1: Int): String
    val transitionDurationLabel: String
    fun transitionLabel(type: TransitionType): String
    fun transitionShortLabel(type: TransitionType): String

    companion object {
        @Volatile
        var current: AppStrings = EnglishStrings

        fun forLanguage(language: AppLanguage): AppStrings = when (language) {
            AppLanguage.EN -> EnglishStrings
            AppLanguage.ZH -> ChineseStrings
        }
    }
}

object EnglishStrings : AppStrings {
    override val language = AppLanguage.EN

    override val startOver = "Start over"
    override val framePillDefault = "Frame"
    override val changeFrameSize = "Change frame size"
    override val cancel = "Cancel"
    override val close = "Close"
    override val done = "Done"
    override val ok = "OK"
    override val notice = "Notice"
    override val noAudio = "No audio"
    override fun frameSummary(width: Int, height: Int, fps: Int, audioSummary: String) =
        "Frame: ${width}×$height · $fps fps · $audioSummary"

    override fun targetAudioSummary(hasAudio: Boolean, sampleRate: Int, channelCount: Int): String {
        if (!hasAudio) return noAudio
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

    override val loadingVideo = "Loading video…"
    override fun loadingVideos(count: Int) = "Loading $count videos…"
    override fun loadingProgress(index: Int, total: Int) = "Loading $index of $total…"
    override val startingExport = "Starting export…"
    override val preparingClips = "Preparing clips…"
    override val initializingEncoder = "Initializing encoder…"
    override val finalizingMp4 = "Finalizing MP4…"
    override val recodingAndJoining = "Recoding & joining…"
    override val loadAtLeastOne = "Load at least one video first."

    override val loadFirstTitle = "Load your first video"
    override val loadFirstSubtitle =
        "Choose an output frame below (or match the first video automatically). Scale, pan, edit, and join clips into a compact MP4."
    override val outputFrame = "Output Frame"
    override val loadFirstButton = "Load First Video"
    override val supportedFormatsHint = "Supports MP4, WebM, MKV · H.264, H.265, VP9, AV1, Opus, AAC"

    override val outputFrameSizeTitle = "Output Frame Size"
    override val matchVideo1 = "Match Video 1"
    override fun frameOptionLabel(option: FrameOption) = option.label

    override val video1Reference = "Video 1 (Frame Reference)"
    override fun videoIndexOf(index1: Int, total: Int) = "Video $index1 of $total"
    override val tagTrimmed = "Trimmed"
    override val tagAdjusted = "Adjusted"
    override val moveEarlier = "Move earlier"
    override val moveLater = "Move later"
    override val removeVideo = "Remove video"
    override val scaleLabel = "Scale"
    override fun scalePanSummary(scalePct: Int, panXPct: Int, panYPct: Int) =
        "$scalePct%   ·   Pan ($panXPct%, $panYPct%)"
    override val fit = "Fit"
    override val fill = "Fill"
    override val center = "Center"
    override val reset = "Reset"
    override val appendVideo = "Append Video"
    override val editClip = "Edit Clip"
    override fun exportVideosButton(count: Int) =
        if (count <= 1) "Export Video" else "Export $count Videos as One"
    override val frameGestureHint = "Pinch to scale · Drag to pan · Double-tap reset"
    override val chipRefLabel = "#1 REF"
    override val joinTransitionDesc = "Join transition"

    override val fileNameLabel = "File name"
    override val audioVolumeLabel = "Audio Volume"
    override val sizeAndQualityLabel = "Size & Quality"
    override val codecLabel = "Codec"
    override val h264OptionLabel = "H.264 (YouTube)"
    override val h265OptionLabel = "H.265 (Smaller)"
    override fun savesToPath(fileName: String) = "Saves to Movies/joinVID/$fileName"
    override val exportMp4Button = "Export MP4"
    override fun audioLevelLabel(mode: AudioLevelMode) = mode.label
    override fun audioLevelDescription(mode: AudioLevelMode) = mode.description
    override fun presetLabel(preset: QualityPreset) = preset.label

    override val preparingFallback = "Preparing…"
    override fun elapsedLabel(time: String) = "Elapsed: $time"
    override fun etaLabel(time: String) = "ETA: $time"
    override val calculatingEta = "Calculating ETA…"
    override val exportComplete = "Export Complete"
    override val sizeLabel = "Size"
    override val durationLabel = "Duration"
    override val formatLabel = "Format"
    override val audioLabel = "Audio"
    override val aacMatched = "AAC matched"
    override val noneLabel = "None"
    override fun smallerPercent(pct: Int) = " ($pct% smaller)"
    override val playButton = "Play"
    override val shareButton = "Share"
    override val saveCopyButton = "Save Copy…"
    override val shareMp4Title = "Share MP4"
    override val storagePermissionNeeded =
        "Storage permission is needed to save MP4 on Android 9 or older."
    override val copySavedOk = "Copy saved successfully."
    override val copySavedFail = "Failed to save copy."

    override fun editVideoTitle(index1: Int) = "Edit Video $index1"
    override val tabTrim = "Trim"
    override val tabAdjust = "Adjust"
    override val tabTransition = "Transition"
    override val previewStart = "Start"
    override val previewEnd = "End"
    override val previewOriginal = "Original"
    override val previewEdited = "Edited"
    override val compareOriginalDesc = "Compare original"
    override val startLabel = "Start"
    override val endLabel = "End"
    override val clipLengthLabel = "Clip Length"
    override val dragHandlesHint = "Drag handles to trim clip"
    override fun fullDurationLabel(time: String) = "Full: $time"
    override val resetTrim = "Reset Trim"
    override val brightnessLabel = "Brightness"
    override val contrastLabel = "Contrast"
    override val tintLabel = "Tint"
    override val saturationLabel = "Saturation"
    override val hintDarker = "Darker"
    override val hintBrighter = "Brighter"
    override val hintSofter = "Softer"
    override val hintPunchier = "Punchier"
    override val hintGreen = "Green"
    override val hintMagenta = "Magenta"
    override val hintBW = "B&W"
    override val hintVivid = "Vivid"
    override val resetAdjustments = "Reset Adjustments"
    override val doubleTapResetHint = "Double-tap any adjustment label to reset it to 0."
    override val noJoinYetTitle = "No join yet"
    override val noJoinYetSubtitle =
        "Add another video to choose a transition (Cut, Cross Dissolve, Fade, Wipe) between clips."
    override fun transitionToVideo(nextIndex1: Int) = "Transition to Video $nextIndex1"
    override fun transitionFromVideo(prevIndex1: Int) = "Transition from Video $prevIndex1"
    override fun joinPairTitle(fromIndex1: Int, toIndex1: Int) = "Join #$fromIndex1 → #$toIndex1"
    override val transitionDurationLabel = "Duration"
    override fun transitionLabel(type: TransitionType) = type.label
    override fun transitionShortLabel(type: TransitionType) = type.shortLabel
}

object ChineseStrings : AppStrings {
    override val language = AppLanguage.ZH

    override val startOver = "重新开始"
    override val framePillDefault = "画面"
    override val changeFrameSize = "更改画面尺寸"
    override val cancel = "取消"
    override val close = "关闭"
    override val done = "完成"
    override val ok = "确定"
    override val notice = "提示"
    override val noAudio = "无音频"
    override fun frameSummary(width: Int, height: Int, fps: Int, audioSummary: String) =
        "画面: ${width}×$height · $fps fps · $audioSummary"

    override fun targetAudioSummary(hasAudio: Boolean, sampleRate: Int, channelCount: Int): String {
        if (!hasAudio) return noAudio
        val kHz = if (sampleRate % 1000 == 0) {
            "${sampleRate / 1000} kHz"
        } else {
            String.format(Locale.US, "%.1f kHz", sampleRate / 1000.0)
        }
        val ch = when (channelCount) {
            1 -> "单声道"
            2 -> "立体声"
            else -> "${channelCount}声道"
        }
        return "AAC $kHz $ch"
    }

    override val loadingVideo = "正在加载视频…"
    override fun loadingVideos(count: Int) = "正在加载 $count 个视频…"
    override fun loadingProgress(index: Int, total: Int) = "正在加载 $index / $total…"
    override val startingExport = "正在开始导出…"
    override val preparingClips = "正在准备片段…"
    override val initializingEncoder = "正在初始化编码器…"
    override val finalizingMp4 = "正在封装 MP4…"
    override val recodingAndJoining = "正在转码并合并…"
    override val loadAtLeastOne = "请先加载至少一个视频。"

    override val loadFirstTitle = "加载第一个视频"
    override val loadFirstSubtitle =
        "在下方选择输出画面（或自动匹配第一个视频）。可缩放、平移、编辑并合并为紧凑的 MP4。"
    override val outputFrame = "输出画面"
    override val loadFirstButton = "加载第一个视频"
    override val supportedFormatsHint = "支持 MP4、WebM、MKV · H.264、H.265、VP9、AV1、Opus、AAC"

    override val outputFrameSizeTitle = "输出画面尺寸"
    override val matchVideo1 = "匹配视频 1"
    override fun frameOptionLabel(option: FrameOption) =
        if (option == FrameOption.FIRST_VIDEO) "第一个视频" else option.label

    override val video1Reference = "视频 1（画面基准）"
    override fun videoIndexOf(index1: Int, total: Int) = "视频 $index1 / $total"
    override val tagTrimmed = "已裁剪"
    override val tagAdjusted = "已调色"
    override val moveEarlier = "前移"
    override val moveLater = "后移"
    override val removeVideo = "移除视频"
    override val scaleLabel = "缩放"
    override fun scalePanSummary(scalePct: Int, panXPct: Int, panYPct: Int) =
        "$scalePct%   ·   平移 ($panXPct%, $panYPct%)"
    override val fit = "适应"
    override val fill = "填充"
    override val center = "居中"
    override val reset = "重置"
    override val appendVideo = "追加视频"
    override val editClip = "编辑片段"
    override fun exportVideosButton(count: Int) =
        if (count <= 1) "导出视频" else "合并导出 $count 个视频"
    override val frameGestureHint = "双指缩放 · 拖动平移 · 双击重置"
    override val chipRefLabel = "#1 基准"
    override val joinTransitionDesc = "片段转场"

    override val fileNameLabel = "文件名"
    override val audioVolumeLabel = "音频音量"
    override val sizeAndQualityLabel = "大小与画质"
    override val codecLabel = "视频编码"
    override val h264OptionLabel = "H.264（通用）"
    override val h265OptionLabel = "H.265（更小）"
    override fun savesToPath(fileName: String) = "保存至 Movies/joinVID/$fileName"
    override val exportMp4Button = "导出 MP4"
    override fun audioLevelLabel(mode: AudioLevelMode) = when (mode) {
        AudioLevelMode.AUTO_EVEN -> "自动均衡"
        AudioLevelMode.MATCH_FIRST -> "匹配 #1"
        AudioLevelMode.ORIGINAL -> "原始"
    }

    override fun audioLevelDescription(mode: AudioLevelMode) = when (mode) {
        AudioLevelMode.AUTO_EVEN -> "将所有片段均衡至 -16 dBFS（适合 YouTube）并限制峰值"
        AudioLevelMode.MATCH_FIRST -> "调整其他片段音量以匹配视频 1 的响度"
        AudioLevelMode.ORIGINAL -> "保持每个片段的原始音量不变"
    }

    override fun presetLabel(preset: QualityPreset) = when (preset) {
        QualityPreset.COMPACT -> "紧凑"
        QualityPreset.YOUTUBE_STANDARD -> "标准"
        QualityPreset.HIGH_QUALITY -> "高画质"
    }

    override val preparingFallback = "准备中…"
    override fun elapsedLabel(time: String) = "已用时间: $time"
    override fun etaLabel(time: String) = "预计剩余: $time"
    override val calculatingEta = "正在估算时间…"
    override val exportComplete = "导出完成"
    override val sizeLabel = "文件大小"
    override val durationLabel = "视频时长"
    override val formatLabel = "视频格式"
    override val audioLabel = "音频"
    override val aacMatched = "AAC 已匹配"
    override val noneLabel = "无"
    override fun smallerPercent(pct: Int) = "（减少 $pct%）"
    override val playButton = "播放"
    override val shareButton = "分享"
    override val saveCopyButton = "另存为…"
    override val shareMp4Title = "分享 MP4"
    override val storagePermissionNeeded = "在 Android 9 及以下版本保存 MP4 需要存储权限。"
    override val copySavedOk = "副本保存成功。"
    override val copySavedFail = "保存副本失败。"

    override fun editVideoTitle(index1: Int) = "编辑视频 $index1"
    override val tabTrim = "裁剪"
    override val tabAdjust = "调色"
    override val tabTransition = "转场"
    override val previewStart = "起点"
    override val previewEnd = "终点"
    override val previewOriginal = "原图"
    override val previewEdited = "已调"
    override val compareOriginalDesc = "对比原图"
    override val startLabel = "起点"
    override val endLabel = "终点"
    override val clipLengthLabel = "片段时长"
    override val dragHandlesHint = "拖动两侧滑块裁剪片段"
    override fun fullDurationLabel(time: String) = "原长: $time"
    override val resetTrim = "重置裁剪"
    override val brightnessLabel = "亮度"
    override val contrastLabel = "对比度"
    override val tintLabel = "色调"
    override val saturationLabel = "饱和度"
    override val hintDarker = "更暗"
    override val hintBrighter = "更亮"
    override val hintSofter = "柔和"
    override val hintPunchier = "锐利"
    override val hintGreen = "偏绿"
    override val hintMagenta = "偏品红"
    override val hintBW = "黑白"
    override val hintVivid = "鲜艳"
    override val resetAdjustments = "重置调色"
    override val doubleTapResetHint = "双击任意调节项标题可重置为 0。"
    override val noJoinYetTitle = "暂无衔接"
    override val noJoinYetSubtitle = "追加更多视频后，即可在片段之间设置转场（硬切、叠化、淡入淡出、擦除）。"
    override fun transitionToVideo(nextIndex1: Int) = "到视频 $nextIndex1 的转场"
    override fun transitionFromVideo(prevIndex1: Int) = "来自视频 $prevIndex1 的转场"
    override fun joinPairTitle(fromIndex1: Int, toIndex1: Int) = "衔接 #$fromIndex1 → #$toIndex1"
    override val transitionDurationLabel = "转场时长"
    override fun transitionLabel(type: TransitionType) = when (type) {
        TransitionType.CUT -> "硬切"
        TransitionType.CROSS_DISSOLVE -> "叠化"
        TransitionType.FADE_BLACK -> "淡入淡出"
        TransitionType.FADE_WHITE -> "淡白"
        TransitionType.WIPE_LEFT -> "向左擦除"
        TransitionType.WIPE_RIGHT -> "向右擦除"
        TransitionType.WIPE_UP -> "向上擦除"
        TransitionType.WIPE_DOWN -> "向下擦除"
    }

    override fun transitionShortLabel(type: TransitionType) = when (type) {
        TransitionType.CUT -> "硬切"
        TransitionType.CROSS_DISSOLVE -> "叠化"
        TransitionType.FADE_BLACK -> "淡黑"
        TransitionType.FADE_WHITE -> "淡白"
        TransitionType.WIPE_LEFT -> "擦除←"
        TransitionType.WIPE_RIGHT -> "擦除→"
        TransitionType.WIPE_UP -> "擦除↑"
        TransitionType.WIPE_DOWN -> "擦除↓"
    }
}

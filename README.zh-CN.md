# joinVID

[English](README.md) | 简体中文

一款简洁、注重隐私、完全离线的 Android 视频拼接与编辑应用，支持画面缩放构图、剪辑裁剪、色彩调节、转场效果与音量均衡，并将多段视频合并导出为紧凑、适合上传 YouTube 的 MP4 文件。

[![Release](https://img.shields.io/github/v/release/dongyingwu/joinVID)](https://github.com/dongyingwu/joinVID/releases)
[![Android](https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-34D399?logo=android&logoColor=white)](https://github.com/dongyingwu/joinVID/releases)
[![License: GPL-3.0-or-later](https://img.shields.io/badge/License-GPL--3.0--or--later-blue.svg)](LICENSE)

## 界面预览

| 主编辑界面（深色） | 主编辑界面（浅色） | 编辑片段（裁剪 / 调色 / 转场） | 导出选项 |
| :---: | :---: | :---: | :---: |
| ![joinVID 主编辑界面深色](docs/screenshots/editor.jpg) | ![joinVID 主编辑界面浅色](docs/screenshots/editor-light.jpg) | ![joinVID 编辑片段](docs/screenshots/edit-clip.jpg) | ![joinVID 导出选项](docs/screenshots/export-dialog.jpg) |

*以上为匹配 SeeTone 深色与浅色主题的界面预览图。应用顶栏内置一键 **深色 / 浅色** 主题切换与 **English / 中文** 语言切换。*

## 核心功能

- **灵活的输出画幅：** 自动匹配 **视频 #1**，或固定选择 `720×720`、`1080×1080`、`720×1280`、`1280×720`、`1080×1920`、`1920×1080`。
- **交互式缩放与平移：** 双指缩放、拖动构图、双击重置，也可通过滑块及 **适应 / 填充 / 居中 / 重置** 快捷按钮精调。
- **单片段编辑：**
  - **裁剪（Trim）：** 拖动胶片条手柄，或按 `±0.1s / ±0.5s` 精确微调起止时间。
  - **调色（Adjust）：** 实时预览 **亮度、对比度、色调（绿 ↔ 品红）、饱和度**，支持原图 / 调整后对比。
  - **转场（Transitions）：** 支持 **硬切（Cut）**、**叠化（Cross Dissolve）**、**淡入淡出（Fade / Fade White）** 以及 **左 / 右 / 上 / 下擦除（Wipe）**（`0.3s–1.2s`）。
- **音频匹配与音量均衡：** 提供 **自动均衡（Auto Even，目标 `-16 dBFS` 带软限幅）**、**匹配 #1（Match #1）** 与 **保留原声（Original）** 三种模式，自动完成重采样、声道混合、静音片段补轨或跟随无音轨的视频 #1 去除音频。
- **广泛格式支持：** 支持 **MP4、WebM、MKV、MOV** 等容器，以及 **H.264、H.265/HEVC、VP9、VP8、AV1、AAC、Opus、Vorbis、FLAC、MP3、AC-3/E-AC-3** 等编码。
- **紧凑快速启动 MP4 导出：** 可选 **Compact**、**YouTube** 或 **High** 画质预设，以及 **H.264** 或 **H.265** 编码器，导出保存至 `Movies/joinVID/`。
- **100% 离线运行：** 全部处理均通过 AndroidX Media3 在本机完成——无需账号、不上传云端、无广告。

## 下载

前往 [**GitHub Releases**](https://github.com/dongyingwu/joinVID/releases) 获取最新签名安装包：

- `joinVID-v1.0.0-release.apk` — Android 直接安装
- `joinVID-v1.0.0-release.aab` — Google Play App Bundle
- `SHA256SUMS.txt` — SHA-256 校验值

## 使用流程

1. **导入第一段视频** 并选择输出画幅（默认匹配视频 #1）。
2. **缩放与拖动** 每个片段，使用手势或快捷按钮调整构图。
3. **继续追加视频**，在顶部片段栏排序或移除片段。
4. 点击 **编辑片段** 进行裁剪、调色或设置转场（也可直接点击片段之间的转场图标）。
5. 点击 **导出**，设置文件名、音频音量模式、画质预设与编码格式。

## 技术说明

- **预览与导出完全一致：** Compose 预览与 Media3 OpenGL 导出在 NDC 空间共享同一套归一化 `(scale, panX, panY)` 变换（`Presentation(LAYOUT_SCALE_TO_FIT)` + `MatrixTransformation`）。
- **容错解码管线：** 遇到解码异常时自动在关键帧对齐 seek、放宽元数据校验的硬解模式（兼容声明过高的 H.264 profile/level 标签，如 `avc1.640033`）以及软解回退之间重试。
- **音频处理管线：** `ChannelMixingAudioProcessor` + `SonicAudioProcessor` + 带软限幅的 `GainAudioProcessor` + 淡入淡出包络。
- **紧凑快速启动输出：** `InAppMp4Muxer`（启用 `setAttemptStreamableOutputEnabled(true)`）及 HDR → SDR OpenGL 色调映射。

## 从源码构建

需要 JDK 17+ 与 Android SDK（`compileSdk 37.2`、`targetSdk 36`、`minSdk 24`）。

```powershell
.\gradlew.bat assembleDebug
```

调试版 APK 生成于 `app/build/outputs/apk/debug/app-debug.apk`。

## 开源许可与名称政策

**joinVID** 源码基于 **GNU General Public License v3.0 or later (`GPL-3.0-or-later`)** 开源（详见 [LICENSE](LICENSE)）。任何修改或衍生版本也必须基于 GPLv3 开源。

- **无担保 / 免责：** 本软件按 **“原样”** 提供，不附带任何明示或暗示的担保（详见 GPLv3 第 15、16 条）。
- **名称与品牌政策：** 依据 **GPLv3 第 7(e) 条**，本许可**不**授予商标或品牌使用权。任何分支或修改分发版本必须使用不同的应用名称、图标/Logo 以及 Android `applicationId`（详见 [TRADEMARK.md](TRADEMARK.md) 与 [NOTICE](NOTICE)）。

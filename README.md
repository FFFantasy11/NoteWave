# NoteWave 声记

本地优先的 Android 课堂录音、离线中文转写、重点提取与个人笔记应用。

- **应用名**：NoteWave 声记
- **版本**：1.0.0（versionCode 2）
- **平台**：Android（minSdk 26 / targetSdk 37，arm64-v8a）
- **核心特性**：录音与后台/锁屏录制、whisper.cpp 本机离线中文转写、Media3 音频播放、规则重点提取、个人笔记、全文搜索、TXT 导出、模型与存储管理。**音频、文字稿和笔记只保存在本机，不上传云端。**

## 功能概览

- **录音**：16 kHz PCM16 WAV；开始 / 暂停 / 继续 / 标记 / 结束；麦克风前台服务支持切后台与锁屏录音；默认保留原始录音。
- **离线转写**：基于 whisper.cpp 1.9.6（NDK/JNI），支持 tiny / base 多语言模型；30 秒静音切块流式处理；真实进度、取消、断点续转、失败重试；转写完成后自动提取重点候选。
- **音频播放**：AndroidX Media3 ExoPlayer；播放 / 暂停、±15 秒快进快退、拖动进度条、倍速、时间显示；支持从文字稿/重点时间戳定位并播放。
- **文字稿**：完整分段与起止时间戳；编辑保存；文字搜索；点击段落定位录音。
- **重点提取（本地规则）**：强调词、定义/概念、考试提示、公式/知识点、高频术语、总结/结论、录音手动标记；内容均摘自原文，保留原始时间戳；用户修改/删除/新增不会被自动提取覆盖。
- **个人笔记**：按课堂归档的多条笔记，新增 / 修改 / 删除，长期保存。
- **搜索**：课程名称、课堂标题、文字稿内容、重点内容、个人笔记。
- **导出**：TXT（课程名称、课堂标题、录音时间、文字稿、自动重点、个人笔记），通过 Android 系统文件选择器保存。
- **音频与存储管理**：查看音频大小/时长、单独删除录音（两步确认，保留文字稿/重点/笔记）、查看模型占用空间。
- **设置**：模型管理、音频保存设置、存储空间管理、隐私说明、关于 NoteWave。

## 界面截图

| 首页 | 播放器 | 自动重点 | 个人笔记 |
|---|---|---|---|
| ![](docs/screenshots/s9_release_home.png) | ![](docs/screenshots/s9_release_player.png) | ![](docs/screenshots/s7_tab_auto.png) | ![](docs/screenshots/s9_release_notes.png) |

| 模型管理 | 搜索 | 音频管理 | 设置 |
|---|---|---|---|
| ![](docs/screenshots/s9_release_models.png) | ![](docs/screenshots/s9_release_search.png) | ![](docs/screenshots/s9_release_audio.png) | ![](docs/screenshots/s9_release_settings.png) |

更多截图见 `docs/screenshots/`。

## 技术栈

- Kotlin + Jetpack Compose + Material 3
- Room（本地数据库，当前 schema v5，含 v1→v5 迁移）
- Media3 ExoPlayer 1.8.0
- whisper.cpp 1.9.6（C/C++17，NDK 30.0.16248370，CMake 4.1.2，arm64-v8a，GGML CPU 后端）
- Coroutines / Flow / ViewModel / Navigation Compose

## 项目结构

```
NoteWave/
├── app/
│   ├── src/main/java/com/notewave/app/   # 应用源码
│   │   ├── audio/                        # AudioRecord、WavFileWriter、RecordingSession、前台服务
│   │   ├── data/                         # Room 实体 / DAO / 迁移 / Repository
│   │   ├── extraction/                   # 本地规则重点提取器
│   │   ├── transcription/                # 模型管理、WAV 分块、转写调度、JNI 桥
│   │   ├── ui/                           # Compose 页面与 ViewModel
│   │   ├── debug/                        # 仅 Debug 构建可用的验收指令
│   │   └── settings/                     # 音频保存设置
│   ├── src/main/cpp/                     # whisper_jni.c 与 CMakeLists.txt
│   ├── src/test/                         # 重点提取规则单元测试
│   └── schemas/                          # Room schema 历史（v1–v5）
├── third_party/whisper.cpp/              # 内置 whisper.cpp 1.9.6 源码（MIT）
├── docs/
│   ├── 阶段9-测试报告与发布说明.md       # 测试报告、构建/安装说明、已知问题、优化建议
│   ├── archive/                          # 早期阶段验证文档
│   └── screenshots/                      # 真机运行截图
├── gradle/ gradlew gradlew.bat           # Gradle Wrapper
├── build.gradle.kts settings.gradle.kts
└── README.md
```

> `third_party/whisper.cpp` 与上游 `ggerganov/whisper.cpp` v1.9.6 保持一致，仅存放构建所需源码（LICENSE/CMakeLists/include/src/ggml）。音频模型文件（`ggml-tiny.bin` / `ggml-base.bin`，约 74 MB / 141 MB）**不随仓库分发**，请在应用内模型管理下载。

## 构建

### 环境

- JDK 17
- Android SDK：compileSdk 37 / targetSdk 37（build-tools 36.0.0）
- Android NDK：`30.0.16248370`
- CMake：`4.1.2`

`local.properties` 中的 Android SDK 路径由 Android Studio 或本机环境生成，不纳入版本控制。

### 命令（Windows）

```bat
set JAVA_HOME=<你的 JDK 17 路径>
set ANDROID_HOME=<你的 Android SDK 路径>
gradlew.bat :app:assembleDebug
gradlew.bat :app:testDebugUnitTest
gradlew.bat :app:lintRelease
gradlew.bat :app:assembleRelease
```

- Debug APK：`app/build/outputs/apk/debug/app-debug.apk`
- Release APK：`app/build/outputs/apk/release/app-release.apk`

CMake 会优先使用 `third_party/whisper.cpp`，也兼容本地开发时与工程同级的 `whisper.cpp` 目录。

### Release 签名说明

当前仓库的 release 构建默认使用 Android debug keystore 签名（`app/build.gradle.kts` 中 `signingConfigs.getByName("debug")`），便于覆盖安装已有开发版本并保留本机数据。**公开分发前请替换为自有生产 keystore**，步骤见 `docs/阶段9-测试报告与发布说明.md`。

## 安装与使用

1. 将 Release APK 安装到 Android 手机（或 `adb install -r app-release.apk`）。
2. 首次使用授予麦克风与通知权限（Android 13+）；MIUI 如需后台长时间录音，请允许自启动/后台运行。
3. 进入「设置 → 模型管理」下载本地模型（tiny 约 74 MB / base 约 141 MB；推荐 base）；转写全程离线进行。
4. 在课程中开始录音，结束后进入课堂详情进行转写、查看/编辑文字稿、管理自动重点与个人笔记、播放定位与导出 TXT。

## 测试与文档

- [阶段 9 测试报告与发布说明（含构建说明、测试结果、已知问题、优化建议）](docs/阶段9-测试报告与发布说明.md)
- 单元测试：`app/src/test/java/com/notewave/app/extraction/KeyPointExtractorTest.kt`（3 项通过）
- 真机测试设备：Redmi K80 Pro；主要验证记录与性能数据见报告
- 历史文档：[阶段 1 whisper.cpp 验证报告](docs/archive/阶段1-whisper验证报告.md)

## 隐私说明

- 录音由用户主动开始；录音状态在界面与通知中明确显示。
- 音频、文字稿、自动重点、个人笔记仅保存在本机应用私有目录与本地数据库，不上传任何服务器。
- 仅模型下载会通过 HTTPS 访问 `hf-mirror.com` / `huggingface.co` 的 `ggerganov/whisper.cpp` 模型文件，不涉及用户音频或笔记。
- 默认保留原始录音与文字稿；删除录音需二次确认，删除后文字稿、重点与个人笔记继续保留。
- `android:allowBackup="false"`，不参与系统备份。

## 第三方组件与许可

- [whisper.cpp](https://github.com/ggerganov/whisper.cpp) v1.9.6 — MIT License（见 `third_party/whisper.cpp/LICENSE`）
- AndroidX Media3、Jetpack Compose、Room 等遵循各自开源许可。
- 本项目代码未声明单独的开源许可证，如需公开分发请自行补充 LICENSE。

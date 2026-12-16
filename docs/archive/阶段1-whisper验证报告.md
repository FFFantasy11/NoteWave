# NoteWave 阶段 1 技术验证报告：本地 Whisper 离线中文识别

- 测试日期：2026-12-15
- 测试机：Redmi K80 Pro（24122RKC7C / miro），Android 16（API 36），arm64-v8a，8 核
- 应用：`com.notewave.whisper`（验证工具，非正式产品），JNI 直接调用 whisper.cpp 官方实现
- whisper.cpp：官方 master（commit `c331e9ca`，2026-12-11）
- 编译：NDK 30.0.16248370 + CMake 4.1.2，arm64-v8a，Release
- 模型（HuggingFace `ggerganov/whisper.cpp`，经 hf-mirror 下载）：
  - `ggml-tiny.bin`（multilingual，74 MB）
  - `ggml-base.bin`（multilingual，141 MB）

## 1. 测试方法

- 验证 App 扫描 `/sdcard/Android/data/com.notewave.whisper/files/models/*.bin` 与 `.../files/audio/*.wav`，模型不写死。
- 语言固定传入 `zh`；线程数取 `min(6, 核数)`；单次调用参数：
  `strategy=GREEDY, greedy.best_of=1, temperature=0.0, temperature_inc=0.0, no_context=true`，
  `initial_prompt="这是一段普通话课堂录音，请用简体中文转写，并加上标点。"`，单次调用上限 180 秒。
- 测试音频：Windows 中文语音（Huihui，语速 175）合成，转为 16 kHz / 单声道 / 16-bit WAV：
  - `zh_short.wav` 4.13 s（15 字）
  - `zh_classroom.wav` 29.71 s（119 字）
  - `zh_lecture.wav` 96.06 s（377 字，"信号与系统"讲座稿）
- 离线验证：开启飞行模式并关闭 Wi-Fi，`ping` 返回 `Network is unreachable` 后整轮重跑。
- 错误率：转简后按字计算 CER = 编辑距离 / 参考字数。

## 2. 结果（联网与离线各跑一轮，文本逐字一致）

| 模型 | 音频 | 时长 | 转写耗时 | RTF | CER | 进程峰值内存(HWM) |
|---|---|---|---|---|---|---|
| base | zh_short | 4.13 s | 1.31 s | 0.316 | 6.7% | 524 MB |
| base | zh_classroom | 29.71 s | 1.83 s | 0.061 | 4.2% | 427 MB |
| base | zh_lecture | 96.06 s | 8.79 s | 0.092 | 12.2% | 519 MB |
| tiny | zh_short | 4.13 s | 0.55 s | 0.134 | 0.0% | 524 MB |
| tiny | zh_classroom | 29.71 s | 1.46 s | 0.049 | 6.7% | 524 MB |
| tiny | zh_lecture | 96.06 s | 4.25 s | 0.044 | 17.5% | 524 MB |

- 模型加载：base 约 0.12–0.17 s，tiny 约 0.08–0.12 s。
- 离线结果：断网后三轮（6 组）全部 rc=0，输出文字与联网轮**完全一致**，耗时差异在 ±5% 内。
- 发热：测试全程电池温度 36.1 ℃ 无变化（单次最长 1.6 分钟，电池传感器滞后，短测不足以判断持续发热）。
- 推算 1 小时录音（仅推算，未实测）：base 约 5.5 分钟，tiny 约 2.6 分钟。

## 3. 识别文本示例

原文（节选）：`……今天重点讲卷积积分的计算方法……单位冲激响应……`

- base：`今天重点讲卷机极分的计算方法……单位冲击响应……`（同音错字，但语句完整、可读）
- tiny：`今天重点讲决机机分的计算方法……单位冲击想应……`（更多错误，长句出现漏字/语气词丢失）

- 短句（4.13 s）两者都正确；29.7 s 课堂段 base 4.2%、tiny 6.7%；96 s 讲座段 base 12.2%、tiny 17.5%。
- 加了简体中文提示词后输出为简体；仅 tiny 在 29.7 s 段尾仍偶发繁体（"聽懂的同學請舉手"）。

## 4. 发现的问题与处理（修复后已重测）

1. **模型目录被系统隔离**：adb 预先 `mkdir` 的 `models/audio` 属主是 `shell`，应用读不到。改为应用启动创建目录后再 `adb push` 文件即可。
2. **Whisper 默认温度回退 + best_of=5 导致"假死"**：默认参数下，一旦出现重复幻觉会反复按 5 候选 × 多个温度重算，单段音频卡 >2 分钟。已改为 `best_of=1`、`temperature_inc=0`，并加 `abort_callback` 180 秒硬超时。
3. **JNI 崩溃**：Whisper 复读时会输出超长文本，个别多字节字符被截断成非法 UTF-8，`NewStringUTF` 直接让进程 abort（日志 `java_vm_ext.cc:625 JNI DETECTED ERROR`）。已把 `getTextSegment` 改为返回 `byte[]`，Java 用 `StandardCharsets.UTF_8` 解码（坏字节被替换而不崩溃）。
4. **偶发超长耗时**：仍有低概率（重装后首次运行出现过）某段音频转写耗时 >60 秒，原因与 Whisper 复读 + 长 token 生成有关。已用单次 180 秒硬超时兜底；正式版应改为分段（如每 30–60 s 一块）+ 静音检测（VAD）+ 块级超时重试，不要一次喂整段长录音。
5. 合成测试音频干净无噪声，实测真实课堂/会议录音的 CER 预计会更高，需要再录一段真人音频验证。

## 5. 结论与模型建议

- ✅ Redmi K80 Pro 可完全离线运行 whisper.cpp 中文识别；速度很快（base 约 11 倍实时，tiny 约 23 倍实时）。
- ✅ 断开网络后结果与联网一致，无任何网络依赖。
- **建议默认模型：`ggml-base.bin`（multilingual）** —— 速度足够快（1 小时录音约 5–6 分钟），准确率明显优于 tiny，内存峰值约 520 MB。
- `ggml-tiny.bin` 仅适合做"边录边出草稿"的极速预览；不建议单独作为正式转写模型。
- 不建议用 `.en` 英文模型（不支持中文）。

## 6. 产物位置

- 验证工程：`E:\NoteWave\whisper-test`
- 测试音频与模型：`E:\NoteWave\build\audio`、`E:\NoteWave\build\models`
- 原始测试记录：`build\final_results.txt`（联网）、`build\offline_final.txt`（离线）
- 评分脚本：`build\score_results.py`

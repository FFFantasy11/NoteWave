// NoteWave whisper.cpp JNI bridge（阶段 6）
// 复用阶段 1 验证通过的 whisper_jni.c（官方 whisper.cpp Android 示例改造版）：
//   - 包名/符号改为 com.notewave.app.transcription.WhisperBridge
//   - 单次调用改为按块转写 transcribeChunk（由 Kotlin 侧做 30 秒左右的分段与进度/结果持久化）
//   - 增加跨线程取消标志 requestCancel/clearCancel 与块级超时，返回码：
//       0 成功 / -1 失败 / -2 参数错误 / -3 已取消 / -4 超时
//   - 文本段以 byte[] 返回，避免非法 UTF-8 导致 NewStringUTF 崩溃（阶段 1 发现的问题）
#include <jni.h>
#include <android/log.h>
#include <stdatomic.h>
#include <string.h>
#include <stdlib.h>
#include <time.h>
#include "whisper.h"

#define TAG "NoteWaveJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

static atomic_bool g_cancel_requested = false;
static atomic_bool g_timeout_hit = false;
static atomic_llong g_deadline_ms = 0;

static int64_t now_ms(void) {
    struct timespec ts;
    clock_gettime(CLOCK_MONOTONIC, &ts);
    return (int64_t) ts.tv_sec * 1000 + ts.tv_nsec / 1000000;
}

static bool abort_callback(void *user_data) {
    (void) user_data;
    if (atomic_load(&g_cancel_requested)) {
        return true;
    }
    int64_t deadline = atomic_load(&g_deadline_ms);
    if (deadline > 0 && now_ms() >= deadline) {
        atomic_store(&g_timeout_hit, true);
        return true;
    }
    return false;
}

JNIEXPORT jlong JNICALL
Java_com_notewave_app_transcription_WhisperBridge_initContext(JNIEnv *env, jobject thiz, jstring model_path_str) {
    (void) thiz;
    if (model_path_str == NULL) return 0;
    const char *model_path_chars = (*env)->GetStringUTFChars(env, model_path_str, NULL);
    if (model_path_chars == NULL) return 0;
    LOGI("initContext: loading local whisper model");
    struct whisper_context *context = whisper_init_from_file_with_params(
            model_path_chars, whisper_context_default_params());
    (*env)->ReleaseStringUTFChars(env, model_path_str, model_path_chars);
    if (context == NULL) {
        LOGE("initContext: failed to load model");
        return 0;
    }
    return (jlong) (intptr_t) context;
}

JNIEXPORT void JNICALL
Java_com_notewave_app_transcription_WhisperBridge_freeContext(JNIEnv *env, jobject thiz, jlong context_ptr) {
    (void) env;
    (void) thiz;
    struct whisper_context *context = (struct whisper_context *) (intptr_t) context_ptr;
    if (context != NULL) {
        whisper_free(context);
    }
}

JNIEXPORT jint JNICALL
Java_com_notewave_app_transcription_WhisperBridge_transcribeChunk(
        JNIEnv *env, jobject thiz, jlong context_ptr, jint num_threads, jfloatArray audio_data,
        jstring language_str, jlong timeout_ms) {
    (void) thiz;
    if (context_ptr == 0 || audio_data == NULL || language_str == NULL) return -2;

    struct whisper_context *context = (struct whisper_context *) (intptr_t) context_ptr;
    jfloat *audio_data_arr = (*env)->GetFloatArrayElements(env, audio_data, NULL);
    if (audio_data_arr == NULL) return -2;
    const jsize audio_data_length = (*env)->GetArrayLength(env, audio_data);
    if (audio_data_length <= 0) {
        (*env)->ReleaseFloatArrayElements(env, audio_data, audio_data_arr, JNI_ABORT);
        return -2;
    }

    const char *language = (*env)->GetStringUTFChars(env, language_str, NULL);
    if (language == NULL) {
        (*env)->ReleaseFloatArrayElements(env, audio_data, audio_data_arr, JNI_ABORT);
        return -2;
    }

    struct whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.print_realtime = false;
    params.print_progress = false;
    params.print_timestamps = false;
    params.print_special = false;
    params.translate = false;
    params.language = language;          // "zh" for Chinese; passed from Kotlin
    params.n_threads = num_threads > 0 ? num_threads : 4;
    params.offset_ms = 0;
    params.duration_ms = 0;
    params.no_context = true;
    params.single_segment = false;

    // 阶段 9 修复：限制单段最多生成的 token 数，避免噪声/复读音频在 max_tokens=0（无限制）时
    // 长时间甚至无界解码（实测 30 秒音频可卡住超过 100 秒）。160 对 30 秒中文语音足够。
    params.max_tokens = 160;
    // 阶段 1 验证过的参数：单候选贪心、关闭温度回退（避免复读时长时间卡死），
    // 简体中文提示词减少繁体输出。
    params.greedy.best_of = 1;
    params.temperature = 0.0f;
    params.temperature_inc = 0.0f;
    params.initial_prompt = "这是一段普通话课堂录音，请用简体中文转写，并加上标点。";

    int64_t deadline = now_ms() + (timeout_ms > 0 ? (int64_t) timeout_ms : 180000);
    atomic_store(&g_timeout_hit, false);
    atomic_store(&g_deadline_ms, deadline);
    params.abort_callback = abort_callback;
    params.abort_callback_user_data = NULL;

    whisper_reset_timings(context);

    LOGI("transcribeChunk: start, language=%s threads=%d samples=%d (%.2fs)",
         language, (int) params.n_threads, (int) audio_data_length, (double) audio_data_length / 16000.0);

    int ret = whisper_full(context, params, audio_data_arr, audio_data_length);
    bool cancelled = atomic_load(&g_cancel_requested);
    bool timed_out = atomic_load(&g_timeout_hit);
    atomic_store(&g_deadline_ms, 0);
    LOGI("transcribeChunk: done rc=%d cancelled=%d timedOut=%d segments=%d",
         ret, cancelled ? 1 : 0, timed_out ? 1 : 0, whisper_full_n_segments(context));

    (*env)->ReleaseStringUTFChars(env, language_str, language);
    (*env)->ReleaseFloatArrayElements(env, audio_data, audio_data_arr, JNI_ABORT);

    if (cancelled) return -3;
    if (ret != 0 && timed_out) return -4;
    return ret == 0 ? 0 : -1;
}

JNIEXPORT void JNICALL
Java_com_notewave_app_transcription_WhisperBridge_requestCancel(JNIEnv *env, jobject thiz) {
    (void) env;
    (void) thiz;
    atomic_store(&g_cancel_requested, true);
}

JNIEXPORT void JNICALL
Java_com_notewave_app_transcription_WhisperBridge_clearCancel(JNIEnv *env, jobject thiz) {
    (void) env;
    (void) thiz;
    atomic_store(&g_cancel_requested, false);
    atomic_store(&g_timeout_hit, false);
    atomic_store(&g_deadline_ms, 0);
}

JNIEXPORT jint JNICALL
Java_com_notewave_app_transcription_WhisperBridge_getSegmentCount(JNIEnv *env, jobject thiz, jlong context_ptr) {
    (void) env;
    (void) thiz;
    struct whisper_context *context = (struct whisper_context *) (intptr_t) context_ptr;
    if (context == NULL) return 0;
    return whisper_full_n_segments(context);
}

// 返回原始 UTF-8 字节，Java 侧用 UTF-8 解码并替换非法字节，避免进程崩溃。
JNIEXPORT jbyteArray JNICALL
Java_com_notewave_app_transcription_WhisperBridge_getTextSegment(
        JNIEnv *env, jobject thiz, jlong context_ptr, jint index) {
    (void) thiz;
    struct whisper_context *context = (struct whisper_context *) (intptr_t) context_ptr;
    const char *text = NULL;
    if (context != NULL) {
        text = whisper_full_get_segment_text(context, index);
    }
    if (text == NULL) text = "";
    jsize len = (jsize) strlen(text);
    jbyteArray out = (*env)->NewByteArray(env, len);
    if (out != NULL && len > 0) {
        (*env)->SetByteArrayRegion(env, out, 0, len, (const jbyte *) text);
    }
    return out;
}

// 时间单位为 whisper 的 10ms（百分之一秒）
JNIEXPORT jlong JNICALL
Java_com_notewave_app_transcription_WhisperBridge_getSegmentT0(
        JNIEnv *env, jobject thiz, jlong context_ptr, jint index) {
    (void) env;
    (void) thiz;
    struct whisper_context *context = (struct whisper_context *) (intptr_t) context_ptr;
    if (context == NULL) return 0;
    return (jlong) whisper_full_get_segment_t0(context, index);
}

JNIEXPORT jlong JNICALL
Java_com_notewave_app_transcription_WhisperBridge_getSegmentT1(
        JNIEnv *env, jobject thiz, jlong context_ptr, jint index) {
    (void) env;
    (void) thiz;
    struct whisper_context *context = (struct whisper_context *) (intptr_t) context_ptr;
    if (context == NULL) return 0;
    return (jlong) whisper_full_get_segment_t1(context, index);
}

JNIEXPORT jstring JNICALL
Java_com_notewave_app_transcription_WhisperBridge_getSystemInfo(JNIEnv *env, jobject thiz) {
    (void) thiz;
    const char *sysinfo = whisper_print_system_info();
    return (*env)->NewStringUTF(env, sysinfo != NULL ? sysinfo : "");
}

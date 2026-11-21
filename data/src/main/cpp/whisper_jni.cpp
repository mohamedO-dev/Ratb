#include <jni.h>

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <string>
#include <vector>

#include "whisper.h"

namespace {

constexpr float PCM16_SCALE = 1.0f / 32768.0f;
constexpr int DEFAULT_BEAM_SIZE = 5;
constexpr int MIN_BEAM_SIZE = 1;
constexpr int MAX_BEAM_SIZE = 8;

whisper_context *contextFrom(jlong pointer) {
    return reinterpret_cast<whisper_context *>(pointer);
}

}  // namespace

extern "C" JNIEXPORT jlong JNICALL
Java_com_sabbeh_data_asr_whisper_WhisperNative_initContext(
        JNIEnv *env,
        jobject /* thiz */,
        jstring model_path,
        jint threads) {
    if (model_path == nullptr) {
        return 0;
    }

    const char *path = env->GetStringUTFChars(model_path, nullptr);
    if (path == nullptr) {
        return 0;
    }

    whisper_context_params context_params = whisper_context_default_params();
    context_params.use_gpu = false;

    whisper_context *context = whisper_init_from_file_with_params(path, context_params);
    env->ReleaseStringUTFChars(model_path, path);

    if (context == nullptr) {
        return 0;
    }

    // The decode thread count is passed to whisper_full on every utterance.
    // Keeping the context free of per-session state lets the idle cache share
    // it safely between sessions.
    (void) threads;

    return reinterpret_cast<jlong>(context);
}

extern "C" JNIEXPORT void JNICALL
Java_com_sabbeh_data_asr_whisper_WhisperNative_freeContext(
        JNIEnv * /* env */,
        jobject /* thiz */,
        jlong pointer) {
    if (pointer == 0) {
        return;
    }
    whisper_free(contextFrom(pointer));
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_sabbeh_data_asr_whisper_WhisperNative_transcribe(
        JNIEnv *env,
        jobject /* thiz */,
        jlong pointer,
        jshortArray pcm,
        jstring language,
        jint beam_size,
        jint threads) {
    whisper_context *context = contextFrom(pointer);
    if (context == nullptr || pcm == nullptr) {
        return nullptr;
    }

    const jsize sample_count = env->GetArrayLength(pcm);
    if (sample_count <= 0) {
        return nullptr;
    }

    jshort *pcm_samples = env->GetShortArrayElements(pcm, nullptr);
    if (pcm_samples == nullptr) {
        return nullptr;
    }

    std::vector<float> samples(static_cast<size_t>(sample_count));
    for (jsize index = 0; index < sample_count; ++index) {
        samples[static_cast<size_t>(index)] =
                static_cast<float>(pcm_samples[index]) * PCM16_SCALE;
    }
    env->ReleaseShortArrayElements(pcm, pcm_samples, JNI_ABORT);

    std::string language_value = "ar";
    if (language != nullptr) {
        const char *language_chars = env->GetStringUTFChars(language, nullptr);
        if (language_chars != nullptr) {
            language_value = language_chars;
            env->ReleaseStringUTFChars(language, language_chars);
        }
    }

    whisper_full_params params =
            whisper_full_default_params(WHISPER_SAMPLING_BEAM_SEARCH);
    params.n_threads = threads > 0 ? threads : 4;
    params.translate = false;
    params.no_context = true;
    params.no_timestamps = true;
    params.single_segment = false;
    params.print_special = false;
    params.print_progress = false;
    params.print_realtime = false;
    params.print_timestamps = false;
    params.suppress_blank = true;
    params.temperature = 0.0f;
    params.language = language_value.c_str();
    params.beam_search.beam_size =
            std::max(MIN_BEAM_SIZE, std::min(MAX_BEAM_SIZE, static_cast<int>(beam_size)));

    if (whisper_full(context, params, samples.data(), sample_count) != 0) {
        return nullptr;
    }

    std::string result;
    const int segment_count = whisper_full_n_segments(context);
    for (int segment = 0; segment < segment_count; ++segment) {
        const char *text = whisper_full_get_segment_text(context, segment);
        if (text == nullptr) {
            continue;
        }
        if (!result.empty()) {
            result += " ";
        }
        result += text;
    }

    return env->NewStringUTF(result.c_str());
}

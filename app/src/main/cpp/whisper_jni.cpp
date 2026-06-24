#include <jni.h>

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstring>
#include <string>
#include <thread>
#include <vector>
#include <atomic>

#include "whisper.h"

namespace {

std::atomic_bool g_cancel_requested(false);

std::string to_string(JNIEnv * env, jstring value) {
    if (value == nullptr) return "";
    const char * chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) return "";
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

void throw_exception(JNIEnv * env, const char * class_name, const std::string & message) {
    jclass clazz = env->FindClass(class_name);
    if (clazz != nullptr) {
        env->ThrowNew(clazz, message.c_str());
    }
}

std::vector<float> decode_pcm16(JNIEnv * env, jbyteArray pcm16, jint sample_rate) {
    const jsize byte_count = env->GetArrayLength(pcm16);
    if (byte_count <= 0 || byte_count % 2 != 0) {
        throw_exception(env, "java/lang/IllegalArgumentException", "PCM audio must contain 16-bit mono samples");
        return {};
    }

    jboolean is_copy = JNI_FALSE;
    jbyte * bytes = env->GetByteArrayElements(pcm16, &is_copy);
    if (bytes == nullptr) {
        throw_exception(env, "java/lang/OutOfMemoryError", "Could not access PCM audio");
        return {};
    }

    const int input_samples = byte_count / 2;
    std::vector<float> input;
    input.reserve(input_samples);
    for (int i = 0; i < input_samples; ++i) {
        const auto lo = static_cast<uint8_t>(bytes[i * 2]);
        const auto hi = static_cast<uint8_t>(bytes[i * 2 + 1]);
        const int16_t sample = static_cast<int16_t>(lo | (hi << 8));
        input.push_back(static_cast<float>(sample) / 32768.0f);
    }
    env->ReleaseByteArrayElements(pcm16, bytes, JNI_ABORT);

    if (sample_rate == 16000) return input;
    if (sample_rate <= 0) {
        throw_exception(env, "java/lang/IllegalArgumentException", "Invalid sample rate");
        return {};
    }

    const int output_samples = std::max(1, static_cast<int>(std::llround(input_samples * 16000.0 / sample_rate)));
    std::vector<float> output;
    output.reserve(output_samples);
    for (int i = 0; i < output_samples; ++i) {
        const double source_index = i * static_cast<double>(sample_rate) / 16000.0;
        const int left = std::clamp(static_cast<int>(std::floor(source_index)), 0, input_samples - 1);
        const int right = std::min(left + 1, input_samples - 1);
        const float fraction = static_cast<float>(source_index - left);
        output.push_back(input[left] + (input[right] - input[left]) * fraction);
    }
    return output;
}

int thread_count() {
    const unsigned int hardware = std::thread::hardware_concurrency();
    if (hardware == 0) return 4;
    return std::clamp(static_cast<int>(hardware / 2), 2, 6);
}

bool should_abort(void *) {
    return g_cancel_requested.load();
}

} // namespace

extern "C" JNIEXPORT void JNICALL
Java_com_apps_unmute_whisper_JniWhisperNative_nativeCancel(JNIEnv *, jobject) {
    g_cancel_requested.store(true);
}

extern "C" JNIEXPORT jstring JNICALL
Java_com_apps_unmute_whisper_JniWhisperNative_nativeTranscribe(
        JNIEnv * env,
        jobject,
        jstring model_path,
        jbyteArray pcm16,
        jint sample_rate,
        jstring language
) {
    const std::string model = to_string(env, model_path);
    const std::string lang = to_string(env, language);
    g_cancel_requested.store(false);
    if (model.empty()) {
        throw_exception(env, "java/lang/IllegalArgumentException", "Model path is empty");
        return nullptr;
    }

    std::vector<float> samples = decode_pcm16(env, pcm16, sample_rate);
    if (env->ExceptionCheck()) return nullptr;
    if (samples.empty()) {
        throw_exception(env, "java/lang/IllegalArgumentException", "Recording was empty");
        return nullptr;
    }

    whisper_context_params context_params = whisper_context_default_params();
    context_params.use_gpu = false;

    whisper_context * context = whisper_init_from_file_with_params(model.c_str(), context_params);
    if (context == nullptr) {
        throw_exception(env, "java/lang/IllegalStateException", "Could not load offline Whisper model");
        return nullptr;
    }

    whisper_full_params params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.n_threads = thread_count();
    params.translate = false;
    params.no_context = true;
    params.no_timestamps = true;
    params.print_special = false;
    params.print_progress = false;
    params.print_realtime = false;
    params.print_timestamps = false;
    params.language = lang.empty() ? "auto" : lang.c_str();
    params.detect_language = lang.empty() || lang == "auto";
    params.abort_callback = should_abort;
    params.abort_callback_user_data = nullptr;

    const int status = whisper_full(context, params, samples.data(), static_cast<int>(samples.size()));
    if (status != 0) {
        whisper_free(context);
        if (g_cancel_requested.load()) {
            throw_exception(env, "java/util/concurrent/CancellationException", "Offline transcription cancelled");
            return nullptr;
        }
        throw_exception(env, "java/lang/IllegalStateException", "Offline Whisper transcription failed");
        return nullptr;
    }

    std::string transcript;
    const int segments = whisper_full_n_segments(context);
    for (int i = 0; i < segments; ++i) {
        const char * text = whisper_full_get_segment_text(context, i);
        if (text != nullptr) transcript += text;
    }
    whisper_free(context);

    return env->NewStringUTF(transcript.c_str());
}

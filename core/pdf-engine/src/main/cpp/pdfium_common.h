#pragma once

#include <jni.h>
#include <android/log.h>
#include <mutex>
#include <string>
#include <vector>

#include "fpdfview.h"
#include "fpdf_doc.h"
#include "fpdf_text.h"
#include "fpdf_annot.h"
#include "fpdf_edit.h"
#include "fpdf_save.h"
#include "fpdf_ppo.h"

#define LOG_TAG "PreviewPdfEngine"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)

struct FdFileAccess {
    FPDF_FILEACCESS access{};
    int fd = -1;
};

struct DocHandle {
    FPDF_DOCUMENT doc = nullptr;
    FdFileAccess* fdAccess = nullptr;
    std::mutex mtx;
};

inline DocHandle* fromPtr(jlong ptr) {
    return reinterpret_cast<DocHandle*>(ptr);
}

inline std::vector<unsigned short> jstringToUtf16(JNIEnv* env, jstring jstr) {
    std::vector<unsigned short> out;
    if (!jstr) {
        out.push_back(0);
        return out;
    }
    jsize len = env->GetStringLength(jstr);
    const jchar* chars = env->GetStringChars(jstr, nullptr);
    out.assign(chars, chars + len);
    out.push_back(0);
    env->ReleaseStringChars(jstr, chars);
    return out;
}

inline jstring utf16ToJstring(JNIEnv* env, const std::vector<unsigned short>& buf) {
    if (buf.empty()) return env->NewStringUTF("");
    size_t len = buf.size();
    while (len > 0 && buf[len - 1] == 0) len--;
    return env->NewString(reinterpret_cast<const jchar*>(buf.data()), static_cast<jsize>(len));
}

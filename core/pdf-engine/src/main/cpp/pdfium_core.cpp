#include "pdfium_common.h"
#include <fpdf_transformpage.h>
#include <android/bitmap.h>
#include <unistd.h>
#include <sys/stat.h>
#include <cstdio>
#include <cstring>
#include <atomic>

namespace {
std::atomic<bool> gInitialized{false};
std::mutex gInitMutex;

int readFromFd(void* param, unsigned long position, unsigned char* pBuf, unsigned long size) {
    auto* fa = static_cast<FdFileAccess*>(param);
    if (!fa || fa->fd < 0) return 0;
    unsigned long total = 0;
    while (total < size) {
        ssize_t n = pread(fa->fd, pBuf + total, size - total, static_cast<off_t>(position + total));
        if (n <= 0) return 0;
        total += static_cast<unsigned long>(n);
    }
    return 1;
}

struct FileWriterCtx {
    FPDF_FILEWRITE writer{};
    FILE* file = nullptr;
};

int writeBlock(FPDF_FILEWRITE* pThis, const void* pData, unsigned long size) {
    auto* ctx = reinterpret_cast<FileWriterCtx*>(pThis);
    if (!ctx || !ctx->file) return 0;
    return fwrite(pData, 1, size, ctx->file) == size ? 1 : 0;
}
} // namespace

extern "C" {

JNIEXPORT void JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeInit(JNIEnv*, jobject) {
    if (gInitialized.load()) return;
    std::lock_guard<std::mutex> lock(gInitMutex);
    if (gInitialized.load()) return;

    static const char* fontPaths[] = {
        "/system/fonts",
        "/product/fonts",
        "/system/product/fonts",
        nullptr
    };
    FPDF_LIBRARY_CONFIG config{};
    config.version = 2;
    config.m_pUserFontPaths = fontPaths;
    config.m_pIsolate = nullptr;
    config.m_v8EmbedderSlot = 0;
    FPDF_InitLibraryWithConfig(&config);
    gInitialized.store(true);
}

JNIEXPORT jlong JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeOpenFd(JNIEnv* env, jobject, jint fd, jstring jPass) {
    int dupFd = dup(fd);
    if (dupFd < 0) return 0;
    struct stat st{};
    if (fstat(dupFd, &st) != 0 || st.st_size <= 0) {
        close(dupFd);
        return 0;
    }
    auto* fa = new FdFileAccess();
    fa->fd = dupFd;
    fa->access.m_FileLen = static_cast<unsigned long>(st.st_size);
    fa->access.m_GetBlock = readFromFd;
    fa->access.m_Param = fa;

    const char* pass = jPass ? env->GetStringUTFChars(jPass, nullptr) : nullptr;
    FPDF_DOCUMENT doc = FPDF_LoadCustomDocument(&fa->access, pass);
    if (pass) env->ReleaseStringUTFChars(jPass, pass);

    if (!doc) {
        close(dupFd);
        delete fa;
        return 0;
    }
    auto* handle = new DocHandle();
    handle->doc = doc;
    handle->fdAccess = fa;
    return reinterpret_cast<jlong>(handle);
}

JNIEXPORT jlong JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeOpenPath(JNIEnv* env, jobject, jstring jPath, jstring jPass) {
    if (!jPath) return 0;
    const char* path = env->GetStringUTFChars(jPath, nullptr);
    const char* pass = jPass ? env->GetStringUTFChars(jPass, nullptr) : nullptr;
    FPDF_DOCUMENT doc = FPDF_LoadDocument(path, pass);
    env->ReleaseStringUTFChars(jPath, path);
    if (pass) env->ReleaseStringUTFChars(jPass, pass);
    if (!doc) return 0;

    auto* handle = new DocHandle();
    handle->doc = doc;
    return reinterpret_cast<jlong>(handle);
}

JNIEXPORT void JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeCloseDocument(JNIEnv*, jobject, jlong ptr) {
    auto* h = fromPtr(ptr);
    if (!h) return;
    {
        std::lock_guard<std::mutex> lock(h->mtx);
        if (h->doc) {
            FPDF_CloseDocument(h->doc);
            h->doc = nullptr;
        }
        if (h->fdAccess) {
            if (h->fdAccess->fd >= 0) close(h->fdAccess->fd);
            delete h->fdAccess;
            h->fdAccess = nullptr;
        }
    }
    delete h;
}

JNIEXPORT jint JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeGetPageCount(JNIEnv*, jobject, jlong ptr) {
    auto* h = fromPtr(ptr);
    if (!h) return 0;
    std::lock_guard<std::mutex> lock(h->mtx);
    return FPDF_GetPageCount(h->doc);
}

JNIEXPORT jfloatArray JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeGetPageSize(JNIEnv* env, jobject, jlong ptr, jint pageIndex) {
    jfloatArray out = env->NewFloatArray(2);
    float dims[2] = {595.0f, 842.0f};
    auto* h = fromPtr(ptr);
    if (h) {
        std::lock_guard<std::mutex> lock(h->mtx);
        FS_SIZEF size{};
        if (FPDF_GetPageSizeByIndexF(h->doc, pageIndex, &size)) {
            dims[0] = size.width;
            dims[1] = size.height;
        }
    }
    env->SetFloatArrayRegion(out, 0, 2, dims);
    return out;
}

JNIEXPORT jstring JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeGetMetadata(JNIEnv* env, jobject, jlong ptr, jstring jTag) {
    auto* h = fromPtr(ptr);
    if (!h || !jTag) return env->NewStringUTF("");
    const char* tag = env->GetStringUTFChars(jTag, nullptr);
    std::lock_guard<std::mutex> lock(h->mtx);
    unsigned long bytes = FPDF_GetMetaText(h->doc, tag, nullptr, 0);
    if (bytes <= 2) {
        env->ReleaseStringUTFChars(jTag, tag);
        return env->NewStringUTF("");
    }
    std::vector<unsigned short> buf(bytes / 2 + 1, 0);
    FPDF_GetMetaText(h->doc, tag, buf.data(), bytes);
    env->ReleaseStringUTFChars(jTag, tag);
    return utf16ToJstring(env, buf);
}

JNIEXPORT jint JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeGetFileVersion(JNIEnv*, jobject, jlong ptr) {
    auto* h = fromPtr(ptr);
    if (!h) return 14;
    std::lock_guard<std::mutex> lock(h->mtx);
    int ver = 14;
    FPDF_GetFileVersion(h->doc, &ver);
    return ver;
}

JNIEXPORT jboolean JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeRenderPageRegion(
    JNIEnv* env, jobject, jlong ptr, jint pageIndex, jobject bitmap,
    jint startX, jint startY, jint sizeX, jint sizeY, jint rotation,
    jboolean renderAnnots, jboolean darkInvert
) {
    auto* h = fromPtr(ptr);
    if (!h || !bitmap) return JNI_FALSE;

    AndroidBitmapInfo info{};
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) return JNI_FALSE;
    if (info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) return JNI_FALSE;

    void* pixels = nullptr;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) return JNI_FALSE;

    bool ok = false;
    {
        std::lock_guard<std::mutex> lock(h->mtx);
        FPDF_PAGE page = FPDF_LoadPage(h->doc, pageIndex);
        if (page) {
            FPDF_BITMAP fbmp = FPDFBitmap_CreateEx(
                static_cast<int>(info.width),
                static_cast<int>(info.height),
                FPDFBitmap_BGRA,
                pixels,
                static_cast<int>(info.stride)
            );
            if (fbmp) {
                FPDFBitmap_FillRect(fbmp, 0, 0, info.width, info.height, 0xFFFFFFFF);
                int flags = FPDF_LCD_TEXT | FPDF_REVERSE_BYTE_ORDER;
                if (renderAnnots) flags |= FPDF_ANNOT;
                FPDF_RenderPageBitmap(fbmp, page, startX, startY, sizeX, sizeY, rotation, flags);
                FPDFBitmap_Destroy(fbmp);
                ok = true;
            }
            FPDF_ClosePage(page);
        }
    }

    if (ok && darkInvert) {
        auto* p = static_cast<uint8_t*>(pixels);
        const size_t totalBytes = static_cast<size_t>(info.stride) * info.height;
        for (size_t i = 0; i + 3 < totalBytes; i += 4) {
            p[i] = static_cast<uint8_t>(255 - p[i]);
            p[i + 1] = static_cast<uint8_t>(255 - p[i + 1]);
            p[i + 2] = static_cast<uint8_t>(255 - p[i + 2]);
        }
    }

    AndroidBitmap_unlockPixels(env, bitmap);
    return ok ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeCropPage(
    JNIEnv*, jobject, jlong ptr, jint pageIndex, jfloat lNorm, jfloat tNorm, jfloat rNorm, jfloat bNorm
) {
    auto* h = fromPtr(ptr);
    if (!h) return JNI_FALSE;
    std::lock_guard<std::mutex> lock(h->mtx);
    FPDF_PAGE page = FPDF_LoadPage(h->doc, pageIndex);
    if (!page) return JNI_FALSE;
    float mbL = 0, mbB = 0, mbR = 0, mbT = 0;
    if (!FPDFPage_GetCropBox(page, &mbL, &mbB, &mbR, &mbT)) {
        if (!FPDFPage_GetMediaBox(page, &mbL, &mbB, &mbR, &mbT)) {
            mbL = 0; mbB = 0;
            mbR = FPDF_GetPageWidthF(page);
            mbT = FPDF_GetPageHeightF(page);
        }
    }
    float curW = mbR - mbL;
    float curH = mbT - mbB;
    float nl = mbL + std::min(lNorm, rNorm) * curW;
    float nr = mbL + std::max(lNorm, rNorm) * curW;
    float nt = mbB + (1.0f - std::min(tNorm, bNorm)) * curH;
    float nb = mbB + (1.0f - std::max(tNorm, bNorm)) * curH;
    if (nr - nl < 20.0f || nt - nb < 20.0f) {
        FPDF_ClosePage(page);
        return JNI_FALSE;
    }
    FPDFPage_SetCropBox(page, nl, nb, nr, nt);
    FPDF_ClosePage(page);
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeResetCropPage(
    JNIEnv*, jobject, jlong ptr, jint pageIndex
) {
    auto* h = fromPtr(ptr);
    if (!h) return JNI_FALSE;
    std::lock_guard<std::mutex> lock(h->mtx);
    FPDF_PAGE page = FPDF_LoadPage(h->doc, pageIndex);
    if (!page) return JNI_FALSE;
    float mbL = 0, mbB = 0, mbR = 0, mbT = 0;
    if (FPDFPage_GetMediaBox(page, &mbL, &mbB, &mbR, &mbT)) {
        FPDFPage_SetCropBox(page, mbL, mbB, mbR, mbT);
    }
    FPDF_ClosePage(page);
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeRotatePage(JNIEnv*, jobject, jlong ptr, jint pageIndex, jint delta) {
    auto* h = fromPtr(ptr);
    if (!h) return JNI_FALSE;
    std::lock_guard<std::mutex> lock(h->mtx);
    FPDF_PAGE page = FPDF_LoadPage(h->doc, pageIndex);
    if (!page) return JNI_FALSE;
    int cur = FPDFPage_GetRotation(page);
    int next = ((cur + delta) % 4 + 4) % 4;
    FPDFPage_SetRotation(page, next);
    FPDF_ClosePage(page);
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeDeletePage(JNIEnv*, jobject, jlong ptr, jint pageIndex) {
    auto* h = fromPtr(ptr);
    if (!h) return JNI_FALSE;
    std::lock_guard<std::mutex> lock(h->mtx);
    if (FPDF_GetPageCount(h->doc) <= 1) return JNI_FALSE;
    FPDFPage_Delete(h->doc, pageIndex);
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeInsertBlankPage(JNIEnv*, jobject, jlong ptr, jint insertAt, jfloat w, jfloat hPt) {
    auto* h = fromPtr(ptr);
    if (!h) return JNI_FALSE;
    std::lock_guard<std::mutex> lock(h->mtx);
    FPDF_PAGE p = FPDFPage_New(h->doc, insertAt, w, hPt);
    if (!p) return JNI_FALSE;
    FPDFPage_GenerateContent(p);
    FPDF_ClosePage(p);
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeMovePage(JNIEnv*, jobject, jlong ptr, jint fromIdx, jint toIdx) {
    auto* h = fromPtr(ptr);
    if (!h || fromIdx == toIdx) return JNI_TRUE;
    std::lock_guard<std::mutex> lock(h->mtx);
    int indices[1] = {fromIdx};
    return FPDF_MovePages(h->doc, indices, 1, toIdx) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeImportPages(JNIEnv*, jobject, jlong destPtr, jlong srcPtr, jint insertAt) {
    auto* dest = fromPtr(destPtr);
    auto* src = fromPtr(srcPtr);
    if (!dest || !src) return JNI_FALSE;
    std::lock_guard<std::mutex> lock1(dest->mtx);
    std::lock_guard<std::mutex> lock2(src->mtx);
    return FPDF_ImportPages(dest->doc, src->doc, nullptr, insertAt) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeSaveDocument(JNIEnv* env, jobject, jlong ptr, jstring jPath) {
    auto* h = fromPtr(ptr);
    if (!h || !jPath) return JNI_FALSE;
    const char* path = env->GetStringUTFChars(jPath, nullptr);
    FILE* f = fopen(path, "wb");
    env->ReleaseStringUTFChars(jPath, path);
    if (!f) return JNI_FALSE;

    FileWriterCtx ctx{};
    ctx.writer.version = 1;
    ctx.writer.WriteBlock = writeBlock;
    ctx.file = f;

    bool ok = false;
    {
        std::lock_guard<std::mutex> lock(h->mtx);
        ok = FPDF_SaveAsCopy(h->doc, &ctx.writer, FPDF_NO_INCREMENTAL) != 0;
    }
    fflush(f);
    fsync(fileno(f));
    fclose(f);
    return ok ? JNI_TRUE : JNI_FALSE;
}

} // extern "C"

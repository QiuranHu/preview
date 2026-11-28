#include "pdfium_common.h"
#include <algorithm>
#include <cmath>
#include <cstdio>

extern "C" {

JNIEXPORT jobjectArray JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeGetAnnotations(JNIEnv* env, jobject, jlong ptr, jint pageIndex) {
    auto* h = fromPtr(ptr);
    if (!h) return nullptr;

    struct RawAnnot {
        int rawIndex;
        int type;
        float l, t, r, b;
        int colorArgb;
        std::vector<unsigned short> contents;
    };
    std::vector<RawAnnot> list;
    {
        std::lock_guard<std::mutex> lock(h->mtx);
        FPDF_PAGE page = FPDF_LoadPage(h->doc, pageIndex);
        if (page) {
            float w = FPDF_GetPageWidthF(page);
            float hPt = FPDF_GetPageHeightF(page);
            int count = FPDFPage_GetAnnotCount(page);
            for (int i = 0; i < count; ++i) {
                FPDF_ANNOTATION annot = FPDFPage_GetAnnot(page, i);
                if (!annot) continue;
                int sub = FPDFAnnot_GetSubtype(annot);
                if (sub == FPDF_ANNOT_LINK) {
                    FPDFPage_CloseAnnot(annot);
                    continue;
                }
                FS_RECTF rect{};
                FPDFAnnot_GetRect(annot, &rect);
                unsigned int cr = 255, cg = 225, cb = 64, ca = 255;
                FPDFAnnot_GetColor(annot, FPDFANNOT_COLORTYPE_Color, &cr, &cg, &cb, &ca);
                unsigned long bytes = FPDFAnnot_GetStringValue(annot, "Contents", nullptr, 0);
                std::vector<unsigned short> contentBuf;
                if (bytes > 2) {
                    contentBuf.resize(bytes / 2 + 1, 0);
                    FPDFAnnot_GetStringValue(annot, "Contents", contentBuf.data(), bytes);
                }
                RawAnnot ra{};
                ra.rawIndex = i;
                ra.type = sub;
                ra.l = w > 0 ? std::clamp(rect.left / w, 0.0f, 1.0f) : 0.0f;
                ra.r = w > 0 ? std::clamp(rect.right / w, 0.0f, 1.0f) : 0.0f;
                ra.t = hPt > 0 ? std::clamp(1.0f - rect.top / hPt, 0.0f, 1.0f) : 0.0f;
                ra.b = hPt > 0 ? std::clamp(1.0f - rect.bottom / hPt, 0.0f, 1.0f) : 0.0f;
                ra.colorArgb = static_cast<int>(((ca & 0xFF) << 24) | ((cr & 0xFF) << 16) | ((cg & 0xFF) << 8) | (cb & 0xFF));
                ra.contents = std::move(contentBuf);
                list.push_back(std::move(ra));
                FPDFPage_CloseAnnot(annot);
            }
            FPDF_ClosePage(page);
        }
    }
    if (list.empty()) return nullptr;

    jsize n = static_cast<jsize>(list.size());
    jclass strCls = env->FindClass("java/lang/String");
    jclass objCls = env->FindClass("java/lang/Object");
    jintArray types = env->NewIntArray(n);
    jfloatArray rects = env->NewFloatArray(n * 4);
    jintArray colors = env->NewIntArray(n);
    jobjectArray contents = env->NewObjectArray(n, strCls, nullptr);
    jintArray indices = env->NewIntArray(n);

    std::vector<jint> tVec(n), cVec(n), idxVec(n);
    std::vector<jfloat> rVec(n * 4);
    for (jsize i = 0; i < n; ++i) {
        tVec[i] = list[i].type;
        cVec[i] = list[i].colorArgb;
        idxVec[i] = list[i].rawIndex;
        rVec[i * 4 + 0] = list[i].l;
        rVec[i * 4 + 1] = list[i].t;
        rVec[i * 4 + 2] = list[i].r;
        rVec[i * 4 + 3] = list[i].b;
        jstring s = utf16ToJstring(env, list[i].contents);
        env->SetObjectArrayElement(contents, i, s);
        env->DeleteLocalRef(s);
    }
    env->SetIntArrayRegion(types, 0, n, tVec.data());
    env->SetFloatArrayRegion(rects, 0, n * 4, rVec.data());
    env->SetIntArrayRegion(colors, 0, n, cVec.data());
    env->SetIntArrayRegion(indices, 0, n, idxVec.data());

    jobjectArray out = env->NewObjectArray(5, objCls, nullptr);
    env->SetObjectArrayElement(out, 0, types);
    env->SetObjectArrayElement(out, 1, rects);
    env->SetObjectArrayElement(out, 2, colors);
    env->SetObjectArrayElement(out, 3, contents);
    env->SetObjectArrayElement(out, 4, indices);
    return out;
}

JNIEXPORT jboolean JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeAddMarkupAnnotation(
    JNIEnv* env, jobject, jlong ptr, jint pageIndex, jint subtype,
    jfloatArray jRects, jint r, jint g, jint b, jint a, jstring jContents
) {
    auto* h = fromPtr(ptr);
    if (!h || !jRects) return JNI_FALSE;
    jsize count = env->GetArrayLength(jRects);
    if (count < 4) return JNI_FALSE;
    std::vector<float> rects(count);
    env->GetFloatArrayRegion(jRects, 0, count, rects.data());
    auto contents = jstringToUtf16(env, jContents);

    std::lock_guard<std::mutex> lock(h->mtx);
    FPDF_PAGE page = FPDF_LoadPage(h->doc, pageIndex);
    if (!page) return JNI_FALSE;
    float w = FPDF_GetPageWidthF(page);
    float hPt = FPDF_GetPageHeightF(page);

    FPDF_ANNOTATION annot = FPDFPage_CreateAnnot(page, subtype);
    if (!annot) {
        FPDF_ClosePage(page);
        return JNI_FALSE;
    }
    FPDFAnnot_SetFlags(annot, FPDF_ANNOT_FLAG_PRINT);
    FPDFAnnot_SetColor(annot, FPDFANNOT_COLORTYPE_Color, r, g, b, a);

    FS_RECTF bounds{w, 0.0f, 0.0f, hPt};
    for (int i = 0; i + 3 < count; i += 4) {
        float pl = std::min(rects[i], rects[i + 2]) * w;
        float pr = std::max(rects[i], rects[i + 2]) * w;
        float pb = (1.0f - std::max(rects[i + 1], rects[i + 3])) * hPt;
        float pt = (1.0f - std::min(rects[i + 1], rects[i + 3])) * hPt;
        FS_QUADPOINTSF qp{pl, pt, pr, pt, pl, pb, pr, pb};
        FPDFAnnot_AppendAttachmentPoints(annot, &qp);
        bounds.left = std::min(bounds.left, pl);
        bounds.right = std::max(bounds.right, pr);
        bounds.top = std::max(bounds.top, pt);
        bounds.bottom = std::min(bounds.bottom, pb);
    }
    FPDFAnnot_SetRect(annot, &bounds);
    if (contents.size() > 1) {
        FPDFAnnot_SetStringValue(annot, "Contents", contents.data());
    }
    FPDFPage_CloseAnnot(annot);
    FPDFPage_GenerateContent(page);
    FPDF_ClosePage(page);
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeAddStickyNote(
    JNIEnv* env, jobject, jlong ptr, jint pageIndex, jfloat normX, jfloat normY,
    jint r, jint g, jint b, jstring jContents
) {
    auto* h = fromPtr(ptr);
    if (!h) return JNI_FALSE;
    auto contents = jstringToUtf16(env, jContents);

    std::lock_guard<std::mutex> lock(h->mtx);
    FPDF_PAGE page = FPDF_LoadPage(h->doc, pageIndex);
    if (!page) return JNI_FALSE;
    float w = FPDF_GetPageWidthF(page);
    float hPt = FPDF_GetPageHeightF(page);

    FPDF_ANNOTATION annot = FPDFPage_CreateAnnot(page, FPDF_ANNOT_TEXT);
    if (!annot) {
        FPDF_ClosePage(page);
        return JNI_FALSE;
    }
    float cx = normX * w;
    float cy = (1.0f - normY) * hPt;
    FS_RECTF rect{cx - 12.0f, cy + 12.0f, cx + 12.0f, cy - 12.0f};
    FPDFAnnot_SetFlags(annot, FPDF_ANNOT_FLAG_PRINT);
    FPDFAnnot_SetRect(annot, &rect);
    FPDFAnnot_SetColor(annot, FPDFANNOT_COLORTYPE_Color, r, g, b, 255);
    FPDFAnnot_SetStringValue(annot, "Contents", contents.data());
    FPDFPage_CloseAnnot(annot);
    FPDFPage_GenerateContent(page);
    FPDF_ClosePage(page);
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeAddInkAnnotation(
    JNIEnv* env, jobject, jlong ptr, jint pageIndex, jobjectArray jStrokes,
    jfloat strokeWidthPt, jint r, jint g, jint b, jint a
) {
    auto* h = fromPtr(ptr);
    if (!h || !jStrokes) return JNI_FALSE;
    jsize strokeCount = env->GetArrayLength(jStrokes);
    if (strokeCount <= 0) return JNI_FALSE;

    std::vector<std::vector<float>> strokes(strokeCount);
    for (jsize i = 0; i < strokeCount; ++i) {
        auto arr = static_cast<jfloatArray>(env->GetObjectArrayElement(jStrokes, i));
        jsize n = env->GetArrayLength(arr);
        strokes[i].resize(n);
        env->GetFloatArrayRegion(arr, 0, n, strokes[i].data());
        env->DeleteLocalRef(arr);
    }

    std::lock_guard<std::mutex> lock(h->mtx);
    FPDF_PAGE page = FPDF_LoadPage(h->doc, pageIndex);
    if (!page) return JNI_FALSE;
    float w = FPDF_GetPageWidthF(page);
    float hPt = FPDF_GetPageHeightF(page);

    FPDF_ANNOTATION annot = FPDFPage_CreateAnnot(page, FPDF_ANNOT_INK);
    if (!annot) {
        FPDF_ClosePage(page);
        return JNI_FALSE;
    }
    FPDFAnnot_SetFlags(annot, FPDF_ANNOT_FLAG_PRINT);
    FPDFAnnot_SetColor(annot, FPDFANNOT_COLORTYPE_Color, r, g, b, a);
    FPDFAnnot_SetBorder(annot, 0.0f, 0.0f, strokeWidthPt);

    FS_RECTF bounds{w, 0.0f, 0.0f, hPt};
    for (const auto& st : strokes) {
        std::vector<FS_POINTF> pts;
        pts.reserve(st.size() / 2);
        for (size_t i = 0; i + 1 < st.size(); i += 2) {
            float px = st[i] * w;
            float py = (1.0f - st[i + 1]) * hPt;
            pts.push_back({px, py});
            bounds.left = std::min(bounds.left, px - strokeWidthPt);
            bounds.right = std::max(bounds.right, px + strokeWidthPt);
            bounds.top = std::max(bounds.top, py + strokeWidthPt);
            bounds.bottom = std::min(bounds.bottom, py - strokeWidthPt);
        }
        if (pts.size() >= 2) {
            FPDFAnnot_AddInkStroke(annot, pts.data(), pts.size());
        }
    }
    FPDFAnnot_SetRect(annot, &bounds);
    FPDFPage_CloseAnnot(annot);
    FPDFPage_GenerateContent(page);
    FPDF_ClosePage(page);
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeAddShapeAnnotation(
    JNIEnv* env, jobject, jlong ptr, jint pageIndex, jint subtype,
    jfloat lNorm, jfloat tNorm, jfloat rNorm, jfloat bNorm,
    jfloat strokeWidthPt,
    jint sr, jint sg, jint sb, jint sa,
    jint fr, jint fg, jint fb, jint fa, jstring jContents
) {
    auto* h = fromPtr(ptr);
    if (!h) return JNI_FALSE;
    auto contents = jstringToUtf16(env, jContents);

    std::lock_guard<std::mutex> lock(h->mtx);
    FPDF_PAGE page = FPDF_LoadPage(h->doc, pageIndex);
    if (!page) return JNI_FALSE;
    float w = FPDF_GetPageWidthF(page);
    float hPt = FPDF_GetPageHeightF(page);

    // For SQUARE / CIRCLE / LINE, synthesize crisp vector Ink paths so PDFium ALWAYS generates a
    // guaranteed-visible /AP appearance stream across PDFium, macOS Preview, Chrome & Acrobat!
    if (subtype == FPDF_ANNOT_SQUARE || subtype == FPDF_ANNOT_CIRCLE || subtype == FPDF_ANNOT_LINE) {
        FPDF_ANNOTATION annot = FPDFPage_CreateAnnot(page, FPDF_ANNOT_INK);
        if (!annot) {
            FPDF_ClosePage(page);
            return JNI_FALSE;
        }
        FPDFAnnot_SetFlags(annot, FPDF_ANNOT_FLAG_PRINT);
        FPDFAnnot_SetColor(annot, FPDFANNOT_COLORTYPE_Color, sr, sg, sb, sa);
        FPDFAnnot_SetBorder(annot, 0.0f, 0.0f, strokeWidthPt);

        std::vector<FS_POINTF> pts;
        float x0 = lNorm * w;
        float y0 = (1.0f - tNorm) * hPt;
        float x1 = rNorm * w;
        float y1 = (1.0f - bNorm) * hPt;

        if (subtype == FPDF_ANNOT_LINE) {
            pts.push_back({x0, y0});
            pts.push_back({x1, y1});
        } else if (subtype == FPDF_ANNOT_SQUARE) {
            float pl = std::min(x0, x1), pr = std::max(x0, x1);
            float pb = std::min(y0, y1), pt = std::max(y0, y1);
            pts = {{pl, pt}, {pr, pt}, {pr, pb}, {pl, pb}, {pl, pt}};
        } else {
            float cx = (x0 + x1) * 0.5f;
            float cy = (y0 + y1) * 0.5f;
            float rx = std::abs(x1 - x0) * 0.5f;
            float ry = std::abs(y1 - y0) * 0.5f;
            const int segs = 48;
            pts.reserve(segs + 1);
            for (int i = 0; i <= segs; ++i) {
                float ang = (2.0f * 3.14159265f * i) / segs;
                pts.push_back({cx + rx * std::cos(ang), cy + ry * std::sin(ang)});
            }
        }
        FPDFAnnot_AddInkStroke(annot, pts.data(), pts.size());

        FS_RECTF bounds{
            std::min(x0, x1) - strokeWidthPt,
            std::max(y0, y1) + strokeWidthPt,
            std::max(x0, x1) + strokeWidthPt,
            std::min(y0, y1) - strokeWidthPt
        };
        FPDFAnnot_SetRect(annot, &bounds);
        if (contents.size() > 1) {
            FPDFAnnot_SetStringValue(annot, "Contents", contents.data());
        }
        FPDFPage_CloseAnnot(annot);
        FPDFPage_GenerateContent(page);
        FPDF_ClosePage(page);
        return JNI_TRUE;
    }

    FPDF_ANNOTATION annot = FPDFPage_CreateAnnot(page, subtype);
    if (!annot) {
        FPDF_ClosePage(page);
        return JNI_FALSE;
    }
    FPDFAnnot_SetFlags(annot, FPDF_ANNOT_FLAG_PRINT);
    FS_RECTF rect{
        std::min(lNorm, rNorm) * w,
        (1.0f - std::min(tNorm, bNorm)) * hPt,
        std::max(lNorm, rNorm) * w,
        (1.0f - std::max(tNorm, bNorm)) * hPt
    };
    FPDFAnnot_SetRect(annot, &rect);
    FPDFAnnot_SetColor(annot, FPDFANNOT_COLORTYPE_Color, sr, sg, sb, sa);
    if (fa > 0) {
        FPDFAnnot_SetColor(annot, FPDFANNOT_COLORTYPE_InteriorColor, fr, fg, fb, fa);
    }
    FPDFAnnot_SetBorder(annot, 0.0f, 0.0f, strokeWidthPt);
    if (contents.size() > 1) {
        FPDFAnnot_SetStringValue(annot, "Contents", contents.data());
    }
    if (subtype == FPDF_ANNOT_FREETEXT) {
        char da[64];
        snprintf(da, sizeof(da), "/Helv 14 Tf %.2f %.2f %.2f rg", sr / 255.0f, sg / 255.0f, sb / 255.0f);
        std::vector<unsigned short> daUtf16;
        for (char* p = da; *p; ++p) daUtf16.push_back(static_cast<unsigned short>(*p));
        daUtf16.push_back(0);
        FPDFAnnot_SetStringValue(annot, "DA", daUtf16.data());
    }
    FPDFPage_CloseAnnot(annot);
    FPDFPage_GenerateContent(page);
    FPDF_ClosePage(page);
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeRemoveAnnotation(
    JNIEnv*, jobject, jlong ptr, jint pageIndex, jint annotIndex
) {
    auto* h = fromPtr(ptr);
    if (!h) return JNI_FALSE;
    std::lock_guard<std::mutex> lock(h->mtx);
    FPDF_PAGE page = FPDF_LoadPage(h->doc, pageIndex);
    if (!page) return JNI_FALSE;
    bool ok = FPDFPage_RemoveAnnot(page, annotIndex) != 0;
    FPDF_ClosePage(page);
    return ok ? JNI_TRUE : JNI_FALSE;
}

} // extern "C"

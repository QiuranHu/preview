#include "pdfium_common.h"
#include <algorithm>
#include <cmath>
#include <cstdio>
#include <cstring>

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
                if (!FPDFAnnot_GetColor(annot, FPDFANNOT_COLORTYPE_Color, &cr, &cg, &cb, &ca) && sub == FPDF_ANNOT_FREETEXT) {
                    // FreeText stores text color in /DA (e.g. "/Helv 14 Tf 1.00 0.23 0.19 rg")
                    unsigned long daBytes = FPDFAnnot_GetStringValue(annot, "DA", nullptr, 0);
                    if (daBytes > 2 && daBytes < 512) {
                        std::vector<unsigned short> daBuf(daBytes / 2 + 1, 0);
                        FPDFAnnot_GetStringValue(annot, "DA", daBuf.data(), daBytes);
                        std::string daAscii;
                        daAscii.reserve(daBuf.size());
                        for (unsigned short ch : daBuf) {
                            if (ch == 0) break;
                            daAscii.push_back(static_cast<char>(ch & 0x7F));
                        }
                        float dr = 1.0f, dg = 0.23f, db = 0.19f;
                        const char* tfPos = strstr(daAscii.c_str(), "Tf");
                        if (tfPos && sscanf(tfPos + 2, "%f %f %f", &dr, &dg, &db) == 3) {
                            cr = static_cast<unsigned int>(std::clamp(dr, 0.0f, 1.0f) * 255.0f + 0.5f);
                            cg = static_cast<unsigned int>(std::clamp(dg, 0.0f, 1.0f) * 255.0f + 0.5f);
                            cb = static_cast<unsigned int>(std::clamp(db, 0.0f, 1.0f) * 255.0f + 0.5f);
                            ca = 255;
                        }
                    }
                }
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

    // For unfilled SQUARE / CIRCLE, LINE, and ARROW (104), synthesize crisp vector Ink paths so PDFium ALWAYS generates
    // a guaranteed-visible /AP appearance stream across PDFium, macOS Preview, Chrome & Acrobat!
    // When fill color is active (fa > 0) on SQUARE/CIRCLE, fall through to native PDF Square/Circle with InteriorColor.
    bool useInkSynth = (subtype == FPDF_ANNOT_LINE || subtype == 104 ||
                        ((subtype == FPDF_ANNOT_SQUARE || subtype == FPDF_ANNOT_CIRCLE) && fa == 0));
    if (useInkSynth) {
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
            FPDFAnnot_AddInkStroke(annot, pts.data(), pts.size());
        } else if (subtype == 104) {
            // Authentic macOS Preview Arrow: main shaft + crisp 28-deg arrowhead wings at (x1, y1)
            pts.push_back({x0, y0});
            pts.push_back({x1, y1});
            FPDFAnnot_AddInkStroke(annot, pts.data(), pts.size());
            float ang = std::atan2(y1 - y0, x1 - x0);
            float headLen = std::max(strokeWidthPt * 4.5f, 12.0f);
            float spread = 0.50f; // ~28.6 deg
            std::vector<FS_POINTF> head = {
                {x1 - headLen * std::cos(ang - spread), y1 - headLen * std::sin(ang - spread)},
                {x1, y1},
                {x1 - headLen * std::cos(ang + spread), y1 - headLen * std::sin(ang + spread)}
            };
            FPDFAnnot_AddInkStroke(annot, head.data(), head.size());
        } else if (subtype == FPDF_ANNOT_SQUARE) {
            float pl = std::min(x0, x1), pr = std::max(x0, x1);
            float pb = std::min(y0, y1), pt = std::max(y0, y1);
            // Extend slightly past the starting vertex so top-left gets a true closed 90-degree corner join (zero notch!)
            float overlap = std::min((pr - pl) * 0.25f, std::max(strokeWidthPt * 2.0f, 6.0f));
            pts = {{pl, pt}, {pr, pt}, {pr, pb}, {pl, pb}, {pl, pt}, {pl + overlap, pt}};
            FPDFAnnot_AddInkStroke(annot, pts.data(), pts.size());
        } else {
            float cx = (x0 + x1) * 0.5f;
            float cy = (y0 + y1) * 0.5f;
            float rx = std::abs(x1 - x0) * 0.5f;
            float ry = std::abs(y1 - y0) * 0.5f;
            const int segs = 56;
            pts.reserve(segs + 2);
            // Wrap 1 extra segment past 0 deg so the seam vertex gets a smooth closed join (zero notch!)
            for (int i = 0; i <= segs + 1; ++i) {
                float ang = (2.0f * 3.14159265f * i) / segs;
                pts.push_back({cx + rx * std::cos(ang), cy + ry * std::sin(ang)});
            }
            FPDFAnnot_AddInkStroke(annot, pts.data(), pts.size());
        }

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
    if (subtype == FPDF_ANNOT_FREETEXT) {
        // For PDF FreeText annotations, /C is the background fill color, NOT text color!
        // Keep background transparent and put text color cleanly in /DA.
        FPDFAnnot_SetBorder(annot, 0.0f, 0.0f, 0.0f);
        if (contents.size() > 1) {
            FPDFAnnot_SetStringValue(annot, "Contents", contents.data());
        }
        char da[64];
        float fsz = (strokeWidthPt >= 8.0f && strokeWidthPt <= 64.0f) ? strokeWidthPt : 16.0f;
        snprintf(da, sizeof(da), "/Helv %.0f Tf %.2f %.2f %.2f rg", fsz, sr / 255.0f, sg / 255.0f, sb / 255.0f);
        std::vector<unsigned short> daUtf16;
        for (char* p = da; *p; ++p) daUtf16.push_back(static_cast<unsigned short>(*p));
        daUtf16.push_back(0);
        FPDFAnnot_SetStringValue(annot, "DA", daUtf16.data());
        // If text contains CJK/non-ASCII glyphs (unsupported by PDFium's built-in /Helv),
        // install a clean empty normal appearance so PDFium doesn't draw an empty red box frame;
        // our PingFang/SF Pro overlay renders crisp borderless text matching macOS 27 Preview!
        bool hasNonAscii = false;
        for (unsigned short ch : contents) {
            if (ch > 127) { hasNonAscii = true; break; }
        }
        if (hasNonAscii) {
            static const unsigned short kEmptyAp[] = {' ', 0};
            FPDFAnnot_SetAP(annot, FPDF_ANNOT_APPEARANCEMODE_NORMAL, kEmptyAp);
        }
    } else {
        FPDFAnnot_SetColor(annot, FPDFANNOT_COLORTYPE_Color, sr, sg, sb, sa);
        if (fa > 0) {
            FPDFAnnot_SetColor(annot, FPDFANNOT_COLORTYPE_InteriorColor, fr, fg, fb, fa);
        }
        FPDFAnnot_SetBorder(annot, 0.0f, 0.0f, strokeWidthPt);
        if (contents.size() > 1) {
            FPDFAnnot_SetStringValue(annot, "Contents", contents.data());
        }
    }
    FPDFPage_CloseAnnot(annot);
    FPDFPage_GenerateContent(page);
    FPDF_ClosePage(page);
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeMoveResizeAnnotation(
    JNIEnv*, jobject, jlong ptr, jint pageIndex, jint annotIndex,
    jfloat newL, jfloat newT, jfloat newR, jfloat newB
) {
    auto* h = fromPtr(ptr);
    if (!h) return JNI_FALSE;
    std::lock_guard<std::mutex> lock(h->mtx);
    FPDF_PAGE page = FPDF_LoadPage(h->doc, pageIndex);
    if (!page) return JNI_FALSE;
    float w = FPDF_GetPageWidthF(page);
    float hPt = FPDF_GetPageHeightF(page);
    FPDF_ANNOTATION annot = FPDFPage_GetAnnot(page, annotIndex);
    if (!annot) {
        FPDF_ClosePage(page);
        return JNI_FALSE;
    }

    FS_RECTF oldRect{};
    FPDFAnnot_GetRect(annot, &oldRect);
    float pl = std::min(newL, newR) * w;
    float pr = std::max(newL, newR) * w;
    float pt = (1.0f - std::min(newT, newB)) * hPt;
    float pb = (1.0f - std::max(newT, newB)) * hPt;
    FS_RECTF newRect{pl, pt, pr, pb};

    int sub = FPDFAnnot_GetSubtype(annot);
    if (sub == FPDF_ANNOT_INK) {
        unsigned long strokeCount = FPDFAnnot_GetInkListCount(annot);
        float oldW = oldRect.right - oldRect.left;
        float oldH = oldRect.top - oldRect.bottom;
        float newW = newRect.right - newRect.left;
        float newH = newRect.top - newRect.bottom;
        if (strokeCount > 0 && std::abs(oldW) > 0.5f && std::abs(oldH) > 0.5f) {
            std::vector<std::vector<FS_POINTF>> transformed;
            transformed.reserve(strokeCount);
            for (unsigned long i = 0; i < strokeCount; ++i) {
                unsigned long ptCount = FPDFAnnot_GetInkListPath(annot, i, nullptr, 0);
                if (ptCount < 2) continue;
                std::vector<FS_POINTF> pts(ptCount);
                FPDFAnnot_GetInkListPath(annot, i, pts.data(), ptCount);
                for (auto& p : pts) {
                    p.x = newRect.left + ((p.x - oldRect.left) / oldW) * newW;
                    p.y = newRect.bottom + ((p.y - oldRect.bottom) / oldH) * newH;
                }
                transformed.push_back(std::move(pts));
            }
            if (!transformed.empty()) {
                FPDFAnnot_RemoveInkList(annot);
                for (const auto& pts : transformed) {
                    FPDFAnnot_AddInkStroke(annot, pts.data(), pts.size());
                }
            }
        }
    }

    FPDFAnnot_SetRect(annot, &newRect);
    FPDFAnnot_SetAP(annot, FPDF_ANNOT_APPEARANCEMODE_NORMAL, nullptr);
    FPDFPage_CloseAnnot(annot);
    FPDFPage_GenerateContent(page);
    FPDF_ClosePage(page);
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeUpdateAnnotationContents(
    JNIEnv* env, jobject, jlong ptr, jint pageIndex, jint annotIndex, jstring jContents
) {
    auto* h = fromPtr(ptr);
    if (!h || !jContents) return JNI_FALSE;
    auto contents = jstringToUtf16(env, jContents);
    std::lock_guard<std::mutex> lock(h->mtx);
    FPDF_PAGE page = FPDF_LoadPage(h->doc, pageIndex);
    if (!page) return JNI_FALSE;
    FPDF_ANNOTATION annot = FPDFPage_GetAnnot(page, annotIndex);
    if (!annot) {
        FPDF_ClosePage(page);
        return JNI_FALSE;
    }
    FPDFAnnot_SetStringValue(annot, "Contents", contents.data());
    FPDFAnnot_SetAP(annot, FPDF_ANNOT_APPEARANCEMODE_NORMAL, nullptr);
    FPDFPage_CloseAnnot(annot);
    FPDFPage_GenerateContent(page);
    FPDF_ClosePage(page);
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeRestyleAnnotation(
    JNIEnv*, jobject, jlong ptr, jint pageIndex, jint annotIndex,
    jint r, jint g, jint b, jint a, jfloat strokeWidthPt
) {
    auto* h = fromPtr(ptr);
    if (!h) return JNI_FALSE;
    std::lock_guard<std::mutex> lock(h->mtx);
    FPDF_PAGE page = FPDF_LoadPage(h->doc, pageIndex);
    if (!page) return JNI_FALSE;
    FPDF_ANNOTATION annot = FPDFPage_GetAnnot(page, annotIndex);
    if (!annot) {
        FPDF_ClosePage(page);
        return JNI_FALSE;
    }
    int sub = FPDFAnnot_GetSubtype(annot);
    // CRITICAL in PDFium: clear existing /AP appearance stream FIRST, otherwise FPDFAnnot_SetColor returns false!
    FPDFAnnot_SetAP(annot, FPDF_ANNOT_APPEARANCEMODE_NORMAL, nullptr);
    if (sub == FPDF_ANNOT_FREETEXT) {
        char da[64];
        snprintf(da, sizeof(da), "/Helv 14 Tf %.2f %.2f %.2f rg", r / 255.0f, g / 255.0f, b / 255.0f);
        std::vector<unsigned short> daUtf16;
        for (char* p = da; *p; ++p) daUtf16.push_back(static_cast<unsigned short>(*p));
        daUtf16.push_back(0);
        FPDFAnnot_SetStringValue(annot, "DA", daUtf16.data());
        unsigned long cBytes = FPDFAnnot_GetStringValue(annot, "Contents", nullptr, 0);
        bool hasNonAscii = false;
        if (cBytes > 2) {
            std::vector<unsigned short> cBuf(cBytes / 2 + 1, 0);
            FPDFAnnot_GetStringValue(annot, "Contents", cBuf.data(), cBytes);
            for (unsigned short ch : cBuf) {
                if (ch > 127) { hasNonAscii = true; break; }
            }
        }
        if (hasNonAscii) {
            static const unsigned short kEmptyAp[] = {' ', 0};
            FPDFAnnot_SetAP(annot, FPDF_ANNOT_APPEARANCEMODE_NORMAL, kEmptyAp);
        }
    } else {
        FPDFAnnot_SetColor(annot, FPDFANNOT_COLORTYPE_Color, r, g, b, a);
        if (strokeWidthPt > 0.0f && (sub == FPDF_ANNOT_INK || sub == FPDF_ANNOT_SQUARE || sub == FPDF_ANNOT_CIRCLE || sub == FPDF_ANNOT_LINE)) {
            FPDFAnnot_SetBorder(annot, 0.0f, 0.0f, strokeWidthPt);
        }
    }
    FPDFPage_CloseAnnot(annot);
    FPDFPage_GenerateContent(page);
    FPDF_ClosePage(page);
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeDuplicateAnnotation(
    JNIEnv*, jobject, jlong ptr, jint pageIndex, jint annotIndex,
    jfloat dxNorm, jfloat dyNorm, jint fbR, jint fbG, jint fbB, jint fbA
) {
    auto* h = fromPtr(ptr);
    if (!h) return JNI_FALSE;
    std::lock_guard<std::mutex> lock(h->mtx);
    FPDF_PAGE page = FPDF_LoadPage(h->doc, pageIndex);
    if (!page) return JNI_FALSE;
    float w = FPDF_GetPageWidthF(page);
    float hPt = FPDF_GetPageHeightF(page);
    FPDF_ANNOTATION src = FPDFPage_GetAnnot(page, annotIndex);
    if (!src) {
        FPDF_ClosePage(page);
        return JNI_FALSE;
    }
    int sub = FPDFAnnot_GetSubtype(src);
    FS_RECTF rect{};
    FPDFAnnot_GetRect(src, &rect);
    unsigned int cr = static_cast<unsigned int>(fbR);
    unsigned int cg = static_cast<unsigned int>(fbG);
    unsigned int cb = static_cast<unsigned int>(fbB);
    unsigned int ca = static_cast<unsigned int>(fbA);
    FPDFAnnot_GetColor(src, FPDFANNOT_COLORTYPE_Color, &cr, &cg, &cb, &ca);
    float hr = 0, vr = 0, bw = 2.0f;
    FPDFAnnot_GetBorder(src, &hr, &vr, &bw);
    unsigned long cBytes = FPDFAnnot_GetStringValue(src, "Contents", nullptr, 0);
    std::vector<unsigned short> contentBuf;
    if (cBytes > 2) {
        contentBuf.resize(cBytes / 2 + 1, 0);
        FPDFAnnot_GetStringValue(src, "Contents", contentBuf.data(), cBytes);
    }
    unsigned long daBytes = FPDFAnnot_GetStringValue(src, "DA", nullptr, 0);
    std::vector<unsigned short> daBuf;
    if (daBytes > 2) {
        daBuf.resize(daBytes / 2 + 1, 0);
        FPDFAnnot_GetStringValue(src, "DA", daBuf.data(), daBytes);
    }

    float dx = dxNorm * w;
    float dy = -dyNorm * hPt; // PDF Y is bottom-up
    FS_RECTF dstRect{rect.left + dx, rect.top + dy, rect.right + dx, rect.bottom + dy};
    // Keep within page bounds
    if (dstRect.right > w) { float s = dstRect.right - w; dstRect.left -= s; dstRect.right -= s; dx -= s; }
    if (dstRect.bottom < 0) { float s = -dstRect.bottom; dstRect.top += s; dstRect.bottom += s; dy += s; }

    std::vector<std::vector<FS_POINTF>> inkStrokes;
    if (sub == FPDF_ANNOT_INK) {
        unsigned long sc = FPDFAnnot_GetInkListCount(src);
        for (unsigned long i = 0; i < sc; ++i) {
            unsigned long pc = FPDFAnnot_GetInkListPath(src, i, nullptr, 0);
            if (pc < 2) continue;
            std::vector<FS_POINTF> pts(pc);
            FPDFAnnot_GetInkListPath(src, i, pts.data(), pc);
            for (auto& p : pts) { p.x += dx; p.y += dy; }
            inkStrokes.push_back(std::move(pts));
        }
    }
    FPDFPage_CloseAnnot(src);

    FPDF_ANNOTATION dst = FPDFPage_CreateAnnot(page, sub);
    if (!dst) {
        FPDF_ClosePage(page);
        return JNI_FALSE;
    }
    FPDFAnnot_SetFlags(dst, FPDF_ANNOT_FLAG_PRINT);
    FPDFAnnot_SetRect(dst, &dstRect);
    if (sub == FPDF_ANNOT_FREETEXT) {
        FPDFAnnot_SetBorder(dst, 0.0f, 0.0f, 0.0f);
        if (!daBuf.empty()) FPDFAnnot_SetStringValue(dst, "DA", daBuf.data());
    } else {
        FPDFAnnot_SetColor(dst, FPDFANNOT_COLORTYPE_Color, cr, cg, cb, ca);
        if (bw > 0.0f) FPDFAnnot_SetBorder(dst, hr, vr, bw);
    }
    if (!contentBuf.empty()) {
        FPDFAnnot_SetStringValue(dst, "Contents", contentBuf.data());
    }
    for (const auto& pts : inkStrokes) {
        FPDFAnnot_AddInkStroke(dst, pts.data(), pts.size());
    }
    FPDFPage_CloseAnnot(dst);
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

#include "pdfium_common.h"
#include <algorithm>
#include <cmath>

namespace {
struct OutlineItem {
    std::vector<unsigned short> title;
    int pageIndex;
    int level;
};

void collectBookmarks(FPDF_DOCUMENT doc, FPDF_BOOKMARK bm, int level, std::vector<OutlineItem>& out) {
    if (level > 12 || out.size() > 5000) return;
    while (bm) {
        unsigned long bytes = FPDFBookmark_GetTitle(bm, nullptr, 0);
        std::vector<unsigned short> title(bytes / 2 + 1, 0);
        if (bytes > 0) {
            FPDFBookmark_GetTitle(bm, title.data(), bytes);
        }
        int pageIdx = -1;
        FPDF_DEST dest = FPDFBookmark_GetDest(doc, bm);
        if (!dest) {
            FPDF_ACTION action = FPDFBookmark_GetAction(bm);
            if (action) dest = FPDFAction_GetDest(doc, action);
        }
        if (dest) {
            pageIdx = FPDFDest_GetDestPageIndex(doc, dest);
        }
        out.push_back({std::move(title), pageIdx, level});

        FPDF_BOOKMARK child = FPDFBookmark_GetFirstChild(doc, bm);
        if (child) collectBookmarks(doc, child, level + 1, out);
        bm = FPDFBookmark_GetNextSibling(doc, bm);
    }
}

void appendNormalizedRects(
    FPDF_TEXTPAGE textPage, float pageW, float pageH,
    int startIdx, int count, std::vector<float>& outRects
) {
    if (pageW <= 0 || pageH <= 0) return;
    int rc = FPDFText_CountRects(textPage, startIdx, count);
    for (int i = 0; i < rc; ++i) {
        double l = 0, t = 0, r = 0, b = 0;
        if (FPDFText_GetRect(textPage, i, &l, &t, &r, &b)) {
            float nl = std::clamp(static_cast<float>(l / pageW), 0.0f, 1.0f);
            float nr = std::clamp(static_cast<float>(r / pageW), 0.0f, 1.0f);
            float nt = std::clamp(1.0f - static_cast<float>(t / pageH), 0.0f, 1.0f);
            float nb = std::clamp(1.0f - static_cast<float>(b / pageH), 0.0f, 1.0f);
            if (nr > nl && nb > nt) {
                outRects.push_back(nl);
                outRects.push_back(nt);
                outRects.push_back(nr);
                outRects.push_back(nb);
            }
        }
    }
}
} // namespace

extern "C" {

JNIEXPORT jobjectArray JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeGetOutline(JNIEnv* env, jobject, jlong ptr) {
    auto* h = fromPtr(ptr);
    if (!h) return nullptr;
    std::vector<OutlineItem> items;
    {
        std::lock_guard<std::mutex> lock(h->mtx);
        FPDF_BOOKMARK root = FPDFBookmark_GetFirstChild(h->doc, nullptr);
        collectBookmarks(h->doc, root, 0, items);
    }
    jsize n = static_cast<jsize>(items.size());
    jclass strCls = env->FindClass("java/lang/String");
    jclass objCls = env->FindClass("java/lang/Object");
    jobjectArray titles = env->NewObjectArray(n, strCls, nullptr);
    jintArray pages = env->NewIntArray(n);
    jintArray levels = env->NewIntArray(n);

    std::vector<jint> pageVec(n), levelVec(n);
    for (jsize i = 0; i < n; ++i) {
        jstring s = utf16ToJstring(env, items[i].title);
        env->SetObjectArrayElement(titles, i, s);
        env->DeleteLocalRef(s);
        pageVec[i] = items[i].pageIndex;
        levelVec[i] = items[i].level;
    }
    if (n > 0) {
        env->SetIntArrayRegion(pages, 0, n, pageVec.data());
        env->SetIntArrayRegion(levels, 0, n, levelVec.data());
    }
    jobjectArray result = env->NewObjectArray(3, objCls, nullptr);
    env->SetObjectArrayElement(result, 0, titles);
    env->SetObjectArrayElement(result, 1, pages);
    env->SetObjectArrayElement(result, 2, levels);
    return result;
}

JNIEXPORT jstring JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeGetPageText(JNIEnv* env, jobject, jlong ptr, jint pageIndex) {
    auto* h = fromPtr(ptr);
    if (!h) return env->NewStringUTF("");
    std::vector<unsigned short> buf;
    {
        std::lock_guard<std::mutex> lock(h->mtx);
        FPDF_PAGE page = FPDF_LoadPage(h->doc, pageIndex);
        if (page) {
            FPDF_TEXTPAGE tp = FPDFText_LoadPage(page);
            if (tp) {
                int count = FPDFText_CountChars(tp);
                if (count > 0) {
                    buf.resize(count + 1, 0);
                    FPDFText_GetText(tp, 0, count, buf.data());
                }
                FPDFText_ClosePage(tp);
            }
            FPDF_ClosePage(page);
        }
    }
    return utf16ToJstring(env, buf);
}

JNIEXPORT jint JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeGetCharIndexAtPos(
    JNIEnv*, jobject, jlong ptr, jint pageIndex, jfloat normX, jfloat normY, jfloat tolNormX, jfloat tolNormY
) {
    auto* h = fromPtr(ptr);
    if (!h) return -1;
    std::lock_guard<std::mutex> lock(h->mtx);
    FPDF_PAGE page = FPDF_LoadPage(h->doc, pageIndex);
    if (!page) return -1;
    float w = FPDF_GetPageWidthF(page);
    float hPt = FPDF_GetPageHeightF(page);
    FPDF_TEXTPAGE tp = FPDFText_LoadPage(page);
    int idx = -1;
    if (tp) {
        double x = normX * w;
        double y = (1.0f - normY) * hPt;
        idx = FPDFText_GetCharIndexAtPos(tp, x, y, tolNormX * w, tolNormY * hPt);
        FPDFText_ClosePage(tp);
    }
    FPDF_ClosePage(page);
    return idx;
}

JNIEXPORT jstring JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeGetTextRange(
    JNIEnv* env, jobject, jlong ptr, jint pageIndex, jint startIdx, jint count
) {
    auto* h = fromPtr(ptr);
    if (!h || count <= 0) return env->NewStringUTF("");
    std::vector<unsigned short> buf;
    {
        std::lock_guard<std::mutex> lock(h->mtx);
        FPDF_PAGE page = FPDF_LoadPage(h->doc, pageIndex);
        if (page) {
            FPDF_TEXTPAGE tp = FPDFText_LoadPage(page);
            if (tp) {
                buf.resize(count + 1, 0);
                FPDFText_GetText(tp, startIdx, count, buf.data());
                FPDFText_ClosePage(tp);
            }
            FPDF_ClosePage(page);
        }
    }
    return utf16ToJstring(env, buf);
}

JNIEXPORT jfloatArray JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeGetTextRects(
    JNIEnv* env, jobject, jlong ptr, jint pageIndex, jint startIdx, jint count
) {
    auto* h = fromPtr(ptr);
    std::vector<float> rects;
    if (h && count > 0) {
        std::lock_guard<std::mutex> lock(h->mtx);
        FPDF_PAGE page = FPDF_LoadPage(h->doc, pageIndex);
        if (page) {
            float w = FPDF_GetPageWidthF(page);
            float hPt = FPDF_GetPageHeightF(page);
            FPDF_TEXTPAGE tp = FPDFText_LoadPage(page);
            if (tp) {
                appendNormalizedRects(tp, w, hPt, startIdx, count, rects);
                FPDFText_ClosePage(tp);
            }
            FPDF_ClosePage(page);
        }
    }
    jfloatArray out = env->NewFloatArray(static_cast<jsize>(rects.size()));
    if (!rects.empty()) env->SetFloatArrayRegion(out, 0, static_cast<jsize>(rects.size()), rects.data());
    return out;
}

JNIEXPORT jobjectArray JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeSearchPage(
    JNIEnv* env, jobject, jlong ptr, jint pageIndex, jstring jQuery, jboolean matchCase
) {
    auto* h = fromPtr(ptr);
    if (!h || !jQuery) return nullptr;
    auto query = jstringToUtf16(env, jQuery);
    if (query.size() <= 1) return nullptr;

    struct Hit {
        int idx;
        int len;
        std::vector<unsigned short> snippet;
        std::vector<float> rects;
    };
    std::vector<Hit> hits;
    {
        std::lock_guard<std::mutex> lock(h->mtx);
        FPDF_PAGE page = FPDF_LoadPage(h->doc, pageIndex);
        if (page) {
            float w = FPDF_GetPageWidthF(page);
            float hPt = FPDF_GetPageHeightF(page);
            FPDF_TEXTPAGE tp = FPDFText_LoadPage(page);
            if (tp) {
                int totalChars = FPDFText_CountChars(tp);
                unsigned long flags = matchCase ? FPDF_MATCHCASE : 0;
                FPDF_SCHHANDLE sh = FPDFText_FindStart(tp, query.data(), flags, 0);
                if (sh) {
                    while (FPDFText_FindNext(sh) && hits.size() < 200) {
                        int idx = FPDFText_GetSchResultIndex(sh);
                        int len = FPDFText_GetSchCount(sh);
                        Hit hit{idx, len, {}, {}};
                        int snipStart = std::max(0, idx - 22);
                        int snipEnd = std::min(totalChars, idx + len + 32);
                        int snipLen = snipEnd - snipStart;
                        if (snipLen > 0) {
                            hit.snippet.resize(snipLen + 1, 0);
                            FPDFText_GetText(tp, snipStart, snipLen, hit.snippet.data());
                        }
                        appendNormalizedRects(tp, w, hPt, idx, len, hit.rects);
                        hits.push_back(std::move(hit));
                    }
                    FPDFText_FindClose(sh);
                }
                FPDFText_ClosePage(tp);
            }
            FPDF_ClosePage(page);
        }
    }
    if (hits.empty()) return nullptr;

    jsize n = static_cast<jsize>(hits.size());
    jclass strCls = env->FindClass("java/lang/String");
    jclass floatArrCls = env->FindClass("[F");
    jclass objCls = env->FindClass("java/lang/Object");

    jintArray idxArr = env->NewIntArray(n);
    jintArray lenArr = env->NewIntArray(n);
    jobjectArray snipArr = env->NewObjectArray(n, strCls, nullptr);
    jobjectArray rectsArr = env->NewObjectArray(n, floatArrCls, nullptr);

    std::vector<jint> idxs(n), lens(n);
    for (jsize i = 0; i < n; ++i) {
        idxs[i] = hits[i].idx;
        lens[i] = hits[i].len;
        jstring s = utf16ToJstring(env, hits[i].snippet);
        env->SetObjectArrayElement(snipArr, i, s);
        env->DeleteLocalRef(s);

        jfloatArray ra = env->NewFloatArray(static_cast<jsize>(hits[i].rects.size()));
        if (!hits[i].rects.empty()) {
            env->SetFloatArrayRegion(ra, 0, static_cast<jsize>(hits[i].rects.size()), hits[i].rects.data());
        }
        env->SetObjectArrayElement(rectsArr, i, ra);
        env->DeleteLocalRef(ra);
    }
    env->SetIntArrayRegion(idxArr, 0, n, idxs.data());
    env->SetIntArrayRegion(lenArr, 0, n, lens.data());

    jobjectArray out = env->NewObjectArray(4, objCls, nullptr);
    env->SetObjectArrayElement(out, 0, idxArr);
    env->SetObjectArrayElement(out, 1, lenArr);
    env->SetObjectArrayElement(out, 2, snipArr);
    env->SetObjectArrayElement(out, 3, rectsArr);
    return out;
}

JNIEXPORT jstring JNICALL
Java_com_apple_preview_pdfengine_PdfiumNative_nativeGetLinkAtPos(
    JNIEnv* env, jobject, jlong ptr, jint pageIndex, jfloat normX, jfloat normY
) {
    auto* h = fromPtr(ptr);
    if (!h) return nullptr;
    std::lock_guard<std::mutex> lock(h->mtx);
    FPDF_PAGE page = FPDF_LoadPage(h->doc, pageIndex);
    if (!page) return nullptr;
    double x = normX * FPDF_GetPageWidthF(page);
    double y = (1.0f - normY) * FPDF_GetPageHeightF(page);

    FPDF_LINK link = FPDFLink_GetLinkAtPoint(page, x, y);
    jstring result = nullptr;
    if (link) {
        FPDF_DEST dest = FPDFLink_GetDest(h->doc, link);
        if (dest) {
            int p = FPDFDest_GetDestPageIndex(h->doc, dest);
            if (p >= 0) {
                std::string s = "page:" + std::to_string(p);
                result = env->NewStringUTF(s.c_str());
            }
        } else {
            FPDF_ACTION action = FPDFLink_GetAction(link);
            if (action) {
                unsigned long type = FPDFAction_GetType(action);
                if (type == PDFACTION_GOTO) {
                    FPDF_DEST ad = FPDFAction_GetDest(h->doc, action);
                    int p = ad ? FPDFDest_GetDestPageIndex(h->doc, ad) : -1;
                    if (p >= 0) {
                        std::string s = "page:" + std::to_string(p);
                        result = env->NewStringUTF(s.c_str());
                    }
                } else if (type == PDFACTION_URI) {
                    unsigned long len = FPDFAction_GetURIPath(h->doc, action, nullptr, 0);
                    if (len > 1) {
                        std::string uri(len, '\0');
                        FPDFAction_GetURIPath(h->doc, action, uri.data(), len);
                        while (!uri.empty() && uri.back() == '\0') uri.pop_back();
                        std::string s = "uri:" + uri;
                        result = env->NewStringUTF(s.c_str());
                    }
                }
            }
        }
    }
    FPDF_ClosePage(page);
    return result;
}

} // extern "C"

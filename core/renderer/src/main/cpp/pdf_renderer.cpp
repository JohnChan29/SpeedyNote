#include "pdf_renderer.h"
#include <android/bitmap.h>
#include <cstring>
#include <cmath>

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_pdfnote_renderer_PdfRenderer_nativeOpen(JNIEnv* env, jclass clazz, jint fd) {
    LOGI("Opening PDF with fd=%d", fd);
    if (fd < 0) {
        LOGE("Invalid file descriptor: %d", fd);
        return 0;
    }
    try {
        auto* doc = new PdfDocument(fd);
        if (!doc || !doc->getPageCount()) {
            LOGE("Failed to load PDF or document is empty");
            delete doc;
            return 0;
        }
        return reinterpret_cast<jlong>(doc);
    } catch (const std::exception& e) {
        LOGE("Failed to open PDF: %s", e.what());
        return 0;
    }
}

JNIEXPORT jint JNICALL
Java_com_pdfnote_renderer_PdfRenderer_nativeGetPageCount(JNIEnv* env, jclass clazz, jlong handle) {
    if (handle == 0) return 0;
    auto* doc = reinterpret_cast<PdfDocument*>(handle);
    if (!doc) return 0;
    return doc->getPageCount();
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_PdfRenderer_nativeRenderPage(
        JNIEnv* env, jclass clazz, jlong handle, jint pageIndex,
        jobject bitmap, jint width, jint height) {
    auto* doc = reinterpret_cast<PdfDocument*>(handle);
    if (!doc) return;

    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) {
        LOGE("Failed to get bitmap info");
        return;
    }

    void* pixels;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) {
        LOGE("Failed to lock bitmap pixels");
        return;
    }

    doc->renderPage(pageIndex, &info, pixels, width, height);
    AndroidBitmap_unlockPixels(env, bitmap);
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_PdfRenderer_nativeRenderPageRegion(
        JNIEnv* env, jclass clazz, jlong handle, jint pageIndex,
        jobject bitmap, jobject region, jint width, jint height) {
    auto* doc = reinterpret_cast<PdfDocument*>(handle);
    if (!doc) return;

    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) {
        return;
    }

    void* pixels;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) {
        return;
    }

    jclass rectClass = env->GetObjectClass(region);
    jint left = env->GetIntField(region, env->GetFieldID(rectClass, "left", "I"));
    jint top = env->GetIntField(region, env->GetFieldID(rectClass, "top", "I"));
    jint right = env->GetIntField(region, env->GetFieldID(rectClass, "right", "I"));
    jint bottom = env->GetIntField(region, env->GetFieldID(rectClass, "bottom", "I"));

    doc->renderPageRegion(pageIndex, &info, pixels, left, top, right, bottom, width, height);
    AndroidBitmap_unlockPixels(env, bitmap);
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_PdfRenderer_nativeGetPageDimensions(
        JNIEnv* env, jclass clazz, jlong handle, jint pageIndex, jintArray dimensions) {
    auto* doc = reinterpret_cast<PdfDocument*>(handle);
    if (!doc) return;

    auto info = doc->getPageInfo(pageIndex);
    jint dims[2] = {info.width, info.height};
    env->SetIntArrayRegion(dimensions, 0, 2, dims);
}

JNIEXPORT jobject JNICALL
Java_com_pdfnote_renderer_PdfRenderer_nativeSearchText(
        JNIEnv* env, jclass clazz, jlong handle, jint pageIndex, jstring query) {
    auto* doc = reinterpret_cast<PdfDocument*>(handle);
    if (!doc) return nullptr;

    const char* queryStr = env->GetStringUTFChars(query, nullptr);
    auto results = doc->searchText(pageIndex, queryStr);
    env->ReleaseStringUTFChars(query, queryStr);

    jclass rectClass = env->FindClass("android/graphics/Rect");
    jobjectArray array = env->NewObjectArray(results.size() / 4, rectClass, nullptr);

    for (size_t i = 0; i < results.size(); i += 4) {
        jobject rect = env->NewObject(rectClass,
            env->GetMethodID(rectClass, "<init>", "(IIII)V"),
            results[i], results[i+1], results[i+2], results[i+3]);
        env->SetObjectArrayElement(array, i / 4, rect);
        env->DeleteLocalRef(rect);
    }

    return array;
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_PdfRenderer_nativeClose(JNIEnv* env, jclass clazz, jlong handle) {
    auto* doc = reinterpret_cast<PdfDocument*>(handle);
    delete doc;
}

} // extern "C"

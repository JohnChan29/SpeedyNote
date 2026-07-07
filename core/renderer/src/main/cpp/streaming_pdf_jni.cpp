#include "streaming_pdf.h"
#include <android/native_window_jni.h>
#include <android/log.h>
#include <jni.h>
#include <memory>
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>

#define TAG "StreamingPdfJNI"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

static std::unique_ptr<StreamingPdfDocument> g_streamingDoc;

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_pdfnote_renderer_StreamingPdfRenderer_nativeOpen(
        JNIEnv* env, jclass clazz, jint fd, jlong fileSize) {
    if (fd < 0 || fileSize <= 0) {
        LOGE("Invalid fd=%d or fileSize=%lld", fd, (long long)fileSize);
        return 0;
    }

    g_streamingDoc = std::make_unique<StreamingPdfDocument>(fd, (size_t)fileSize);
    if (!g_streamingDoc || g_streamingDoc->getPageCount() == 0) {
        LOGE("Failed to open streaming PDF");
        g_streamingDoc.reset();
        return 0;
    }

    LOGI("Streaming PDF opened: %d pages, %lld bytes",
         g_streamingDoc->getPageCount(), (long long)fileSize);
    return reinterpret_cast<jlong>(g_streamingDoc.get());
}

JNIEXPORT jint JNICALL
Java_com_pdfnote_renderer_StreamingPdfRenderer_nativeGetPageCount(
        JNIEnv* env, jclass clazz, jlong handle) {
    auto* doc = reinterpret_cast<StreamingPdfDocument*>(handle);
    return doc ? doc->getPageCount() : 0;
}

JNIEXPORT jintArray JNICALL
Java_com_pdfnote_renderer_StreamingPdfRenderer_nativeGetPageDimensions(
        JNIEnv* env, jclass clazz, jlong handle, jint pageIndex) {
    auto* doc = reinterpret_cast<StreamingPdfDocument*>(handle);
    if (!doc) return nullptr;

    auto info = doc->getPageInfo(pageIndex);
    jintArray result = env->NewIntArray(2);
    jint dims[2] = {info.width, info.height};
    env->SetIntArrayRegion(result, 0, 2, dims);
    return result;
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_StreamingPdfRenderer_nativeRenderPage(
        JNIEnv* env, jclass clazz, jlong handle, jint pageIndex,
        jobject bitmap, jint width, jint height) {
    auto* doc = reinterpret_cast<StreamingPdfDocument*>(handle);
    if (!doc) return;

    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) return;

    void* pixels;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) return;

    doc->renderPage(pageIndex, &info, pixels, width, height);
    AndroidBitmap_unlockPixels(env, bitmap);
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_StreamingPdfRenderer_nativeRenderPageTiled(
        JNIEnv* env, jclass clazz, jlong handle, jint pageIndex,
        jint tileX, jint tileY, jint tileWidth, jint tileHeight,
        jobject bitmap, jint outputWidth, jint outputHeight) {
    auto* doc = reinterpret_cast<StreamingPdfDocument*>(handle);
    if (!doc) return;

    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) return;

    void* pixels;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) return;

    doc->renderPageTiled(pageIndex, tileX, tileY, tileWidth, tileHeight,
                         &info, pixels, outputWidth, outputHeight);
    AndroidBitmap_unlockPixels(env, bitmap);
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_StreamingPdfRenderer_nativeRenderPageLowQuality(
        JNIEnv* env, jclass clazz, jlong handle, jint pageIndex,
        jobject bitmap, jint width, jint height) {
    auto* doc = reinterpret_cast<StreamingPdfDocument*>(handle);
    if (!doc) return;

    AndroidBitmapInfo info;
    if (AndroidBitmap_getInfo(env, bitmap, &info) != ANDROID_BITMAP_RESULT_SUCCESS) return;

    void* pixels;
    if (AndroidBitmap_lockPixels(env, bitmap, &pixels) != ANDROID_BITMAP_RESULT_SUCCESS) return;

    doc->renderPageLowQuality(pageIndex, &info, pixels, width, height);
    AndroidBitmap_unlockPixels(env, bitmap);
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_StreamingPdfRenderer_nativePreloadPages(
        JNIEnv* env, jclass clazz, jlong handle, jint startPage, jint count) {
    auto* doc = reinterpret_cast<StreamingPdfDocument*>(handle);
    if (doc) doc->preloadPages(startPage, count);
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_StreamingPdfRenderer_nativeCancelPreload(
        JNIEnv* env, jclass clazz, jlong handle) {
    auto* doc = reinterpret_cast<StreamingPdfDocument*>(handle);
    if (doc) doc->cancelPreload();
}

JNIEXPORT jboolean JNICALL
Java_com_pdfnote_renderer_StreamingPdfRenderer_nativeIsPageCached(
        JNIEnv* env, jclass clazz, jlong handle, jint pageIndex) {
    auto* doc = reinterpret_cast<StreamingPdfDocument*>(handle);
    return doc && doc->isPageCached(pageIndex) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_StreamingPdfRenderer_nativeSetCacheSize(
        JNIEnv* env, jclass clazz, jlong handle, jint maxPages) {
    auto* doc = reinterpret_cast<StreamingPdfDocument*>(handle);
    if (doc) doc->setCacheSize(maxPages);
}

JNIEXPORT jint JNICALL
Java_com_pdfnote_renderer_StreamingPdfRenderer_nativeGetCacheUsed(
        JNIEnv* env, jclass clazz, jlong handle) {
    auto* doc = reinterpret_cast<StreamingPdfDocument*>(handle);
    return doc ? doc->getCacheUsed() : 0;
}

JNIEXPORT jobjectArray JNICALL
Java_com_pdfnote_renderer_StreamingPdfRenderer_nativeSearchText(
        JNIEnv* env, jclass clazz, jlong handle, jint pageIndex, jstring query) {
    auto* doc = reinterpret_cast<StreamingPdfDocument*>(handle);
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
Java_com_pdfnote_renderer_StreamingPdfRenderer_nativeClose(
        JNIEnv* env, jclass clazz, jlong handle) {
    auto* doc = reinterpret_cast<StreamingPdfDocument*>(handle);
    if (doc) {
        doc->cancelPreload();
        delete doc;
    }
    g_streamingDoc.reset();
}

} // extern "C"

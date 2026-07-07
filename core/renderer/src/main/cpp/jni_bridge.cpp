#include "native_renderer.h"
#include <android/native_window_jni.h>
#include <android/log.h>
#include <jni.h>
#include <memory>

#define TAG "JNI_Bridge"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

static std::unique_ptr<NativeRenderer> g_renderer;

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_pdfnote_renderer_NativeRendererBridge_nativeInit(
        JNIEnv* env, jobject thiz, jobject surface) {
    if (g_renderer) {
        LOGI("Renderer already initialized, destroying first");
        g_renderer->destroy();
    }

    ANativeWindow* window = ANativeWindow_fromSurface(env, surface);
    if (!window) {
        LOGE("Failed to get ANativeWindow from surface");
        return JNI_FALSE;
    }

    g_renderer = std::make_unique<NativeRenderer>();
    if (!g_renderer->init(window)) {
        LOGE("Failed to initialize renderer");
        ANativeWindow_release(window);
        g_renderer.reset();
        return JNI_FALSE;
    }

    LOGI("Renderer initialized successfully");
    return JNI_TRUE;
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_NativeRendererBridge_nativeResize(
        JNIEnv* env, jobject thiz, jint width, jint height) {
    if (g_renderer) g_renderer->resize(width, height);
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_NativeRendererBridge_nativeDrawFrame(
        JNIEnv* env, jobject thiz) {
    if (g_renderer) g_renderer->drawFrame();
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_NativeRendererBridge_nativeBeginStroke(
        JNIEnv* env, jobject thiz, jint toolType, jint color, jfloat strokeWidth) {
    if (g_renderer) g_renderer->beginStroke(toolType, (uint32_t)color, strokeWidth);
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_NativeRendererBridge_nativeAddStrokePoint(
        JNIEnv* env, jobject thiz, jfloat x, jfloat y, jfloat pressure, jfloat timestamp) {
    if (g_renderer) g_renderer->addStrokePoint(x, y, pressure, timestamp);
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_NativeRendererBridge_nativeEndStroke(
        JNIEnv* env, jobject thiz) {
    if (g_renderer) g_renderer->endStroke();
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_NativeRendererBridge_nativeCancelStroke(
        JNIEnv* env, jobject thiz) {
    if (g_renderer) g_renderer->cancelStroke();
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_NativeRendererBridge_nativeSetTransform(
        JNIEnv* env, jobject thiz, jfloat scale, jfloat offsetX, jfloat offsetY) {
    if (g_renderer) g_renderer->setTransform(scale, offsetX, offsetY);
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_NativeRendererBridge_nativeSetAnnotationMode(
        JNIEnv* env, jobject thiz, jboolean enabled) {
    if (g_renderer) g_renderer->setAnnotationMode(enabled);
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_NativeRendererBridge_nativeSetHoverPosition(
        JNIEnv* env, jobject thiz, jfloat x, jfloat y, jboolean active) {
    if (g_renderer) g_renderer->setHoverPosition(x, y, active);
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_NativeRendererBridge_nativeSetToolType(
        JNIEnv* env, jobject thiz, jint toolType) {
    if (g_renderer) g_renderer->setToolType(toolType);
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_NativeRendererBridge_nativeSetStrokeColor(
        JNIEnv* env, jobject thiz, jint color) {
    if (g_renderer) g_renderer->setStrokeColor((uint32_t)color);
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_NativeRendererBridge_nativeSetStrokeWidth(
        JNIEnv* env, jobject thiz, jfloat width) {
    if (g_renderer) g_renderer->setStrokeWidth(width);
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_NativeRendererBridge_nativeClearStrokes(
        JNIEnv* env, jobject thiz) {
    if (g_renderer) g_renderer->clearStrokes();
}

JNIEXPORT jint JNICALL
Java_com_pdfnote_renderer_NativeRendererBridge_nativeGetStrokePointCount(
        JNIEnv* env, jobject thiz) {
    return g_renderer ? g_renderer->getStrokePointCount() : 0;
}

JNIEXPORT jfloat JNICALL
Java_com_pdfnote_renderer_NativeRendererBridge_nativeGetLastFrameTimeMs(
        JNIEnv* env, jobject thiz) {
    return g_renderer ? g_renderer->getLastFrameTimeMs() : 0.0f;
}

JNIEXPORT void JNICALL
Java_com_pdfnote_renderer_NativeRendererBridge_nativeDestroy(
        JNIEnv* env, jobject thiz) {
    if (g_renderer) {
        g_renderer->destroy();
        g_renderer.reset();
    }
}

} // extern "C"

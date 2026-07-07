#pragma once

#include <android/hardware_buffer.h>
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GLES3/gl3.h>
#include <jni.h>
#include <mutex>
#include <vector>
#include <android/log.h>

#define TAG "ZeroCopy"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

class ZeroCopyRenderer {
public:
    ZeroCopyRenderer();
    ~ZeroCopyRenderer();

    bool init(EGLDisplay display, EGLContext context);
    void destroy();

    bool createBuffer(int width, int height);
    void* lockBuffer();
    void unlockBuffer();
    GLuint getTextureId();
    AHardwareBuffer* getHardwareBuffer();

    int getWidth() const { return width_; }
    int getHeight() const { return height_; }

private:
    EGLDisplay eglDisplay_ = EGL_NO_DISPLAY;
    EGLContext eglContext_ = EGL_NO_CONTEXT;

    AHardwareBuffer* hwBuffer_ = nullptr;
    EGLImageKHR eglImage_ = EGL_NO_IMAGE_KHR;
    GLuint textureId_ = 0;

    int width_ = 0;
    int height_ = 0;
    bool initialized_ = false;

    PFNEGLCREATEIMAGEKHRPROC eglCreateImageKHR_ = nullptr;
    PFNEGLDESTROYIMAGEKHRPROC eglDestroyImageKHR_ = nullptr;
    PFNGLEGLIMAGETARGETTEXTURE2DOESPROC glEGLImageTargetTexture2DOES_ = nullptr;

    std::mutex mutex_;
};

#include "zero_copy.h"
#include <cstring>

ZeroCopyRenderer::ZeroCopyRenderer() {}

ZeroCopyRenderer::~ZeroCopyRenderer() { destroy(); }

bool ZeroCopyRenderer::init(EGLDisplay display, EGLContext context) {
    std::lock_guard<std::mutex> lock(mutex_);
    eglDisplay_ = display;
    eglContext_ = context;

    eglCreateImageKHR_ = (PFNEGLCREATEIMAGEKHRPROC)eglGetProcAddress("eglCreateImageKHR");
    eglDestroyImageKHR_ = (PFNEGLDESTROYIMAGEKHRPROC)eglGetProcAddress("eglDestroyImageKHR");
    glEGLImageTargetTexture2DOES_ = (PFNGLEGLIMAGETARGETTEXTURE2DOESPROC)eglGetProcAddress("glEGLImageTargetTexture2DOES");

    if (!eglCreateImageKHR_ || !eglDestroyImageKHR_ || !glEGLImageTargetTexture2DOES_) {
        LOGE("Failed to get EGL/GL extensions for zero-copy");
        return false;
    }

    initialized_ = true;
    LOGI("ZeroCopyRenderer initialized");
    return true;
}

void ZeroCopyRenderer::destroy() {
    std::lock_guard<std::mutex> lock(mutex_);
    if (textureId_) { glDeleteTextures(1, &textureId_); textureId_ = 0; }
    if (eglImage_ != EGL_NO_IMAGE_KHR && eglDestroyImageKHR_) {
        eglDestroyImageKHR_(eglDisplay_, eglImage_);
        eglImage_ = EGL_NO_IMAGE_KHR;
    }
    if (hwBuffer_) { AHardwareBuffer_release(hwBuffer_); hwBuffer_ = nullptr; }
    initialized_ = false;
}

bool ZeroCopyRenderer::createBuffer(int width, int height) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (!initialized_) return false;

    if (hwBuffer_) {
        if (eglImage_ != EGL_NO_IMAGE_KHR) eglDestroyImageKHR_(eglDisplay_, eglImage_);
        AHardwareBuffer_release(hwBuffer_);
        hwBuffer_ = nullptr;
        eglImage_ = EGL_NO_IMAGE_KHR;
    }

    AHardwareBuffer_Desc desc = {};
    desc.width = width;
    desc.height = height;
    desc.layers = 1;
    desc.format = AHARDWAREBUFFER_FORMAT_R8G8B8A8_UNORM;
    desc.usage = AHARDWAREBUFFER_USAGE_CPU_READ_WO | AHARDWAREBUFFER_USAGE_CPU_WRITE_RWO |
                 AHARDWAREBUFFER_USAGE_GPU_SAMPLED_IMAGE | AHARDWAREBUFFER_USAGE_GPU_COLOR_OUTPUT;

    int ret = AHardwareBuffer_allocate(&desc, &hwBuffer_);
    if (ret != 0 || !hwBuffer_) {
        LOGE("AHardwareBuffer_allocate failed: %d", ret);
        return false;
    }

    EGLint attrs[] = { EGL_NONE };
    eglImage_ = eglCreateImageKHR_(eglDisplay_, EGL_NO_CONTEXT,
                                    EGL_NATIVE_BUFFER_ANDROID, (EGLClientBuffer)hwBuffer_, attrs);
    if (eglImage_ == EGL_NO_IMAGE_KHR) {
        LOGE("eglCreateImageKHR failed");
        AHardwareBuffer_release(hwBuffer_);
        hwBuffer_ = nullptr;
        return false;
    }

    if (!textureId_) glGenTextures(1, &textureId_);
    glBindTexture(GL_TEXTURE_2D, textureId_);
    glEGLImageTargetTexture2DOES_(GL_TEXTURE_2D, eglImage_);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
    glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);

    width_ = width;
    height_ = height;
    LOGI("Zero-copy buffer created: %dx%d", width, height);
    return true;
}

void* ZeroCopyRenderer::lockBuffer() {
    if (!hwBuffer_) return nullptr;
    void* ptr = nullptr;
    AHardwareBuffer_Desc desc;
    AHardwareBuffer_describe(hwBuffer_, &desc);
    AHardwareBuffer_lock(hwBuffer_, desc.usage, -1, nullptr, &ptr);
    return ptr;
}

void ZeroCopyRenderer::unlockBuffer() {
    if (hwBuffer_) AHardwareBuffer_unlock(hwBuffer_, nullptr);
}

GLuint ZeroCopyRenderer::getTextureId() { return textureId_; }
AHardwareBuffer* ZeroCopyRenderer::getHardwareBuffer() { return hwBuffer_; }

#pragma once

#include <GLES3/gl3.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <jni.h>
#include <vector>
#include <mutex>
#include <atomic>
#include <memory>
#include <chrono>
#include "kalman_predictor.h"

struct StrokePoint {
    float x, y;
    float pressure;
    float timestamp;
    float velocity;
};

struct StrokeBatch {
    std::vector<StrokePoint> points;
    int toolType;
    uint32_t color;
    float strokeWidth;
    int pageIndex;
};

class NativeRenderer {
public:
    NativeRenderer();
    ~NativeRenderer();

    bool init(ANativeWindow* window);
    void resize(int width, int height);
    void destroy();

    void drawFrame();

    void beginStroke(int toolType, uint32_t color, float strokeWidth);
    void addStrokePoint(float x, float y, float pressure, float timestamp);
    void endStroke();
    void cancelStroke();

    void setPdfTexture(GLuint textureId, int width, int height);
    void setTransform(float scale, float offsetX, float offsetY);
    void setAnnotationMode(bool enabled);

    void addCompletedStroke(const StrokeBatch& stroke);
    void clearStrokes();
    void setStrokes(const std::vector<StrokeBatch>& strokes);

    void setHoverPosition(float x, float y, bool active);
    void setToolType(int toolType);
    void setStrokeColor(uint32_t color);
    void setStrokeWidth(float width);

    int getStrokePointCount() const;
    float getLastFrameTimeMs() const;

    bool isInitialized() const { return initialized_; }

private:
    void initGL();
    void initShaders();
    void initBuffers();
    void renderPdfTexture();
    void renderStrokes();
    void renderActiveStroke();
    void renderHoverCursor();
    void renderStrokeBatch(const StrokeBatch& batch);
    void renderStrokeLine(const StrokePoint& p0, const StrokePoint& p1, uint32_t color, float baseWidth, int toolType);
    void renderStrokePoint(const StrokePoint& p, uint32_t color, float baseWidth, int toolType);

    float computeVelocity(const StrokePoint& prev, const StrokePoint& curr);
    float computeSmoothPressure(const std::vector<StrokePoint>& points, int index);
    void generateBezierSegments(const std::vector<StrokePoint>& points, std::vector<float>& vertices);

    ANativeWindow* window_ = nullptr;
    EGLDisplay eglDisplay_ = EGL_NO_DISPLAY;
    EGLContext eglContext_ = EGL_NO_CONTEXT;
    EGLSurface eglSurface_ = EGL_NO_SURFACE;
    EGLConfig eglConfig_ = nullptr;

    int surfaceWidth_ = 0;
    int surfaceHeight_ = 0;

    GLuint shaderProgram_ = 0;
    GLuint strokeShader_ = 0;
    GLuint vao_ = 0;
    GLuint vbo_ = 0;
    GLuint pdfTexture_ = 0;
    int pdfTexWidth_ = 0;
    int pdfTexHeight_ = 0;

    float scaleX_ = 1.0f;
    float scaleY_ = 1.0f;
    float offsetX_ = 0.0f;
    float offsetY_ = 0.0f;

    bool annotationMode_ = false;
    bool initialized_ = false;

    StrokeBatch currentStroke_;
    std::vector<StrokeBatch> completedStrokes_;
    std::vector<float> strokeVertexBuffer_;

    float hoverX_ = -1;
    float hoverY_ = -1;
    bool hoverActive_ = false;

    int currentTool_ = 0;
    uint32_t currentColor_ = 0xFF000000;
    float currentStrokeWidth_ = 3.0f;

    std::atomic<bool> framePending_{false};
    std::atomic<float> lastFrameTimeMs_{0.0f};
    std::chrono::steady_clock::time_point lastFrameTime_;

    KalmanPredictor kalmanPredictor_;
    bool predictiveEnabled_ = true;

    std::mutex strokeMutex_;
    std::mutex renderMutex_;
};

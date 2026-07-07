#include "native_renderer.h"
#include "include/kalman_predictor.h"
#include "include/neon_ops.h"
#include <EGL/egl.h>
#include <GLES3/gl3.h>
#include <android/log.h>
#include <cmath>
#include <cstring>

#define TAG "NativeRenderer"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

static const char* VERTEX_SHADER_SRC = R"glsl(#version 300 es
layout(location = 0) in vec2 aPos;
layout(location = 1) in vec2 aTexCoord;
uniform mat4 uMVP;
out vec2 vTexCoord;
void main() {
    gl_Position = uMVP * vec4(aPos, 0.0, 1.0);
    vTexCoord = aTexCoord;
})glsl";

static const char* FRAGMENT_SHADER_SRC = R"glsl(#version 300 es
precision mediump float;
in vec2 vTexCoord;
uniform sampler2D uTexture;
out vec4 fragColor;
void main() {
    fragColor = texture(uTexture, vTexCoord);
})glsl";

static const char* STROKE_VERTEX_SRC = R"glsl(#version 300 es
layout(location = 0) in vec2 aPos;
layout(location = 1) in vec4 aColor;
uniform mat4 uMVP;
out vec4 vColor;
void main() {
    gl_Position = uMVP * vec4(aPos, 0.0, 1.0);
    vColor = aColor;
})glsl";

static const char* STROKE_FRAGMENT_SRC = R"glsl(#version 300 es
precision mediump float;
in vec4 vColor;
out vec4 fragColor;
void main() {
    fragColor = vColor;
})glsl";

static GLuint compileShader(GLenum type, const char* source) {
    GLuint shader = glCreateShader(type);
    glShaderSource(shader, 1, &source, nullptr);
    glCompileShader(shader);
    GLint compiled;
    glGetShaderiv(shader, GL_COMPILE_STATUS, &compiled);
    if (!compiled) {
        GLchar log[512];
        glGetShaderInfoLog(shader, 512, nullptr, log);
        LOGE("Shader compile error: %s", log);
        glDeleteShader(shader);
        return 0;
    }
    return shader;
}

static GLuint createProgram(const char* vertSrc, const char* fragSrc) {
    GLuint vert = compileShader(GL_VERTEX_SHADER, vertSrc);
    GLuint frag = compileShader(GL_FRAGMENT_SHADER, fragSrc);
    if (!vert || !frag) return 0;

    GLuint program = glCreateProgram();
    glAttachShader(program, vert);
    glAttachShader(program, frag);
    glLinkProgram(program);
    GLint linked;
    glGetProgramiv(program, GL_LINK_STATUS, &linked);
    if (!linked) {
        GLchar log[512];
        glGetProgramInfoLog(program, 512, nullptr, log);
        LOGE("Program link error: %s", log);
        glDeleteProgram(program);
        return 0;
    }
    glDeleteShader(vert);
    glDeleteShader(frag);
    return program;
}

static void mat4Ortho(float* m, float l, float r, float b, float t, float n, float f) {
    memset(m, 0, 16 * sizeof(float));
    m[0] = 2.0f / (r - l);
    m[5] = 2.0f / (t - b);
    m[10] = -2.0f / (f - n);
    m[12] = -(r + l) / (r - l);
    m[13] = -(t + b) / (t - b);
    m[14] = -(f + n) / (f - n);
    m[15] = 1.0f;
}

NativeRenderer::NativeRenderer() {}

NativeRenderer::~NativeRenderer() {
    destroy();
}

bool NativeRenderer::init(ANativeWindow* window) {
    std::lock_guard<std::mutex> lock(renderMutex_);
    window_ = window;
    if (!window_) return false;

    eglDisplay_ = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    if (eglDisplay_ == EGL_NO_DISPLAY) {
        LOGE("eglGetDisplay failed");
        return false;
    }

    EGLint major, minor;
    if (!eglInitialize(eglDisplay_, &major, &minor)) {
        LOGE("eglInitialize failed");
        return false;
    }

    const EGLint configAttribs[] = {
        EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
        EGL_RED_SIZE, 8,
        EGL_GREEN_SIZE, 8,
        EGL_BLUE_SIZE, 8,
        EGL_ALPHA_SIZE, 8,
        EGL_DEPTH_SIZE, 0,
        EGL_STENCIL_SIZE, 0,
        EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT,
        EGL_NONE
    };

    EGLint numConfigs;
    eglChooseConfig(eglDisplay_, configAttribs, &eglConfig_, 1, &numConfigs);
    if (numConfigs == 0) {
        LOGE("eglChooseConfig failed");
        return false;
    }

    const EGLint contextAttribs[] = {
        EGL_CONTEXT_CLIENT_VERSION, 3,
        EGL_NONE
    };

    eglContext_ = eglCreateContext(eglDisplay_, eglConfig_, EGL_NO_CONTEXT, contextAttribs);
    if (eglContext_ == EGL_NO_CONTEXT) {
        LOGE("eglCreateContext failed");
        return false;
    }

    eglMakeCurrent(eglDisplay_, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);

    initGL();
    initialized_ = true;
    LOGI("NativeRenderer initialized successfully");
    return true;
}

void NativeRenderer::initGL() {
    glEnable(GL_BLEND);
    glBlendFunc(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA);
    glDisable(GL_DEPTH_TEST);
    glClearColor(1.0f, 1.0f, 1.0f, 1.0f);

    shaderProgram_ = createProgram(VERTEX_SHADER_SRC, FRAGMENT_SHADER_SRC);
    strokeShader_ = createProgram(STROKE_VERTEX_SRC, STROKE_FRAGMENT_SRC);

    glGenVertexArrays(1, &vao_);
    glGenBuffers(1, &vbo_);

    glBindVertexArray(vao_);
    glBindBuffer(GL_ARRAY_BUFFER, vbo_);
    glBufferData(GL_ARRAY_BUFFER, 1024 * 1024 * sizeof(float), nullptr, GL_DYNAMIC_DRAW);

    glEnableVertexAttribArray(0);
    glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, 4 * sizeof(float), (void*)0);
    glEnableVertexAttribArray(1);
    glVertexAttribPointer(1, 2, GL_FLOAT, GL_FALSE, 4 * sizeof(float), (void*)(2 * sizeof(float)));

    glBindVertexArray(0);
}

void NativeRenderer::resize(int width, int height) {
    std::lock_guard<std::mutex> lock(renderMutex_);
    surfaceWidth_ = width;
    surfaceHeight_ = height;
    glViewport(0, 0, width, height);
}

void NativeRenderer::destroy() {
    std::lock_guard<std::mutex> lock(renderMutex_);
    if (eglDisplay_ != EGL_NO_DISPLAY) {
        eglMakeCurrent(eglDisplay_, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
        if (eglContext_ != EGL_NO_CONTEXT) eglDestroyContext(eglDisplay_, eglContext_);
        if (eglSurface_ != EGL_NO_SURFACE) eglDestroySurface(eglDisplay_, eglSurface_);
        eglTerminate(eglDisplay_);
    }
    if (shaderProgram_) glDeleteProgram(shaderProgram_);
    if (strokeShader_) glDeleteProgram(strokeShader_);
    if (vao_) glDeleteVertexArrays(1, &vao_);
    if (vbo_) glDeleteBuffers(1, &vbo_);
    if (pdfTexture_) glDeleteTextures(1, &pdfTexture_);

    eglDisplay_ = EGL_NO_DISPLAY;
    eglContext_ = EGL_NO_CONTEXT;
    eglSurface_ = EGL_NO_SURFACE;
    shaderProgram_ = 0;
    strokeShader_ = 0;
    vao_ = 0;
    vbo_ = 0;
    pdfTexture_ = 0;
    initialized_ = false;
    window_ = nullptr;
}

void NativeRenderer::drawFrame() {
    if (!initialized_ || !window_) return;

    auto now = std::chrono::steady_clock::now();
    auto elapsed = std::chrono::duration_cast<std::chrono::microseconds>(now - lastFrameTime_).count();
    lastFrameTimeMs_ = elapsed / 1000.0f;
    lastFrameTime_ = now;

    if (eglSurface_ == EGL_NO_SURFACE) {
        eglSurface_ = eglCreateWindowSurface(eglDisplay_, eglConfig_, window_, nullptr);
        eglMakeCurrent(eglDisplay_, eglSurface_, eglSurface_, eglContext_);
    }

    eglMakeCurrent(eglDisplay_, eglSurface_, eglSurface_, eglContext_);

    glClear(GL_COLOR_BUFFER_BIT);

    renderPdfTexture();

    if (annotationMode_) {
        renderStrokes();
        renderActiveStroke();
        renderHoverCursor();
    }

    eglSwapBuffers(eglDisplay_, eglSurface_);
}

void NativeRenderer::renderPdfTexture() {
    if (pdfTexture_ == 0 || pdfTexWidth_ == 0) return;

    glUseProgram(shaderProgram_);

    float mvp[16];
    mat4Ortho(mvp, 0, (float)surfaceWidth_, (float)surfaceHeight_, 0, -1, 1);

    GLint mvpLoc = glGetUniformLocation(shaderProgram_, "uMVP");
    glUniformMatrix4fv(mvpLoc, 1, GL_FALSE, mvp);

    glActiveTexture(GL_TEXTURE0);
    glBindTexture(GL_TEXTURE_2D, pdfTexture_);

    float drawW = pdfTexWidth_ * scaleX_;
    float drawH = pdfTexHeight_ * scaleY_;
    float drawX = offsetX_;
    float drawY = offsetY_;

    float vertices[] = {
        drawX, drawY, 0, 0,
        drawX + drawW, drawY, 1, 0,
        drawX, drawY + drawH, 0, 1,
        drawX + drawW, drawY, 1, 0,
        drawX + drawW, drawY + drawH, 1, 1,
        drawX, drawY + drawH, 0, 1,
    };

    glBindVertexArray(vao_);
    glBindBuffer(GL_ARRAY_BUFFER, vbo_);
    glBufferSubData(GL_ARRAY_BUFFER, 0, sizeof(vertices), vertices);
    glDrawArrays(GL_TRIANGLES, 0, 6);
    glBindVertexArray(0);
}

void NativeRenderer::renderStrokes() {
    std::lock_guard<std::mutex> lock(strokeMutex_);
    for (const auto& stroke : completedStrokes_) {
        renderStrokeBatch(stroke);
    }
}

void NativeRenderer::renderActiveStroke() {
    std::lock_guard<std::mutex> lock(strokeMutex_);
    if (currentStroke_.points.size() >= 1) {
        StrokeBatch batchWithPrediction = currentStroke_;
        if (predictiveEnabled_ && currentStroke_.points.size() >= 2) {
            auto predicted = kalmanPredictor_.predict(16.0f);
            StrokePoint predPoint{predicted.x, predicted.y, currentStroke_.points.back().pressure,
                                  currentStroke_.points.back().timestamp + 16.0f, 0.0f};
            batchWithPrediction.points.push_back(predPoint);
        }
        renderStrokeBatch(batchWithPrediction);
    }
}

void NativeRenderer::renderStrokeBatch(const StrokeBatch& batch) {
    if (batch.points.size() < 2) return;

    glUseProgram(strokeShader_);

    float mvp[16];
    mat4Ortho(mvp, 0, (float)surfaceWidth_, (float)surfaceHeight_, 0, -1, 1);

    GLint mvpLoc = glGetUniformLocation(strokeShader_, "uMVP");
    glUniformMatrix4fv(mvpLoc, 1, GL_FALSE, mvp);

    strokeVertexBuffer_.clear();

    for (size_t i = 1; i < batch.points.size(); i++) {
        const auto& p0 = batch.points[i - 1];
        const auto& p1 = batch.points[i];

        float pressure = p1.pressure;
        float dynamicWidth = batch.strokeWidth * (0.3f + 0.7f * pressure);
        float alpha = 0.4f + 0.6f * pressure;

        uint32_t color = batch.color;
        float r = ((color >> 16) & 0xFF) / 255.0f;
        float g = ((color >> 8) & 0xFF) / 255.0f;
        float b = (color & 0xFF) / 255.0f;
        float a = alpha;

        if (batch.toolType == 1) { a = 0.3f; dynamicWidth = batch.strokeWidth * 3.0f; }
        if (batch.toolType == 2) { r = 1.0f; g = 1.0f; b = 1.0f; a = 1.0f; dynamicWidth = batch.strokeWidth * 3.0f; }

        float sx = p0.x * scaleX_ + offsetX_;
        float sy = p0.y * scaleY_ + offsetY_;
        float ex = p1.x * scaleX_ + offsetX_;
        float ey = p1.y * scaleY_ + offsetY_;

        float dx = ex - sx;
        float dy = ey - sy;
        float len = sqrtf(dx * dx + dy * dy);
        if (len < 0.001f) continue;

        float nx = -dy / len * dynamicWidth * 0.5f;
        float ny = dx / len * dynamicWidth * 0.5f;

        float verts[] = {
            sx + nx, sy + ny, r, g, b, a,
            sx - nx, sy - ny, r, g, b, a,
            ex + nx, ey + ny, r, g, b, a,
            ex - nx, ey - ny, r, g, b, a,
            ex + nx, ey + ny, r, g, b, a,
            sx - nx, sy - ny, r, g, b, a,
        };

        strokeVertexBuffer_.insert(strokeVertexBuffer_.end(), verts, verts + 24);
    }

    if (strokeVertexBuffer_.empty()) return;

    glBindVertexArray(vao_);
    glBindBuffer(GL_ARRAY_BUFFER, vbo_);
    glBufferData(GL_ARRAY_BUFFER, strokeVertexBuffer_.size() * sizeof(float),
                 strokeVertexBuffer_.data(), GL_DYNAMIC_DRAW);

    glEnableVertexAttribArray(0);
    glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, 6 * sizeof(float), (void*)0);
    glEnableVertexAttribArray(1);
    glVertexAttribPointer(1, 4, GL_FLOAT, GL_FALSE, 6 * sizeof(float), (void*)(2 * sizeof(float)));

    glDrawArrays(GL_TRIANGLES, 0, strokeVertexBuffer_.size() / 6);
    glBindVertexArray(0);
}

void NativeRenderer::renderHoverCursor() {
    if (!hoverActive_) return;

    glUseProgram(strokeShader_);

    float mvp[16];
    mat4Ortho(mvp, 0, (float)surfaceWidth_, (float)surfaceHeight_, 0, -1, 1);

    GLint mvpLoc = glGetUniformLocation(strokeShader_, "uMVP");
    glUniformMatrix4fv(mvpLoc, 1, GL_FALSE, mvp);

    float cx = hoverX_ * scaleX_ + offsetX_;
    float cy = hoverY_ * scaleY_ + offsetY_;
    float radius = currentStrokeWidth_ * 1.5f;
    int segments = 24;

    float r = ((currentColor_ >> 16) & 0xFF) / 255.0f;
    float g = ((currentColor_ >> 8) & 0xFF) / 255.0f;
    float b = (currentColor_ & 0xFF) / 255.0f;

    strokeVertexBuffer_.clear();
    for (int i = 0; i < segments; i++) {
        float a0 = (float)i / segments * 6.28318f;
        float a1 = (float)(i + 1) / segments * 6.28318f;

        strokeVertexBuffer_.insert(strokeVertexBuffer_.end(), {cx, cy, r, g, b, 0.5f});
        strokeVertexBuffer_.insert(strokeVertexBuffer_.end(), {cx + cosf(a0) * radius, cy + sinf(a0) * radius, r, g, b, 0.5f});
        strokeVertexBuffer_.insert(strokeVertexBuffer_.end(), {cx + cosf(a1) * radius, cy + sinf(a1) * radius, r, g, b, 0.5f});
    }

    glBindVertexArray(vao_);
    glBindBuffer(GL_ARRAY_BUFFER, vbo_);
    glBufferData(GL_ARRAY_BUFFER, strokeVertexBuffer_.size() * sizeof(float),
                 strokeVertexBuffer_.data(), GL_DYNAMIC_DRAW);

    glEnableVertexAttribArray(0);
    glVertexAttribPointer(0, 2, GL_FLOAT, GL_FALSE, 6 * sizeof(float), (void*)0);
    glEnableVertexAttribArray(1);
    glVertexAttribPointer(1, 4, GL_FLOAT, GL_FALSE, 6 * sizeof(float), (void*)(2 * sizeof(float)));

    glDrawArrays(GL_TRIANGLES, 0, strokeVertexBuffer_.size() / 6);
    glBindVertexArray(0);
}

void NativeRenderer::beginStroke(int toolType, uint32_t color, float strokeWidth) {
    std::lock_guard<std::mutex> lock(strokeMutex_);
    currentStroke_ = {};
    currentStroke_.toolType = toolType;
    currentStroke_.color = color;
    currentStroke_.strokeWidth = strokeWidth;
    kalmanPredictor_.reset();
}

void NativeRenderer::addStrokePoint(float x, float y, float pressure, float timestamp) {
    std::lock_guard<std::mutex> lock(strokeMutex_);
    StrokePoint p{x, y, pressure, timestamp, 0.0f};

    if (!currentStroke_.points.empty()) {
        p.velocity = computeVelocity(currentStroke_.points.back(), p);
    }

    currentStroke_.points.push_back(p);

    if (predictiveEnabled_) {
        kalmanPredictor_.update(x, y, timestamp);
    }
}

void NativeRenderer::endStroke() {
    std::lock_guard<std::mutex> lock(strokeMutex_);
    if (currentStroke_.points.size() >= 2) {
        completedStrokes_.push_back(currentStroke_);
    }
    currentStroke_.points.clear();
}

void NativeRenderer::cancelStroke() {
    std::lock_guard<std::mutex> lock(strokeMutex_);
    currentStroke_.points.clear();
}

void NativeRenderer::setPdfTexture(GLuint textureId, int width, int height) {
    pdfTexture_ = textureId;
    pdfTexWidth_ = width;
    pdfTexHeight_ = height;
}

void NativeRenderer::setTransform(float scale, float offsetX, float offsetY) {
    scaleX_ = scale;
    offsetY_ = offsetY;
    offsetX_ = offsetX;
}

void NativeRenderer::setAnnotationMode(bool enabled) {
    annotationMode_ = enabled;
}

void NativeRenderer::addCompletedStroke(const StrokeBatch& stroke) {
    std::lock_guard<std::mutex> lock(strokeMutex_);
    completedStrokes_.push_back(stroke);
}

void NativeRenderer::clearStrokes() {
    std::lock_guard<std::mutex> lock(strokeMutex_);
    completedStrokes_.clear();
}

void NativeRenderer::setStrokes(const std::vector<StrokeBatch>& strokes) {
    std::lock_guard<std::mutex> lock(strokeMutex_);
    completedStrokes_ = strokes;
}

void NativeRenderer::setHoverPosition(float x, float y, bool active) {
    hoverX_ = x;
    hoverY_ = y;
    hoverActive_ = active;
}

void NativeRenderer::setToolType(int toolType) { currentTool_ = toolType; }
void NativeRenderer::setStrokeColor(uint32_t color) { currentColor_ = color; }
void NativeRenderer::setStrokeWidth(float width) { currentStrokeWidth_ = width; }
int NativeRenderer::getStrokePointCount() const { return currentStroke_.points.size(); }
float NativeRenderer::getLastFrameTimeMs() const { return lastFrameTimeMs_; }

float NativeRenderer::computeVelocity(const StrokePoint& prev, const StrokePoint& curr) {
    float dx = curr.x - prev.x;
    float dy = curr.y - prev.y;
    float dt = curr.timestamp - prev.timestamp;
    if (dt < 0.001f) return 0.0f;
    return sqrtf(dx * dx + dy * dy) / dt;
}

float NativeRenderer::computeSmoothPressure(const std::vector<StrokePoint>& points, int index) {
    if (index <= 0 || index >= (int)points.size() - 1) {
        return points[index].pressure;
    }
    return points[index - 1].pressure * 0.25f +
           points[index].pressure * 0.5f +
           points[index + 1].pressure * 0.25f;
}

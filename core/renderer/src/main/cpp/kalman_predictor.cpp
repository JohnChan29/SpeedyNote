#include "kalman_predictor.h"
#include <cstring>
#include <algorithm>

KalmanPredictor::KalmanPredictor() : x_(0), y_(0), vx_(0), vy_(0), ax_(0), ay_(0),
    q_(0.01f), r_(0.1f), lastTimestamp_(0), initialized_(false) {
    memset(P_, 0, sizeof(P_));
    for (int i = 0; i < 9; i++) P_[i] = 1.0f;
}

void KalmanPredictor::reset() {
    std::lock_guard<std::mutex> lock(mutex_);
    x_ = y_ = vx_ = vy_ = ax_ = ay_ = 0;
    lastTimestamp_ = 0;
    initialized_ = false;
    memset(P_, 0, sizeof(P_));
    for (int i = 0; i < 9; i++) P_[i] = 1.0f;
}

void KalmanPredictor::update(float x, float y, float timestamp) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (!initialized_) {
        x_ = x; y_ = y;
        lastTimestamp_ = timestamp;
        initialized_ = true;
        return;
    }

    float dt = (timestamp - lastTimestamp_) / 1000.0f;
    if (dt < 0.001f) dt = 0.016f;
    lastTimestamp_ = timestamp;

    float predX = x_ + vx_ * dt + 0.5f * ax_ * dt * dt;
    float predY = y_ + vy_ * dt + 0.5f * ay_ * dt * dt;

    float innovationX = x - predX;
    float innovationY = y - predY;

    float alpha = 0.3f;
    vx_ = vx_ * (1 - alpha) + (innovationX / dt) * alpha;
    vy_ = vy_ * (1 - alpha) + (innovationY / dt) * alpha;

    float beta = 0.1f;
    ax_ = ax_ * (1 - beta) + ((innovationX / dt - vx_) / dt) * beta;
    ay_ = ay_ * (1 - beta) + ((innovationY / dt - vy_) / dt) * beta;

    ax_ = std::max(-5000.0f, std::min(5000.0f, ax_));
    ay_ = std::max(-5000.0f, std::min(5000.0f, ay_));

    x_ = predX + q_ * innovationX;
    y_ = predY + q_ * innovationY;
}

PredictedPoint KalmanPredictor::predict(float deltaTimeMs) {
    std::lock_guard<std::mutex> lock(mutex_);
    if (!initialized_) return {x_, y_, 0.0f};

    float dt = deltaTimeMs / 1000.0f;
    float predX = x_ + vx_ * dt + 0.5f * ax_ * dt * dt;
    float predY = y_ + vy_ * dt + 0.5f * ay_ * dt * dt;

    float speed = sqrtf(vx_ * vx_ + vy_ * vy_);
    float confidence = 1.0f / (1.0f + speed * 0.001f);

    return {predX, predY, confidence};
}

PredictedPoint KalmanPredictor::getCurrent() const {
    std::lock_guard<std::mutex> lock(mutex_);
    return {x_, y_, 1.0f};
}

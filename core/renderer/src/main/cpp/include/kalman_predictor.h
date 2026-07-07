#pragma once

#include <cmath>
#include <mutex>

struct PredictedPoint {
    float x, y;
    float confidence;
};

class KalmanPredictor {
public:
    KalmanPredictor();

    void reset();
    void update(float x, float y, float timestamp);
    PredictedPoint predict(float deltaTimeMs);
    PredictedPoint getCurrent() const;

    void setProcessNoise(float q) { q_ = q; }
    void setMeasurementNoise(float r) { r_ = r; }

private:
    float x_, y_;
    float vx_, vy_;
    float ax_, ay_;
    float P_[9];
    float q_;
    float r_;
    float lastTimestamp_;
    bool initialized_;
    mutable std::mutex mutex_;
};

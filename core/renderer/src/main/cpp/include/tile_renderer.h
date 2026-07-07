#pragma once

#include <jni.h>
#include <android/bitmap.h>
#include <vector>
#include <mutex>
#include <atomic>
#include <memory>
#include <functional>

struct TileData {
    int tileX, tileY;
    int tileWidth, tileHeight;
    std::vector<uint8_t> pixels;
    bool rendered = false;
};

class TileRenderer {
public:
    TileRenderer();
    ~TileRenderer();

    void configure(int pageWidth, int pageHeight, int viewportWidth, int viewportHeight,
                   float scale, float offsetX, float offsetY, int tileSize = 512);

    std::vector<TileData> getVisibleTiles() const;
    std::vector<TileData> getTilesToRender() const;
    void markTileRendered(int tileX, int tileY);

    void updateViewport(float scale, float offsetX, float offsetY, int viewportWidth, int viewportHeight);
    void reset();

    int getTileSize() const { return tileSize_; }
    int getTotalTilesX() const { return totalTilesX_; }
    int getTotalTilesY() const { return totalTilesY_; }
    int getRenderedCount() const { return renderedCount_; }

private:
    void computeVisibleRegion();

    int pageWidth_ = 0;
    int pageHeight_ = 0;
    int viewportWidth_ = 0;
    int viewportHeight_ = 0;
    float scale_ = 1.0f;
    float offsetX_ = 0.0f;
    float offsetY_ = 0.0f;
    int tileSize_ = 512;

    int totalTilesX_ = 0;
    int totalTilesY_ = 0;

    int visibleStartX_ = 0;
    int visibleStartY_ = 0;
    int visibleEndX_ = 0;
    int visibleEndY_ = 0;

    std::vector<std::vector<bool>> rendered_;
    std::atomic<int> renderedCount_{0};
    mutable std::mutex mutex_;
};

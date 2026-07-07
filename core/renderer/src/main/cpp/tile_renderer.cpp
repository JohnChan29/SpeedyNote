#include "tile_renderer.h"
#include <algorithm>
#include <cmath>

TileRenderer::TileRenderer() {}

TileRenderer::~TileRenderer() {}

void TileRenderer::configure(int pageWidth, int pageHeight, int viewportWidth, int viewportHeight,
                              float scale, float offsetX, float offsetY, int tileSize) {
    std::lock_guard<std::mutex> lock(mutex_);
    pageWidth_ = pageWidth;
    pageHeight_ = pageHeight;
    viewportWidth_ = viewportWidth;
    viewportHeight_ = viewportHeight;
    scale_ = scale;
    offsetX_ = offsetX;
    offsetY_ = offsetY;
    tileSize_ = tileSize;

    totalTilesX_ = (pageWidth_ + tileSize_ - 1) / tileSize_;
    totalTilesY_ = (pageHeight_ + tileSize_ - 1) / tileSize_;

    rendered_.assign(totalTilesY_, std::vector<bool>(totalTilesX_, false));
    renderedCount_ = 0;

    computeVisibleRegion();
}

void TileRenderer::computeVisibleRegion() {
    if (pageWidth_ <= 0 || pageHeight_ <= 0) return;

    float visibleLeft = -offsetX_ / scale_;
    float visibleTop = -offsetY_ / scale_;
    float visibleRight = visibleLeft + viewportWidth_ / scale_;
    float visibleBottom = visibleTop + viewportHeight_ / scale_;

    visibleStartX_ = std::max(0, (int)(visibleLeft / tileSize_) - 1);
    visibleStartY_ = std::max(0, (int)(visibleTop / tileSize_) - 1);
    visibleEndX_ = std::min(totalTilesX_ - 1, (int)(visibleRight / tileSize_) + 1);
    visibleEndY_ = std::min(totalTilesY_ - 1, (int)(visibleBottom / tileSize_) + 1);
}

std::vector<TileData> TileRenderer::getVisibleTiles() const {
    std::lock_guard<std::mutex> lock(mutex_);
    std::vector<TileData> tiles;
    for (int ty = visibleStartY_; ty <= visibleEndY_; ty++) {
        for (int tx = visibleStartX_; tx <= visibleEndX_; tx++) {
            if (tx >= 0 && tx < totalTilesX_ && ty >= 0 && ty < totalTilesY_) {
                TileData tile;
                tile.tileX = tx * tileSize_;
                tile.tileY = ty * tileSize_;
                tile.tileWidth = std::min(tileSize_, pageWidth_ - tile.tileX);
                tile.tileHeight = std::min(tileSize_, pageHeight_ - tile.tileY);
                tile.rendered = rendered_[ty][tx];
                tiles.push_back(tile);
            }
        }
    }
    return tiles;
}

std::vector<TileData> TileRenderer::getTilesToRender() const {
    std::lock_guard<std::mutex> lock(mutex_);
    std::vector<TileData> tiles;
    for (int ty = visibleStartY_; ty <= visibleEndY_; ty++) {
        for (int tx = visibleStartX_; tx <= visibleEndX_; tx++) {
            if (tx >= 0 && tx < totalTilesX_ && ty >= 0 && ty < totalTilesY_ && !rendered_[ty][tx]) {
                TileData tile;
                tile.tileX = tx * tileSize_;
                tile.tileY = ty * tileSize_;
                tile.tileWidth = std::min(tileSize_, pageWidth_ - tile.tileX);
                tile.tileHeight = std::min(tileSize_, pageHeight_ - tile.tileY);
                tiles.push_back(tile);
            }
        }
    }
    return tiles;
}

void TileRenderer::markTileRendered(int tileX, int tileY) {
    std::lock_guard<std::mutex> lock(mutex_);
    int tx = tileX / tileSize_;
    int ty = tileY / tileSize_;
    if (tx >= 0 && tx < totalTilesX_ && ty >= 0 && ty < totalTilesY_) {
        if (!rendered_[ty][tx]) {
            rendered_[ty][tx] = true;
            renderedCount_++;
        }
    }
}

void TileRenderer::updateViewport(float scale, float offsetX, float offsetY, int viewportWidth, int viewportHeight) {
    std::lock_guard<std::mutex> lock(mutex_);
    scale_ = scale;
    offsetX_ = offsetX;
    offsetY_ = offsetY;
    viewportWidth_ = viewportWidth;
    viewportHeight_ = viewportHeight;
    computeVisibleRegion();
}

void TileRenderer::reset() {
    std::lock_guard<std::mutex> lock(mutex_);
    for (auto& row : rendered_) std::fill(row.begin(), row.end(), false);
    renderedCount_ = 0;
}

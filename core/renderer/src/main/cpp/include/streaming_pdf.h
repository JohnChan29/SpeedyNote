#pragma once

#include <jni.h>
#include <android/bitmap.h>
#include <android/log.h>
#include <vector>
#include <memory>
#include <mutex>
#include <unordered_map>
#include <queue>
#include <list>
#include <thread>
#include <condition_variable>
#include <functional>
#include <atomic>

#define TAG "StreamingPdf"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

struct PageInfo {
    int width;
    int height;
    int index;
};

struct TileInfo {
    int tileX;
    int tileY;
    int tileWidth;
    int tileHeight;
    int pageIndex;
};

class StreamingPdfDocument {
public:
    StreamingPdfDocument(int fd, size_t fileSize);
    ~StreamingPdfDocument();

    int getPageCount() const;
    PageInfo getPageInfo(int pageIndex) const;

    void renderPage(int pageIndex, AndroidBitmapInfo* info, void* pixels, int width, int height);
    void renderPageTiled(int pageIndex, int tileX, int tileY, int tileWidth, int tileHeight,
                         AndroidBitmapInfo* info, void* pixels, int outputWidth, int outputHeight);

    void renderPageLowQuality(int pageIndex, AndroidBitmapInfo* info, void* pixels, int width, int height);
    void renderPageHighQuality(int pageIndex, AndroidBitmapInfo* info, void* pixels, int width, int height);

    void preloadPages(int startPage, int count);
    void cancelPreload();

    bool isPageCached(int pageIndex) const;
    int getCacheSize() const;
    int getCacheUsed() const;
    void setCacheSize(int maxPages);

    std::vector<int> searchText(int pageIndex, const char* query);

private:
    void* document_;
    void* fileMapping_;
    size_t fileSize_;
    int fd_;

    mutable std::mutex documentMutex_;
    mutable std::mutex cacheMutex_;

    struct CachedPage {
        std::vector<uint8_t> data;
        int width;
        int height;
    };

    using LruList = std::list<std::pair<int, std::shared_ptr<CachedPage>>>;
    LruList lruList_;
    std::unordered_map<int, LruList::iterator> pageCache_;
    int maxCachePages_ = 20;

    std::thread preloadThread_;
    std::atomic<bool> preloadRunning_{false};
    std::queue<int> preloadQueue_;
    std::mutex preloadMutex_;
    std::condition_variable preloadCondition_;

    void preloadWorker();
    void evictLeastRecentlyUsed();
    void touchCache(int pageIndex);
    std::shared_ptr<CachedPage> getCachedPage(int pageIndex);
    void cachePage(int pageIndex, const std::vector<uint8_t>& data, int width, int height);
    PageInfo getPageInfoUnlocked(int pageIndex) const;
};

#pragma once

#include <jni.h>
#include <android/bitmap.h>
#include <android/log.h>
#include <vector>
#include <memory>
#include <mutex>
#include <unordered_map>

#define TAG "PdfRenderer"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, TAG, __VA_ARGS__)

struct PageInfo {
    int width;
    int height;
    int index;
};

class PdfDocument {
public:
    PdfDocument(int fd);
    ~PdfDocument();

    int getPageCount() const;
    PageInfo getPageInfo(int pageIndex) const;
    void renderPage(int pageIndex, AndroidBitmapInfo* info, void* pixels, int width, int height);
    void renderPageRegion(int pageIndex, AndroidBitmapInfo* info, void* pixels,
                          int regionLeft, int regionTop, int regionRight, int regionBottom,
                          int width, int height);
    std::vector<int> searchText(int pageIndex, const char* query);

private:
    void* document_;
    mutable std::mutex mutex_;
};

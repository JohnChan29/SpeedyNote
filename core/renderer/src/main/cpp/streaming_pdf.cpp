#include "streaming_pdf.h"
#include "include/thread_pool.h"
#include <sys/mman.h>
#include <sys/stat.h>
#include <unistd.h>
#include <fcntl.h>
#include <cstring>
#include <algorithm>
#include <fpdfview.h>

static bool g_pdfium_initialized = false;
static std::once_flag g_pdfium_init_flag;

static void initPdfium() {
    std::call_once(g_pdfium_init_flag, [] {
        FPDF_LIBRARY_CONFIG config;
        memset(&config, 0, sizeof(config));
        config.version = 2;
        config.m_pPlatform = "Android";
        config.m_pUserFontPath = nullptr;
        config.m_nUserFontManager = 0;
        config.m_pFormFillEnvironment = nullptr;
        FPDF_InitLibraryWithConfig(&config);
        g_pdfium_initialized = true;
    });
}

StreamingPdfDocument::StreamingPdfDocument(int fd, size_t fileSize)
    : fd_(fd), fileSize_(fileSize), document_(nullptr), fileMapping_(nullptr) {
    initPdfium();

    fileMapping_ = mmap(nullptr, fileSize, PROT_READ, MAP_PRIVATE, fd, 0);
    if (fileMapping_ == MAP_FAILED) {
        LOGE("mmap failed, falling back to fd-based loading");
        fileMapping_ = nullptr;
    }

    FPDF_FILEACCESS file_access;
    memset(&file_access, 0, sizeof(file_access));
    file_access.m_pUserData = reinterpret_cast<void*>(static_cast<intptr_t>(fd));
    file_access.m_FileLen = fileSize;
    file_access.m_GetBlock = [](void* p, unsigned long pos, unsigned char* buf, unsigned long size) -> int {
        int fd = static_cast<int>(reinterpret_cast<intptr_t>(p));
        ssize_t bytesRead = pread(fd, buf, size, pos);
        return bytesRead > 0 ? static_cast<int>(bytesRead) : 0;
    };

    document_ = FPDF_LoadDocument(nullptr, &file_access);
    if (!document_) {
        LOGE("Failed to load PDF document");
        return;
    }

    decodePool_ = std::make_unique<ThreadPool>(4);
    preloadThread_ = std::thread(&StreamingPdfDocument::preloadWorker, this);
}

StreamingPdfDocument::~StreamingPdfDocument() {
    preloadRunning_ = false;
    preloadCondition_.notify_all();
    if (preloadThread_.joinable()) preloadThread_.join();
    if (decodePool_) decodePool_->shutdown();

    if (document_) FPDF_CloseDocument(static_cast<FPDF_DOCUMENT>(document_));
    if (fileMapping_ && fileMapping_ != MAP_FAILED) munmap(fileMapping_, fileSize_);
    {
        std::lock_guard<std::mutex> lock(cacheMutex_);
        pageCache_.clear();
        lruList_.clear();
    }
}

int StreamingPdfDocument::getPageCount() const {
    std::lock_guard<std::mutex> lock(documentMutex_);
    return document_ ? FPDF_GetPageCount(static_cast<FPDF_DOCUMENT>(document_)) : 0;
}

PageInfo StreamingPdfDocument::getPageInfoUnlocked(int pageIndex) const {
    FPDF_PAGE page = FPDF_LoadPage(static_cast<FPDF_DOCUMENT>(document_), pageIndex);
    if (!page) return {0, 0, pageIndex};
    double width = FPDF_GetPageWidth(page);
    double height = FPDF_GetPageHeight(page);
    FPDF_ClosePage(page);
    return { static_cast<int>(width * 72.0 / 25.4), static_cast<int>(height * 72.0 / 25.4), pageIndex };
}

PageInfo StreamingPdfDocument::getPageInfo(int pageIndex) const {
    std::lock_guard<std::mutex> lock(documentMutex_);
    return getPageInfoUnlocked(pageIndex);
}

void StreamingPdfDocument::renderPage(int pageIndex, AndroidBitmapInfo* info,
                                       void* pixels, int width, int height) {
    auto cached = getCachedPage(pageIndex);
    if (cached && cached->width == width && cached->height == height) {
        memcpy(pixels, cached->data.data(), cached->data.size());
        return;
    }

    std::lock_guard<std::mutex> lock(documentMutex_);
    FPDF_PAGE page = FPDF_LoadPage(static_cast<FPDF_DOCUMENT>(document_), pageIndex);
    if (!page) return;

    FPDF_BITMAP bitmap = FPDFBitmap_Create(width, height, 0);
    FPDFBitmap_FillRect(bitmap, 0, 0, width, height, 0xFFFFFFFF);
    FPDF_RenderPageBitmap(bitmap, page, 0, 0, width, height, 0, FPDF_ANNOT | FPDF_PRINTING);

    void* buffer = FPDFBitmap_GetBuffer(bitmap);
    int stride = FPDFBitmap_GetStride(bitmap);
    int copyWidth = width * 4;
    if (stride < copyWidth) copyWidth = stride;

    auto* dst = static_cast<uint8_t*>(pixels);
    auto* src = static_cast<uint8_t*>(buffer);
    for (int y = 0; y < height; y++) {
        memcpy(dst + y * info->stride, src + y * stride, copyWidth);
    }

    std::vector<uint8_t> cacheData(width * height * 4);
    for (int y = 0; y < height; y++) {
        memcpy(cacheData.data() + y * width * 4, src + y * stride, copyWidth);
    }
    cachePage(pageIndex, cacheData, width, height);

    FPDFBitmap_Destroy(bitmap);
    FPDF_ClosePage(page);
}

void StreamingPdfDocument::renderPageTiled(int pageIndex, int tileX, int tileY,
                                            int tileWidth, int tileHeight,
                                            AndroidBitmapInfo* info, void* pixels,
                                            int outputWidth, int outputHeight) {
    std::lock_guard<std::mutex> lock(documentMutex_);
    FPDF_PAGE page = FPDF_LoadPage(static_cast<FPDF_DOCUMENT>(document_), pageIndex);
    if (!page) return;

    FPDF_BITMAP bitmap = FPDFBitmap_Create(outputWidth, outputHeight, 0);
    FPDFBitmap_FillRect(bitmap, 0, 0, outputWidth, outputHeight, 0xFFFFFFFF);
    FPDF_RenderPageBitmap(bitmap, page, -tileX, -tileY, outputWidth + tileX, outputHeight + tileY, 0, FPDF_ANNOT | FPDF_PRINTING);

    void* buffer = FPDFBitmap_GetBuffer(bitmap);
    int stride = FPDFBitmap_GetStride(bitmap);
    int copyWidth = outputWidth * 4;
    if (stride < copyWidth) copyWidth = stride;

    auto* dst = static_cast<uint8_t*>(pixels);
    auto* src = static_cast<uint8_t*>(buffer);
    for (int y = 0; y < outputHeight; y++) {
        memcpy(dst + y * info->stride, src + y * stride, copyWidth);
    }

    FPDFBitmap_Destroy(bitmap);
    FPDF_ClosePage(page);
}

void StreamingPdfDocument::renderPageLowQuality(int pageIndex, AndroidBitmapInfo* info,
                                                  void* pixels, int width, int height) {
    int lowWidth = width / 4;
    int lowHeight = height / 4;
    if (lowWidth < 1) lowWidth = 1;
    if (lowHeight < 1) lowHeight = 1;

    std::lock_guard<std::mutex> lock(documentMutex_);
    FPDF_PAGE page = FPDF_LoadPage(static_cast<FPDF_DOCUMENT>(document_), pageIndex);
    if (!page) return;

    FPDF_BITMAP bitmap = FPDFBitmap_Create(lowWidth, lowHeight, 0);
    FPDFBitmap_FillRect(bitmap, 0, 0, lowWidth, lowHeight, 0xFFFFFFFF);
    FPDF_RenderPageBitmap(bitmap, page, 0, 0, lowWidth, lowHeight, 0, FPDF_ANNOT);

    void* buffer = FPDFBitmap_GetBuffer(bitmap);
    int srcStride = FPDFBitmap_GetStride(bitmap);
    auto* dst = static_cast<uint8_t*>(pixels);
    auto* src = static_cast<uint8_t*>(buffer);

    for (int sy = 0; sy < lowHeight; sy++) {
        int dy = sy * 4;
        if (dy >= height) break;
        for (int sx = 0; sx < lowWidth; sx++) {
            int dx = sx * 4;
            if (dx >= width) break;
            uint32_t pixel;
            memcpy(&pixel, src + sy * srcStride + sx * 4, 4);
            for (int fy = 0; fy < 4 && dy + fy < height; fy++) {
                for (int fx = 0; fx < 4 && dx + fx < width; fx++) {
                    memcpy(dst + (dy + fy) * info->stride + (dx + fx) * 4, &pixel, 4);
                }
            }
        }
    }

    FPDFBitmap_Destroy(bitmap);
    FPDF_ClosePage(page);
}

void StreamingPdfDocument::renderPageHighQuality(int pageIndex, AndroidBitmapInfo* info,
                                                   void* pixels, int width, int height) {
    renderPage(pageIndex, info, pixels, width, height);
}

void StreamingPdfDocument::preloadPages(int startPage, int count) {
    {
        std::lock_guard<std::mutex> lock(preloadMutex_);
        while (!preloadQueue_.empty()) preloadQueue_.pop();
        for (int i = startPage; i < startPage + count && i < getPageCount(); i++) {
            preloadQueue_.push(i);
        }
    }
    preloadRunning_ = true;
    preloadCondition_.notify_all();
}

void StreamingPdfDocument::cancelPreload() {
    preloadRunning_ = false;
    std::lock_guard<std::mutex> lock(preloadMutex_);
    while (!preloadQueue_.empty()) preloadQueue_.pop();
}

void StreamingPdfDocument::preloadWorker() {
    while (true) {
        std::vector<int> pagesToLoad;
        {
            std::unique_lock<std::mutex> lock(preloadMutex_);
            preloadCondition_.wait(lock, [this] {
                return !preloadQueue_.empty() || !preloadRunning_;
            });
            if (!preloadRunning_ && preloadQueue_.empty()) break;
            while (!preloadQueue_.empty() && preloadRunning_) {
                pagesToLoad.push_back(preloadQueue_.front());
                preloadQueue_.pop();
            }
        }

        std::vector<std::future<void>> futures;
        for (int pageIndex : pagesToLoad) {
            if (!preloadRunning_) break;
            if (!isPageCached(pageIndex)) {
                futures.push_back(decodePool_->submit([this, pageIndex] {
                    PageInfo info;
                    {
                        std::lock_guard<std::mutex> lock(documentMutex_);
                        if (!document_) return;
                        info = getPageInfoUnlocked(pageIndex);
                    }
                    if (info.width <= 0 || info.height <= 0) return;

                    int scale = std::min(2048 / std::max(info.width, info.height), 2);
                    if (scale < 1) scale = 1;
                    int renderW = info.width * scale;
                    int renderH = info.height * scale;
                    std::vector<uint8_t> data(renderW * renderH * 4);

                    {
                        std::lock_guard<std::mutex> lock(documentMutex_);
                        FPDF_PAGE page = FPDF_LoadPage(static_cast<FPDF_DOCUMENT>(document_), pageIndex);
                        if (!page) return;
                        FPDF_BITMAP bitmap = FPDFBitmap_Create(renderW, renderH, 0);
                        FPDFBitmap_FillRect(bitmap, 0, 0, renderW, renderH, 0xFFFFFFFF);
                        FPDF_RenderPageBitmap(bitmap, page, 0, 0, renderW, renderH, 0, FPDF_ANNOT);
                        void* buffer = FPDFBitmap_GetBuffer(bitmap);
                        int stride = FPDFBitmap_GetStride(bitmap);
                        int copyWidth = renderW * 4;
                        if (stride < copyWidth) copyWidth = stride;
                        for (int y = 0; y < renderH; y++) {
                            memcpy(data.data() + y * renderW * 4, static_cast<uint8_t*>(buffer) + y * stride, copyWidth);
                        }
                        FPDFBitmap_Destroy(bitmap);
                        FPDF_ClosePage(page);
                    }
                    cachePage(pageIndex, data, renderW, renderH);
                }));
            }
        }
        for (auto& f : futures) { if (f.valid()) f.get(); }
    }
}

bool StreamingPdfDocument::isPageCached(int pageIndex) const {
    std::lock_guard<std::mutex> lock(cacheMutex_);
    return pageCache_.find(pageIndex) != pageCache_.end();
}

int StreamingPdfDocument::getCacheSize() const {
    std::lock_guard<std::mutex> lock(cacheMutex_);
    return maxCachePages_;
}

int StreamingPdfDocument::getCacheUsed() const {
    std::lock_guard<std::mutex> lock(cacheMutex_);
    return pageCache_.size();
}

void StreamingPdfDocument::setCacheSize(int maxPages) {
    std::lock_guard<std::mutex> lock(cacheMutex_);
    maxCachePages_ = maxPages;
    evictLeastRecentlyUsed();
}

std::shared_ptr<StreamingPdfDocument::CachedPage> StreamingPdfDocument::getCachedPage(int pageIndex) {
    std::lock_guard<std::mutex> lock(cacheMutex_);
    auto it = pageCache_.find(pageIndex);
    if (it != pageCache_.end()) {
        lruList_.splice(lruList_.begin(), lruList_, it->second);
        return it->second->second;
    }
    return nullptr;
}

void StreamingPdfDocument::touchCache(int pageIndex) {
    auto it = pageCache_.find(pageIndex);
    if (it != pageCache_.end()) {
        lruList_.splice(lruList_.begin(), lruList_, it->second);
    }
}

void StreamingPdfDocument::cachePage(int pageIndex, const std::vector<uint8_t>& data,
                                      int width, int height) {
    std::lock_guard<std::mutex> lock(cacheMutex_);
    auto cached = std::make_shared<CachedPage>();
    cached->data = data;
    cached->width = width;
    cached->height = height;

    auto existing = pageCache_.find(pageIndex);
    if (existing != pageCache_.end()) {
        lruList_.erase(existing->second);
        pageCache_.erase(existing);
    }

    lruList_.emplace_front(pageIndex, cached);
    pageCache_[pageIndex] = lruList_.begin();
    evictLeastRecentlyUsed();
}

void StreamingPdfDocument::evictLeastRecentlyUsed() {
    while ((int)pageCache_.size() > maxCachePages_ && !lruList_.empty()) {
        auto& back = lruList_.back();
        pageCache_.erase(back.first);
        lruList_.pop_back();
    }
}

std::vector<int> StreamingPdfDocument::searchText(int pageIndex, const char* query) {
    std::lock_guard<std::mutex> lock(documentMutex_);
    std::vector<int> results;
    FPDF_PAGE page = FPDF_LoadPage(static_cast<FPDF_DOCUMENT>(document_), pageIndex);
    if (!page) return results;

    FPDF_TEXTPAGE textPage = FPDFText_LoadPage(page);
    if (!textPage) { FPDF_ClosePage(page); return results; }

    int len = FPDFText_CountChars(textPage);
    if (len <= 0) { FPDFText_ClosePage(textPage); FPDF_ClosePage(page); return results; }

    std::vector<wchar_t> text(len + 1);
    FPDFText_GetUnicodeText(textPage, text.data(), len);

    std::wstring haystack(text.data(), len);
    std::wstring needle(query, query + strlen(query));

    size_t pos = 0;
    while ((pos = haystack.find(needle, pos)) != std::wstring::npos) {
        double left, top, right, bottom;
        if (FPDFText_GetCharBox(textPage, pos, &left, &top, &right, &bottom)) {
            results.push_back(static_cast<int>(left));
            results.push_back(static_cast<int>(top));
            results.push_back(static_cast<int>(right));
            results.push_back(static_cast<int>(bottom));
        }
        pos += needle.length();
    }

    FPDFText_ClosePage(textPage);
    FPDF_ClosePage(page);
    return results;
}

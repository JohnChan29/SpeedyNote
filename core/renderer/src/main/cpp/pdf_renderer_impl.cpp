#include "pdf_renderer.h"
#include <cstring>
#include <cmath>

// PDFium forward declarations
extern "C" {
#include <fpdfview.h>
}

static bool g_initialized = false;

PdfDocument::PdfDocument(int fd) : document_(nullptr) {
    if (!g_initialized) {
        FPDF_LIBRARY_CONFIG config;
        memset(&config, 0, sizeof(config));
        config.version = 2;
        config.m_pPlatform = "Android";
        config.m_pUserFontPath = nullptr;
        config.m_nUserFontManager = 0;
        config.m_pFormFillEnvironment = nullptr;

        FPDF_InitLibraryWithConfig(&config);
        g_initialized = true;
    }

    FPDF_FILEACCESS file_access;
    memset(&file_access, 0, sizeof(file_access));
    file_access.m_pUserData = reinterpret_cast<void*>(static_cast<intptr_t>(fd));
    file_access.m_FileLen = lseek(fd, 0, SEEK_END);
    lseek(fd, 0, SEEK_SET);

    // Use FPDF_LoadDocument with custom file access
    document_ = FPDF_LoadDocument(nullptr, nullptr);
    if (!document_) {
        throw std::runtime_error("Failed to load PDF document");
    }
}

PdfDocument::~PdfDocument() {
    if (document_) {
        FPDF_CloseDocument(static_cast<FPDF_DOCUMENT>(document_));
    }
}

int PdfDocument::getPageCount() const {
    std::lock_guard<std::mutex> lock(mutex_);
    return FPDF_GetPageCount(static_cast<FPDF_DOCUMENT>(document_));
}

PageInfo PdfDocument::getPageInfo(int pageIndex) const {
    std::lock_guard<std::mutex> lock(mutex_);
    FPDF_PAGE page = FPDF_LoadPage(static_cast<FPDF_DOCUMENT>(document_), pageIndex);
    if (!page) {
        return {0, 0, pageIndex};
    }

    double width = FPDF_GetPageWidth(page);
    double height = FPDF_GetPageHeight(page);
    FPDF_ClosePage(page);

    return {
        static_cast<int>(width * 72.0 / 25.4), // Convert mm to pixels at 72 DPI
        static_cast<int>(height * 72.0 / 25.4),
        pageIndex
    };
}

void PdfDocument::renderPage(int pageIndex, AndroidBitmapInfo* info, void* pixels,
                              int width, int height) {
    std::lock_guard<std::mutex> lock(mutex_);

    FPDF_PAGE page = FPDF_LoadPage(static_cast<FPDF_DOCUMENT>(document_), pageIndex);
    if (!page) {
        LOGE("Failed to load page %d", pageIndex);
        return;
    }

    FPDF_BITMAP bitmap = FPDFBitmap_Create(width, height, 0);
    FPDFBitmap_FillRect(bitmap, 0, 0, width, height, 0xFFFFFFFF);

    FPDF_RenderPageBitmap(bitmap, page, 0, 0, width, height, 0, FPDF_ANNOT | FPDF_PRINTING);

    // Copy to Android bitmap
    void* buffer = FPDFBitmap_GetBuffer(bitmap);
    int stride = FPDFBitmap_GetStride(bitmap);

    auto* dst = static_cast<uint8_t*>(pixels);
    auto* src = static_cast<uint8_t*>(buffer);

    for (int y = 0; y < height; y++) {
        memcpy(dst + y * info->stride, src + y * stride, width * 4);
    }

    FPDFBitmap_Destroy(bitmap);
    FPDF_ClosePage(page);
}

void PdfDocument::renderPageRegion(int pageIndex, AndroidBitmapInfo* info, void* pixels,
                                    int regionLeft, int regionTop, int regionRight, int regionBottom,
                                    int width, int height) {
    std::lock_guard<std::mutex> lock(mutex_);

    FPDF_PAGE page = FPDF_LoadPage(static_cast<FPDF_DOCUMENT>(document_), pageIndex);
    if (!page) return;

    FPDF_BITMAP bitmap = FPDFBitmap_Create(width, height, 0);
    FPDFBitmap_FillRect(bitmap, 0, 0, width, height, 0xFFFFFFFF);

    FPDF_RenderPageBitmap(bitmap, page,
                          -regionLeft, -regionTop,
                          width + regionLeft, height + regionTop,
                          0, FPDF_ANNOT | FPDF_PRINTING);

    void* buffer = FPDFBitmap_GetBuffer(bitmap);
    int stride = FPDFBitmap_GetStride(bitmap);

    auto* dst = static_cast<uint8_t*>(pixels);
    auto* src = static_cast<uint8_t*>(buffer);

    for (int y = 0; y < height; y++) {
        memcpy(dst + y * info->stride, src + y * stride, width * 4);
    }

    FPDFBitmap_Destroy(bitmap);
    FPDF_ClosePage(page);
}

std::vector<int> PdfDocument::searchText(int pageIndex, const char* query) {
    std::lock_guard<std::mutex> lock(mutex_);
    std::vector<int> results;

    FPDF_PAGE page = FPDF_LoadPage(static_cast<FPDF_DOCUMENT>(document_), pageIndex);
    if (!page) return results;

    FPDF_TEXTPAGE textPage = FPDFText_LoadPage(page);
    if (!textPage) {
        FPDF_ClosePage(page);
        return results;
    }

    int len = FPDFText_CountChars(textPage);
    wchar_t* text = new wchar_t[len + 1];
    FPDFText_GetUnicodeText(textPage, text, len);

    std::wstring haystack(text, len);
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

    delete[] text;
    FPDFText_ClosePage(textPage);
    FPDF_ClosePage(page);

    return results;
}

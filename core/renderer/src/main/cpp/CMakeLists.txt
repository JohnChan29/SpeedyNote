cmake_minimum_required(VERSION 3.22.1)
project("pdf_renderer" LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

find_library(log-lib log)
find_library(android-lib android)
find_library(EGL-lib EGL)
find_library(GLESv3-lib GLESv3)

add_library(pdf_renderer SHARED
    pdf_renderer.cpp
    native_renderer.cpp
    streaming_pdf.cpp
    streaming_pdf_jni.cpp
    jni_bridge.cpp
    zero_copy.cpp
    kalman_predictor.cpp
    thread_pool.cpp
    tile_renderer.cpp
)

target_include_directories(pdf_renderer PRIVATE
    ${CMAKE_CURRENT_SOURCE_DIR}/include
)

target_link_libraries(pdf_renderer
    ${log-lib}
    ${android-lib}
    ${EGL-lib}
    ${GLESv3-lib}
    jnigraphics
)

target_compile_options(pdf_renderer PRIVATE
    -O3
    -ffast-math
    -flto
    -march=armv8-a
    -mtune=cortex-a76
    -mfpu=neon
    -Wall
    -Wextra
)

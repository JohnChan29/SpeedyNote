#pragma once

#include <cstdint>
#include <arm_neon.h>

namespace NeonOps {

inline void alphaBlendRow(uint32_t* dst, const uint32_t* src, int count) {
    int i = 0;
    for (; i + 4 <= count; i += 4) {
        uint32x4_t srcPixel = vld1q_u32(src + i);
        uint32x4_t dstPixel = vld1q_u32(dst + i);

        uint8x16_t src8 = vreinterpretq_u8_u32(srcPixel);
        uint8x16_t dst8 = vreinterpretq_u8_u32(dstPixel);

        uint16x8_t srcAlpha = vmovl_u8(vget_high_u8(src8));
        uint16x8_t dstAlpha = vmovl_u8(vget_low_u8(vreinterpretq_u8_u32(vshrq_n_u32(dstPixel, 24))));

        uint16x8_t oneMinusAlpha = vsubq_u16(vdupq_n_u16(255), srcAlpha);

        uint16x8_t srcR = vmovl_u8(vget_low_u8(src8));
        uint16x8_t srcG = vmovl_u8(vget_high_u8(vreinterpretq_u8_u32(vshrq_n_u32(srcPixel, 8))));
        uint16x8_t srcB = vmovl_u8(vget_low_u8(vreinterpretq_u8_u32(vshrq_n_u32(srcPixel, 16))));

        uint16x8_t dstR = vmovl_u8(vget_low_u8(dst8));
        uint16x8_t dstG = vmovl_u8(vget_high_u8(dst8));
        uint16x8_t dstB = vmovl_u8(vget_low_u8(vreinterpretq_u8_u32(vshrq_n_u32(dstPixel, 16))));

        uint16x8_t outR = vaddq_u16(vmulq_u16(srcR, srcAlpha), vmulq_u16(dstR, oneMinusAlpha));
        uint16x8_t outG = vaddq_u16(vmulq_u16(srcG, srcAlpha), vmulq_u16(dstG, oneMinusAlpha));
        uint16x8_t outB = vaddq_u16(vmulq_u16(srcB, srcAlpha), vmulq_u16(dstB, oneMinusAlpha));

        uint8x8_t outR8 = vshrn_n_u16(outR, 8);
        uint8x8_t outG8 = vshrn_n_u16(outG, 8);
        uint8x8_t outB8 = vshrn_n_u16(outB, 8);
        uint8x8_t outA8 = vdup_n_u8(255);

        uint8x16x2_t result;
        result.val[0] = vcombine_u8(outR8, outG8);
        result.val[1] = vcombine_u8(outB8, outA8);
        uint32x4_t out = vreinterpretq_u32_u8(vqtbl2_u8(result, vcreate_u8(
            0x0004080C0105090D02060A0E03070B0Full)));

        vst1q_u32(dst + i, out);
    }
    for (; i < count; i++) {
        uint8_t sa = (src[i] >> 24);
        uint8_t da = 255 - sa;
        uint8_t sr = (src[i] >> 0) & 0xFF;
        uint8_t sg = (src[i] >> 8) & 0xFF;
        uint8_t sb = (src[i] >> 16) & 0xFF;
        uint8_t dr = (dst[i] >> 0) & 0xFF;
        uint8_t dg = (dst[i] >> 8) & 0xFF;
        uint8_t db = (dst[i] >> 16) & 0xFF;
        dst[i] = ((sr * sa + dr * da) >> 8) |
                 (((sg * sa + dg * da) >> 8) << 8) |
                 (((sb * sa + db * da) >> 8) << 16) |
                 (0xFF << 24);
    }
}

inline void applyPressureRow(uint32_t* pixels, int count, float pressure) {
    float32x4_t pVec = vdupq_n_f32(pressure);
    float32x4_t minA = vdupq_n_f32(100.0f);
    float32x4_t maxA = vdupq_n_f32(255.0f);
    float32x4_t scale = vmlaq_f32(minA, pVec, vdupq_n_f32(155.0f));

    int i = 0;
    for (; i + 4 <= count; i += 4) {
        uint32x4_t pixel = vld1q_u32(pixels + i);
        float32x4_t alpha = vcvtq_f32_u32(vshrq_n_u32(pixel, 24));
        alpha = vminq_f32(vmaxq_f32(scale, minA), maxA);
        uint32x4_t newAlpha = vcvtq_u32_f32(alpha);
        uint32x4_t mask = vdupq_n_u32(0x00FFFFFF);
        uint32x4_t result = vorrq_u32(vandq_u32(pixel, mask), vshlq_n_u32(newAlpha, 24));
        vst1q_u32(pixels + i, result);
    }
    for (; i < count; i++) {
        uint8_t a = (uint8_t)(100.0f + pressure * 155.0f);
        a = (a < 100) ? 100 : (a > 255 ? 255 : a);
        pixels[i] = (pixels[i] & 0x00FFFFFF) | (a << 24);
    }
}

inline void downscale4x(const uint32_t* src, uint32_t* dst, int srcW, int srcH) {
    int dstW = srcW / 4;
    int dstH = srcH / 4;
    for (int dy = 0; dy < dstH; dy++) {
        for (int dx = 0; dx < dstW; dx++) {
            int sx = dx * 4;
            int sy = dy * 4;
            uint32x4_t sum = vdupq_n_u32(0);
            for (int fy = 0; fy < 4; fy++) {
                uint32x4_t row = vld1q_u32(src + (sy + fy) * srcW + sx);
                sum = vaddq_u32(sum, row);
            }
            uint32_t avg = vaddvq_u32(sum) / 16;
            dst[dy * dstW + dx] = avg;
        }
    }
}

} // namespace NeonOps

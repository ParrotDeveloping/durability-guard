package com.yukasu.duraguard;

/** Küçük renk yardımcıları. RGB: 0xRRGGBB, ARGB: 0xAARRGGBB. */
public final class Col {
    private Col() {}

    public static int argb(int rgb, float alpha) {
        return Math.round(Math.clamp(alpha, 0f, 1f) * 255f) << 24 | rgb & 0xFFFFFF;
    }

    public static int mulAlpha(int argb, float m) {
        return argb(argb, (argb >>> 24) / 255f * m);
    }

    public static int mix(int a, int b, float t) {
        t = Math.clamp(t, 0f, 1f);
        int r = 0;
        for (int s = 0; s <= 24; s += 8) {
            int ca = a >>> s & 255, cb = b >>> s & 255;
            r |= Math.round(ca + (cb - ca) * t) << s;
        }
        return r;
    }

    /** h, s, v: 0..1 */
    public static int hsv(float h, float s, float v) {
        h = (h - (float) Math.floor(h)) * 6f;
        float r = Math.clamp(Math.abs(h - 3f) - 1f, 0f, 1f);
        float g = Math.clamp(2f - Math.abs(h - 2f), 0f, 1f);
        float b = Math.clamp(2f - Math.abs(h - 4f), 0f, 1f);
        int ir = Math.round((1f + (r - 1f) * s) * v * 255f);
        int ig = Math.round((1f + (g - 1f) * s) * v * 255f);
        int ib = Math.round((1f + (b - 1f) * s) * v * 255f);
        return ir << 16 | ig << 8 | ib;
    }

    public static float[] toHsv(int rgb) {
        float r = (rgb >> 16 & 255) / 255f, g = (rgb >> 8 & 255) / 255f, b = (rgb & 255) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
        float h = 0f;
        if (d > 0f) {
            if (max == r) h = (g - b) / d;
            else if (max == g) h = (b - r) / d + 2f;
            else h = (r - g) / d + 4f;
            h /= 6f;
            if (h < 0f) h += 1f;
        }
        return new float[] {h, max == 0f ? 0f : d / max, max};
    }
}

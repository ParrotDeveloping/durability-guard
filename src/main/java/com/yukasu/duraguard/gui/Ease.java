package com.yukasu.duraguard.gui;

final class Ease {
    private Ease() {}

    static float outCubic(float t) {
        float u = 1f - t;
        return 1f - u * u * u;
    }

    /** Hedefi hafifçe aşıp geri oturan yaylanma. */
    static float outBack(float t) {
        float u = t - 1f, c = 1.4f;
        return 1f + (c + 1f) * u * u * u + c * u * u;
    }
}

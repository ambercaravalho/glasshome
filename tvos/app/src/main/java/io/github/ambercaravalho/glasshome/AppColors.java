package io.github.ambercaravalho.glasshome;

/**
 * The colors of an app's card art, for the Top Shelf backdrop behind it: the brand color that stands out (a vivid
 * hue beats a large black or white field) and a second one beside it. Plain Java, so it is checked in a unit test.
 */
final class AppColors {
    /** Art with hardly any color, such as a white logo on black: a cool slate instead of a muddy grey. */
    static final AppColors NEUTRAL = new AppColors(0xFF4A5C78, 0xFF6A5A86, true, true);
    private static final int BINS = 24;
    private static final float MIN_SATURATION = 0.22f, MIN_VALUE = 0.18f;

    final int primary, secondary;
    /** Most of the art is near black. */
    final boolean dark;
    final boolean neutral;

    AppColors(int primary, int secondary, boolean dark, boolean neutral) {
        this.primary = primary;
        this.secondary = secondary;
        this.dark = dark;
        this.neutral = neutral;
    }

    /** The colors of {@code argb}, the art's pixels scaled down; transparent pixels don't count. */
    static AppColors from(int[] argb) {
        float[] weight = new float[BINS], r = new float[BINS], g = new float[BINS], b = new float[BINS];
        float[] hsv = new float[3];
        int opaque = 0, darkCount = 0, colored = 0;
        for (int c : argb) {
            if ((c >>> 24) < 128) continue;
            opaque++;
            toHsv(c, hsv);
            if (hsv[2] < 0.25f) darkCount++;
            if (hsv[1] < MIN_SATURATION || hsv[2] < MIN_VALUE) continue;
            colored++;
            float w = hsv[1] * hsv[2];
            w *= w;
            int bin = Math.min(BINS - 1, (int) (hsv[0] / 360f * BINS));
            weight[bin] += w;
            r[bin] += w * ((c >> 16) & 0xFF);
            g[bin] += w * ((c >> 8) & 0xFF);
            b[bin] += w * (c & 0xFF);
        }
        boolean dark = opaque > 0 && darkCount * 2 > opaque;
        if (opaque == 0 || colored < Math.max(4, opaque * 0.03f)) {
            return new AppColors(NEUTRAL.primary, NEUTRAL.secondary, dark || opaque == 0, true);
        }
        int best = 0;
        for (int i = 1; i < BINS; i++) if (window(weight, i) > window(weight, best)) best = i;
        int primary = average(weight, r, g, b, best);
        int second = -1;
        for (int i = 0; i < BINS; i++) {
            int d = Math.abs(i - best);
            if (Math.min(d, BINS - d) < 3 || window(weight, i) < window(weight, best) * 0.18f) continue;
            if (second < 0 || window(weight, i) > window(weight, second)) second = i;
        }
        int secondary;
        if (second >= 0) {
            secondary = average(weight, r, g, b, second);
        } else {
            toHsv(primary, hsv);
            secondary = fromHsv((hsv[0] + 32f) % 360f, hsv[1], Math.min(1f, hsv[2] * 0.9f + 0.1f));
        }
        return new AppColors(primary, secondary, dark, false);
    }

    private static float window(float[] w, int i) {
        return w[(i + BINS - 1) % BINS] + w[i] + w[(i + 1) % BINS];
    }

    private static int average(float[] w, float[] r, float[] g, float[] b, int i) {
        float sw = 0, sr = 0, sg = 0, sb = 0;
        for (int k = -1; k <= 1; k++) {
            int j = (i + k + BINS) % BINS;
            sw += w[j];
            sr += r[j];
            sg += g[j];
            sb += b[j];
        }
        if (sw <= 0) return NEUTRAL.primary;
        return 0xFF000000 | (Math.round(sr / sw) << 16) | (Math.round(sg / sw) << 8) | Math.round(sb / sw);
    }

    /** {@code color}'s hue with its saturation capped at {@code maxSaturation} and its brightness set to {@code value}. */
    static int tone(int color, float maxSaturation, float value) {
        float[] hsv = new float[3];
        toHsv(color, hsv);
        return fromHsv(hsv[0], Math.min(hsv[1], maxSaturation), value);
    }

    static void toHsv(int c, float[] out) {
        float r = ((c >> 16) & 0xFF) / 255f, g = ((c >> 8) & 0xFF) / 255f, b = (c & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b)), d = max - min;
        float h;
        if (d == 0) h = 0;
        else if (max == r) h = 60f * (((g - b) / d) % 6f);
        else if (max == g) h = 60f * ((b - r) / d + 2f);
        else h = 60f * ((r - g) / d + 4f);
        out[0] = h < 0 ? h + 360f : h;
        out[1] = max == 0 ? 0 : d / max;
        out[2] = max;
    }

    static int fromHsv(float h, float s, float v) {
        float c = v * s, x = c * (1 - Math.abs((h / 60f) % 2f - 1)), m = v - c;
        float r, g, b;
        if (h < 60) { r = c; g = x; b = 0; }
        else if (h < 120) { r = x; g = c; b = 0; }
        else if (h < 180) { r = 0; g = c; b = x; }
        else if (h < 240) { r = 0; g = x; b = c; }
        else if (h < 300) { r = x; g = 0; b = c; }
        else { r = c; g = 0; b = x; }
        return 0xFF000000 | (Math.round((r + m) * 255) << 16) | (Math.round((g + m) * 255) << 8) | Math.round((b + m) * 255);
    }
}

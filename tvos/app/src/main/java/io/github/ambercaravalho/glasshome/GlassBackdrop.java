package io.github.ambercaravalho.glasshome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * What Liquid Glass sees behind it. Each picture is turned once, when it is decoded, into two small copies that map
 * onto the screen exactly as the picture's centre crop does: a lightly softened one a quarter of the screen's size
 * (the share of the backdrop glass shows as it is) and a wide blur an eighth of the size. Glass surfaces draw their
 * slice of both stretched back up (LiquidGlassDrawable), so there is no blur work per frame.
 */
final class GlassBackdrop {
    /** The Top Shelf picture: the platter and anything else in front of it. */
    static final int WALLPAPER = 0;
    /** Home as drawn (picture, vignette, grid), without the pills: what the pills sit on. */
    static final int HOME = 1;
    /** Home as drawn under an open Control Center or menu. */
    static final int OVERLAY = 2;

    static final int SHARP_SCALE = 4;
    static final int BLUR_SCALE = 8;
    private static final int RADIUS = 4;
    private static final float SATURATION = 1.25f;

    /** One backdrop's two copies, both covering the whole screen. */
    static final class Layers {
        final Bitmap sharp, blurred;
        private final int[] blurredPx;
        private final int bw, bh;
        /** The last area asked about, in the blurred copy's pixels, and its answer: a surface asks every frame. */
        private int lastX0 = -1, lastX1, lastY0, lastY1;
        private float lastLuminance;

        Layers(Bitmap sharp, Bitmap blurred, int[] blurredPx) {
            this.sharp = sharp;
            this.blurred = blurred;
            this.blurredPx = blurredPx;
            this.bw = blurred.getWidth();
            this.bh = blurred.getHeight();
        }

        /** The mean luminance (0 to 1, of the gamma-encoded colour) of the blurred copy under a screen rectangle. */
        float luminance(float left, float top, float right, float bottom) {
            if (screenW <= 0 || screenH <= 0) return 0.3f;
            int x0 = clampInt((int) (left * bw / screenW), 0, bw - 1), x1 = clampInt((int) (right * bw / screenW), x0 + 1, bw);
            int y0 = clampInt((int) (top * bh / screenH), 0, bh - 1), y1 = clampInt((int) (bottom * bh / screenH), y0 + 1, bh);
            if (x0 == lastX0 && x1 == lastX1 && y0 == lastY0 && y1 == lastY1) return lastLuminance;
            lastX0 = x0;
            lastX1 = x1;
            lastY0 = y0;
            lastY1 = y1;
            lastLuminance = sample(x0, x1, y0, y1);
            return lastLuminance;
        }

        private float sample(int x0, int x1, int y0, int y1) {
            int stepX = Math.max(1, (x1 - x0) / 24), stepY = Math.max(1, (y1 - y0) / 8);
            float sum = 0f;
            int n = 0;
            for (int y = y0; y < y1; y += stepY) {
                for (int x = x0; x < x1; x += stepX) {
                    int p = blurredPx[y * bw + x];
                    sum += 0.2126f * Color.red(p) + 0.7152f * Color.green(p) + 0.0722f * Color.blue(p);
                    n++;
                }
            }
            return n == 0 ? 0.3f : sum / (n * 255f);
        }
    }

    private static final Layers[] sources = new Layers[3];
    private static int screenW, screenH;
    private static final List<WeakReference<View>> watchers = new ArrayList<>();
    private static final List<Runnable> listeners = new ArrayList<>();

    private GlassBackdrop() {
    }

    /** Both copies of a decoded (software) picture for a screenW x screenH screen, or null when it fails. */
    static Layers make(Bitmap picture, int screenW, int screenH) {
        try {
            int w = Math.max(1, screenW / SHARP_SCALE), h = Math.max(1, screenH / SHARP_SCALE);
            // The centre crop ImageView.CENTER_CROP shows, so the copies line up with the picture on screen.
            int pw = picture.getWidth(), ph = picture.getHeight();
            float scale = Math.max(screenW / (float) pw, screenH / (float) ph);
            int cw = Math.round(screenW / scale), ch = Math.round(screenH / scale);
            Rect crop = new Rect((pw - cw) / 2, (ph - ch) / 2, (pw - cw) / 2 + cw, (ph - ch) / 2 + ch);
            // Halve with filtering first: one big step would skip most of the pixels.
            Bitmap step = Bitmap.createBitmap(w * 2, h * 2, Bitmap.Config.ARGB_8888);
            new Canvas(step).drawBitmap(picture, crop, new Rect(0, 0, w * 2, h * 2), new Paint(Paint.FILTER_BITMAP_FLAG));
            Bitmap small = Bitmap.createScaledBitmap(step, w, h, true);
            if (small != step) step.recycle();
            return fromQuarter(small);
        } catch (Exception | OutOfMemoryError failure) {
            return null;
        }
    }

    /** Both copies from a quarter-size picture of the screen, which this takes over. */
    static Layers fromQuarter(Bitmap quarter) {
        int w = quarter.getWidth(), h = quarter.getHeight();
        int[] px = new int[w * h];
        quarter.getPixels(px, 0, w, 0, 0, w, h);
        px = boxBlur(boxBlur(px, w, h, 1, true), w, h, 1, false);
        Bitmap sharp = quarter.isMutable() ? quarter : quarter.copy(Bitmap.Config.ARGB_8888, true);
        if (sharp != quarter) quarter.recycle();
        sharp.setPixels(px, 0, w, 0, 0, w, h);
        sharp.setHasAlpha(false);

        int bw = Math.max(1, w * SHARP_SCALE / BLUR_SCALE), bh = Math.max(1, h * SHARP_SCALE / BLUR_SCALE);
        Bitmap small = Bitmap.createScaledBitmap(sharp, bw, bh, true);
        int[] b = new int[bw * bh];
        small.getPixels(b, 0, bw, 0, 0, bw, bh);
        for (int pass = 0; pass < 3; pass++) {
            b = boxBlur(b, bw, bh, RADIUS, true);
            b = boxBlur(b, bw, bh, RADIUS, false);
        }
        saturate(b);
        Bitmap blurred = small.isMutable() && small != sharp ? small : small.copy(Bitmap.Config.ARGB_8888, true);
        if (blurred != small && small != sharp) small.recycle();
        blurred.setPixels(b, 0, bw, 0, 0, bw, bh);
        blurred.setHasAlpha(false);
        return new Layers(sharp, blurred, b);
    }

    /** Puts the Top Shelf picture's copies in place (main thread) and redraws every glass surface. */
    static void set(Layers wallpaper, int screenW, int screenH) {
        GlassBackdrop.screenW = screenW;
        GlassBackdrop.screenH = screenH;
        sources[WALLPAPER] = wallpaper;
        changed();
        for (Runnable r : new ArrayList<>(listeners)) r.run();
    }

    /** Puts a snapshot of Home in place for {@link #HOME} or {@link #OVERLAY}, or clears it with null. */
    static void setSnapshot(int source, Layers layers) {
        if (source == WALLPAPER) return;
        sources[source] = layers;
        changed();
    }

    private static void changed() {
        for (Iterator<WeakReference<View>> it = watchers.iterator(); it.hasNext(); ) {
            View v = it.next().get();
            if (v == null) it.remove();
            else v.invalidate();
        }
    }

    /**
     * What a surface sampling {@code source} sees: its snapshot when there is one; until then, an overlay sees the
     * Home snapshot, and either sees the picture.
     */
    static Layers get(int source) {
        Layers l = sources[source];
        if (l == null && source == OVERLAY) l = sources[HOME];
        return l != null ? l : sources[WALLPAPER];
    }

    static int screenWidth() {
        return screenW;
    }

    static int screenHeight() {
        return screenH;
    }

    /** Redraw this view whenever what is behind the glass changes. */
    static void watch(View view) {
        for (WeakReference<View> ref : watchers) if (ref.get() == view) return;
        watchers.add(new WeakReference<>(view));
    }

    static void addListener(Runnable listener) {
        listeners.add(listener);
    }

    static void removeListener(Runnable listener) {
        listeners.remove(listener);
    }

    private static void saturate(int[] px) {
        for (int i = 0; i < px.length; i++) {
            int p = px[i];
            int r = Color.red(p), g = Color.green(p), b = Color.blue(p);
            float lum = 0.2126f * r + 0.7152f * g + 0.0722f * b;
            px[i] = Color.rgb(clamp(lum + (r - lum) * SATURATION), clamp(lum + (g - lum) * SATURATION),
                    clamp(lum + (b - lum) * SATURATION));
        }
    }

    private static int clamp(float v) {
        return v < 0 ? 0 : v > 255 ? 255 : Math.round(v);
    }

    private static int clampInt(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    /** One box blur pass along rows (horizontal) or columns, edges clamped, as a running sum. */
    static int[] boxBlur(int[] src, int w, int h, int radius, boolean horizontal) {
        int[] dst = new int[src.length];
        int lines = horizontal ? h : w, length = horizontal ? w : h, span = 2 * radius + 1;
        for (int line = 0; line < lines; line++) {
            int r = 0, g = 0, b = 0;
            for (int k = -radius; k <= radius; k++) {
                int p = at(src, w, line, Math.max(0, Math.min(length - 1, k)), horizontal);
                r += Color.red(p);
                g += Color.green(p);
                b += Color.blue(p);
            }
            for (int i = 0; i < length; i++) {
                dst[horizontal ? line * w + i : i * w + line] = Color.rgb(r / span, g / span, b / span);
                int out = at(src, w, line, Math.max(0, i - radius), horizontal);
                int in = at(src, w, line, Math.min(length - 1, i + radius + 1), horizontal);
                r += Color.red(in) - Color.red(out);
                g += Color.green(in) - Color.green(out);
                b += Color.blue(in) - Color.blue(out);
            }
        }
        return dst;
    }

    private static int at(int[] src, int w, int line, int i, boolean horizontal) {
        return horizontal ? src[line * w + i] : src[i * w + line];
    }
}

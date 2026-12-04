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
 * The Top Shelf picture as Liquid Glass sees it. Each picture is blurred once, when it is decoded, into a copy
 * an eighth of the screen's size that maps onto the screen exactly as the picture's centre crop does. Glass
 * surfaces draw their slice of it stretched back up (LiquidGlassDrawable), so there is no blur work per frame.
 */
final class GlassBackdrop {
    static final int SCALE = 8;
    private static final int RADIUS = 4;
    private static final float SATURATION = 1.25f;
    /** Mixed toward white so the glass reads lighter than the picture behind it. */
    private static final float LIFT = 0.10f;

    private static Bitmap current;
    private static int screenW, screenH;
    private static final List<WeakReference<View>> watchers = new ArrayList<>();
    private static final List<Runnable> listeners = new ArrayList<>();

    private GlassBackdrop() {
    }

    /** The blurred copy of a decoded (software) picture for a screenW × screenH screen, or null when it fails. */
    static Bitmap make(Bitmap picture, int screenW, int screenH) {
        try {
            int w = Math.max(1, screenW / SCALE), h = Math.max(1, screenH / SCALE);
            // The centre crop ImageView.CENTER_CROP shows, so the copy lines up with the wallpaper on screen.
            int pw = picture.getWidth(), ph = picture.getHeight();
            float scale = Math.max(screenW / (float) pw, screenH / (float) ph);
            int cw = Math.round(screenW / scale), ch = Math.round(screenH / scale);
            Rect crop = new Rect((pw - cw) / 2, (ph - ch) / 2, (pw - cw) / 2 + cw, (ph - ch) / 2 + ch);
            // Halve a few times with filtering first: one 8× step would skip most of the pixels.
            Bitmap step = Bitmap.createBitmap(w * 2, h * 2, Bitmap.Config.ARGB_8888);
            new Canvas(step).drawBitmap(picture, crop, new Rect(0, 0, w * 2, h * 2), new Paint(Paint.FILTER_BITMAP_FLAG));
            Bitmap small = Bitmap.createScaledBitmap(step, w, h, true);
            if (small != step) step.recycle();
            int[] px = new int[w * h];
            small.getPixels(px, 0, w, 0, 0, w, h);
            for (int pass = 0; pass < 3; pass++) {
                px = boxBlur(px, w, h, RADIUS, true);
                px = boxBlur(px, w, h, RADIUS, false);
            }
            lift(px);
            Bitmap out = small.isMutable() ? small : small.copy(Bitmap.Config.ARGB_8888, true);
            if (out != small) small.recycle();
            out.setPixels(px, 0, w, 0, 0, w, h);
            out.setHasAlpha(false);
            return out;
        } catch (Exception | OutOfMemoryError failure) {
            return null;
        }
    }

    /** Puts a new blurred copy in place (main thread) and redraws every glass surface. */
    static void set(Bitmap blurred, int screenW, int screenH) {
        current = blurred;
        GlassBackdrop.screenW = screenW;
        GlassBackdrop.screenH = screenH;
        for (Iterator<WeakReference<View>> it = watchers.iterator(); it.hasNext(); ) {
            View v = it.next().get();
            if (v == null) it.remove();
            else v.invalidate();
        }
        for (Runnable r : new ArrayList<>(listeners)) r.run();
    }

    static Bitmap get() {
        return current;
    }

    static int screenWidth() {
        return screenW;
    }

    static int screenHeight() {
        return screenH;
    }

    /** Redraw this view whenever the picture behind the glass changes. */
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

    private static void lift(int[] px) {
        for (int i = 0; i < px.length; i++) {
            int p = px[i];
            int r = Color.red(p), g = Color.green(p), b = Color.blue(p);
            float lum = 0.2126f * r + 0.7152f * g + 0.0722f * b;
            float rr = lum + (r - lum) * SATURATION, gg = lum + (g - lum) * SATURATION, bb = lum + (b - lum) * SATURATION;
            px[i] = Color.rgb(clamp(rr + (255 - rr) * LIFT), clamp(gg + (255 - gg) * LIFT), clamp(bb + (255 - bb) * LIFT));
        }
    }

    private static int clamp(float v) {
        return v < 0 ? 0 : v > 255 ? 255 : Math.round(v);
    }

    /** One box blur pass along rows (horizontal) or columns, edges clamped, as a running sum. */
    private static int[] boxBlur(int[] src, int w, int h, int radius, boolean horizontal) {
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

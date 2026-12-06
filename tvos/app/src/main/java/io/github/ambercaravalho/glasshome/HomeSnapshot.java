package io.github.ambercaravalho.glasshome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.os.Handler;
import android.view.View;
import android.view.ViewGroup;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;

/**
 * Pictures of Home as drawn, for glass that sits on Home rather than on the Top Shelf picture alone: the pills
 * ({@link GlassBackdrop#HOME}) and an open Control Center or menu ({@link GlassBackdrop#OVERLAY}). Each is a
 * quarter-scale software draw of Home's layers on the main thread, a few milliseconds, blurred into
 * {@link GlassBackdrop.Layers} on the worker. Taken when something settles, never per frame.
 */
final class HomeSnapshot {
    private final ViewGroup root;
    private final ExecutorService worker;
    private final Handler main;
    private final int[] generation = new int[3];
    private final int[] location = new int[2];

    HomeSnapshot(ViewGroup root, ExecutorService worker, Handler main) {
        this.root = root;
        this.worker = worker;
        this.main = main;
    }

    /**
     * Draws Home without the {@code skip} layers, darkened by {@code dim} (0 to 255, for a scrim between Home and the
     * glass), and makes it the {@code source} backdrop; {@code then} runs once it is in place.
     */
    void capture(int source, int dim, Runnable then, View... skip) {
        int sw = GlassBackdrop.screenWidth(), sh = GlassBackdrop.screenHeight();
        int w = sw / GlassBackdrop.SHARP_SCALE, h = sh / GlassBackdrop.SHARP_SCALE;
        if (w <= 0 || h <= 0 || root.getWidth() <= 0) return;
        Bitmap bitmap;
        try {
            bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        } catch (OutOfMemoryError e) {
            return;
        }
        Canvas c = new Canvas(bitmap);
        c.drawColor(Color.BLACK);
        c.scale(w / (float) sw, h / (float) sh);
        root.getLocationOnScreen(location);
        c.translate(location[0], location[1]);
        try {
            for (int i = 0; i < root.getChildCount(); i++) {
                View child = root.getChildAt(i);
                if (skipped(child, skip) || child.getVisibility() != View.VISIBLE || child.getAlpha() <= 0f) continue;
                int save = c.save();
                c.translate(child.getLeft() + child.getTranslationX(), child.getTop() + child.getTranslationY());
                if (child.getAlpha() < 1f) {
                    c.saveLayerAlpha(0, 0, child.getWidth(), child.getHeight(), Math.round(255 * child.getAlpha()));
                }
                child.draw(c);
                c.restoreToCount(save);
            }
        } catch (RuntimeException e) {
            bitmap.recycle();
            return;
        }
        if (dim > 0) c.drawColor(Color.argb(dim, 0, 0, 0));
        final int gen = ++generation[source];
        try {
            worker.execute(() -> {
                GlassBackdrop.Layers layers;
                try {
                    layers = GlassBackdrop.fromQuarter(bitmap);
                } catch (OutOfMemoryError e) {
                    return;
                }
                main.post(() -> {
                    if (gen != generation[source]) return;
                    GlassBackdrop.setSnapshot(source, layers);
                    if (then != null) then.run();
                });
            });
        } catch (RejectedExecutionException e) {
            bitmap.recycle();
        }
    }

    /** Drops a snapshot, and any still being blurred. */
    void clear(int source) {
        generation[source]++;
        GlassBackdrop.setSnapshot(source, null);
    }

    private static boolean skipped(View child, View[] skip) {
        for (View s : skip) if (s == child) return true;
        return false;
    }
}

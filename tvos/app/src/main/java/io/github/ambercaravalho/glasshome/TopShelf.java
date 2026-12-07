package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The full-screen picture behind Home. A focused app shows a backdrop painted from the colors of its own card art,
 * titled with its name; an app whose connector has content shows the focused card's picture instead, untitled, as
 * tvOS does under a sectioned shelf. Pictures cross-fade, and each one's blurred copy becomes the backdrop of the
 * Liquid Glass in front of it.
 */
final class TopShelf {
    private static final long SETTLE_MS = 260;
    private static final long FADE_MS = 650;
    /** The art is read at this size for its colors: enough to find a logo, cheap enough for the main thread. */
    private static final int SAMPLE_W = 48, SAMPLE_H = 27;

    private final Context ctx;
    private final ImageView[] layers;
    private final TextView title;
    private final int screenW, screenH;
    private final float titlePx, longTitlePx;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService decoder = Executors.newSingleThreadExecutor();
    private final LruCache<String, Picture> cache = new LruCache<>(8);
    /** Each card art's colors, until Home loads the apps again and the art is a new drawable. */
    private final Map<Drawable, AppColors> palettes = new WeakHashMap<>();
    private int front;
    private String shownKey;
    private String wantedKey;
    private Maker wantedMaker;
    private CharSequence wantedTitle;
    private final Runnable settle = this::load;

    static final class Picture {
        final Bitmap image;
        final GlassBackdrop.Layers glass;

        Picture(Bitmap image, GlassBackdrop.Layers glass) {
            this.image = image;
            this.glass = glass;
        }
    }

    /** Makes a picture on the decoder thread; null when it can't. */
    private interface Maker {
        Picture make();
    }

    TopShelf(Context ctx, ImageView a, ImageView b, TextView title, int screenW, int screenH, float titlePx,
             float longTitlePx) {
        this.ctx = ctx;
        this.titlePx = titlePx;
        this.longTitlePx = longTitlePx;
        this.layers = new ImageView[] {a, b};
        this.title = title;
        this.screenW = screenW;
        this.screenH = screenH;
        requestColors(AppColors.NEUTRAL, null);
    }

    /** The focused app changed: its backdrop once focus rests here for a moment. */
    void focus(Apps.App app) {
        if (app == null) requestColors(AppColors.NEUTRAL, null);
        else requestColors(colors(app), app.label);
    }

    /** A Top Shelf card is focused, or its row has come in: its picture, with no title over the cards. */
    void showItem(ShelfItem item) {
        ShelfImage image = item == null ? null : item.image;
        if (image == null) request(null, null, null);
        else request(image.key(), () -> decode(ctx, image, screenW, screenH), null);
    }

    private void requestColors(AppColors c, CharSequence name) {
        String key = "colors:" + Integer.toHexString(c.primary) + ":" + Integer.toHexString(c.secondary) + ":" + c.dark;
        request(key, () -> backdrop(c), name);
    }

    private Picture backdrop(AppColors c) {
        // Half size: the glows are soft, and the glass blurs it further anyway.
        Bitmap b = AppBackdrop.render(c, screenW / 2, screenH / 2);
        if (b == null) return null;
        try {
            return new Picture(b, GlassBackdrop.make(b, screenW, screenH));
        } catch (OutOfMemoryError e) {
            return null;
        }
    }

    /** The colors of {@code app}'s banner, or of its icon when it has none. Main thread. */
    private AppColors colors(Apps.App app) {
        Drawable art = app.banner != null ? app.banner : app.icon;
        if (art == null) return AppColors.NEUTRAL;
        AppColors known = palettes.get(art);
        if (known != null) return known;
        AppColors c = sample(art, app.banner != null);
        palettes.put(art, c);
        return c;
    }

    private AppColors sample(Drawable art, boolean wide) {
        Bitmap s = null;
        try {
            // A copy, so the card drawing the same art keeps its bounds.
            Drawable.ConstantState state = art.getConstantState();
            Drawable d = state != null ? state.newDrawable(ctx.getResources()) : art;
            int w = wide ? SAMPLE_W : SAMPLE_H, h = SAMPLE_H;
            s = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            android.graphics.Rect old = d.copyBounds();
            d.setBounds(0, 0, w, h);
            d.draw(new Canvas(s));
            d.setBounds(old);
            int[] px = new int[w * h];
            s.getPixels(px, 0, w, 0, 0, w, h);
            return AppColors.from(px);
        } catch (RuntimeException | OutOfMemoryError e) {
            return AppColors.NEUTRAL;
        } finally {
            if (s != null) s.recycle();
        }
    }

    private void request(String key, Maker maker, CharSequence name) {
        wantedKey = key;
        wantedMaker = maker;
        wantedTitle = name;
        main.removeCallbacks(settle);
        main.postDelayed(settle, shownKey == null ? 0 : SETTLE_MS);
    }

    private void load() {
        final String key = wantedKey;
        final Maker maker = wantedMaker;
        final CharSequence name = wantedTitle;
        if (maker == null || key.equals(shownKey)) {
            setTitle(name);
            return;
        }
        Picture cached = cache.get(key);
        if (cached != null) {
            present(key, cached, name);
            return;
        }
        decoder.execute(() -> {
            Picture p = maker.make();
            main.post(() -> {
                if (p == null) return;
                cache.put(key, p);
                if (key.equals(wantedKey)) present(key, p, name);
            });
        });
    }

    static Picture decode(Context ctx, ShelfImage source, int screenW, int screenH) {
        Bitmap image = decodeImage(ctx, source, screenW, screenH);
        if (image == null) return null;
        try {
            return new Picture(image, GlassBackdrop.make(image, screenW, screenH));
        } catch (OutOfMemoryError e) {
            return null;
        }
    }

    /** {@code source} as RGB_565, downsampled while it still covers {@code maxW} x {@code maxH}; null if it can't. */
    static Bitmap decodeImage(Context ctx, ShelfImage source, int maxW, int maxH) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = source.open(ctx)) {
                BitmapFactory.decodeStream(in, null, o);
            }
            if (o.outWidth <= 0 || o.outHeight <= 0) return null;
            int sample = 1;
            while (o.outWidth / (sample * 2) >= maxW && o.outHeight / (sample * 2) >= maxH) sample *= 2;
            BitmapFactory.Options d = new BitmapFactory.Options();
            d.inSampleSize = sample;
            d.inPreferredConfig = Bitmap.Config.RGB_565;
            try (InputStream in = source.open(ctx)) {
                return BitmapFactory.decodeStream(in, null, d);
            }
        } catch (IOException | RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }

    private void present(String key, Picture p, CharSequence name) {
        shownKey = key;
        ImageView out = layers[front];
        front = 1 - front;
        ImageView in = layers[front];
        in.animate().cancel();
        out.animate().cancel();
        in.setImageBitmap(p.image);
        in.setAlpha(0f);
        in.bringToFront();
        boolean first = out.getDrawable() == null;
        in.animate().alpha(1f).setDuration(first ? 300 : FADE_MS).withEndAction(() -> {
            if (key.equals(shownKey)) out.setImageDrawable(null);
        }).start();
        out.animate().alpha(0f).setDuration(FADE_MS).start();
        if (p.glass != null) GlassBackdrop.set(p.glass, screenW, screenH);
        setTitle(name);
    }

    /** Cross-fades the title to {@code name}. */
    private void setTitle(CharSequence name) {
        CharSequence now = title.getText();
        boolean same = name == null ? now.length() == 0 : name.toString().contentEquals(now);
        if (same) return;
        title.animate().cancel();
        title.animate().alpha(0f).setDuration(160).withEndAction(() -> {
            title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,
                    name != null && name.length() > 18 ? longTitlePx : titlePx);
            title.setText(name == null ? "" : name);
            title.setVisibility(name == null ? View.INVISIBLE : View.VISIBLE);
            title.setAlpha(0f);
            title.animate().alpha(1f).setDuration(320).start();
        }).start();
    }

    void stop() {
        main.removeCallbacks(settle);
    }

    void release() {
        stop();
        decoder.shutdownNow();
        cache.evictAll();
    }
}

package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The full-screen picture behind Home. A focused app shows a backdrop painted from the colors of its own card art,
 * titled with its name; an app whose connector has content shows a softened copy of the focused card's backdrop
 * instead, still titled with the app's name. Pictures cross-fade, and each one's blurred copy becomes the backdrop of
 * the Liquid Glass in front of it.
 */
final class TopShelf {
    /** How long focus rests on something before its picture loads, and how long the picture takes to fade in. */
    static final long SETTLE_MS = 260, FADE_MS = 650;
    /** The art is read at this size for its colors: enough to find a logo, cheap enough for the main thread. */
    private static final int SAMPLE_W = 48, SAMPLE_H = 27;
    /**
     * A card's backdrop is read at this fraction of the screen and blurred by {@link #SOFTEN_RADIUS} there, two
     * passes each way: about 8 px at 1080p, enough to keep its colors from colliding with the cards.
     */
    private static final int CARD_BACKDROP_SOFTEN = 3, SOFTEN_RADIUS = 2;

    private final Context ctx;
    private final ImageView[] layers;
    private final TextView title;
    private final int screenW, screenH;
    private final float titlePx, longTitlePx;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService decoder = Executors.newSingleThreadExecutor();
    /** Recent pictures with their glass copies, as much as an eighth of the app's memory holds. */
    private final LruCache<String, Picture> cache;
    /** Each card art's colors, until Home loads the apps again and the art is a new drawable. */
    private final Map<Drawable, AppColors> palettes = new WeakHashMap<>();
    private int front;
    private String shownKey;
    private String wantedKey;
    private Maker wantedMaker;
    private CharSequence wantedTitle;
    private boolean released;
    private final Runnable settle = this::load;

    static final class Picture {
        final Bitmap image;
        final GlassBackdrop.Layers glass;

        Picture(Bitmap image, GlassBackdrop.Layers glass) {
            this.image = image;
            this.glass = glass;
        }

        int bytes() {
            int n = image.getAllocationByteCount();
            if (glass != null) n += glass.sharp.getAllocationByteCount() + glass.blurred.getAllocationByteCount();
            return n;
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
        this.cache = new LruCache<String, Picture>(Performance.cacheBytes(Performance.device(ctx).memoryClassMb, 8)) {
            @Override
            protected int sizeOf(String key, Picture p) {
                return p.bytes();
            }
        };
        requestColors(AppColors.NEUTRAL, null);
    }

    /** The focused app changed: its backdrop once focus rests here for a moment. */
    void focus(Apps.App app) {
        if (app == null) requestColors(AppColors.NEUTRAL, null);
        else requestColors(colors(app), app.label);
    }

    /**
     * A Top Shelf card is focused, or its row has come in: its backdrop, titled with {@code name}, the app the content
     * belongs to. Without one, or when it can't be read, a backdrop painted from the colors of the card's picture, as
     * an app gets; the card's picture itself is too small to fill the screen.
     */
    void showItem(ShelfItem item, CharSequence name) {
        ShelfImage image = item == null ? null : item.image;
        ShelfImage backdrop = item == null ? null : item.backdrop;
        if (image == null) {
            request(null, null, name);
        } else if (backdrop != null) {
            request(backdrop.key(), () -> {
                Picture p = soften(ctx, backdrop, screenW, screenH);
                return p != null ? p : backdrop(colorsOf(image));
            }, name);
        } else {
            request("item-colors:" + image.key(), () -> backdrop(colorsOf(image)), name);
        }
    }

    /** The colors of a card's picture, read small. Decoder thread. */
    private AppColors colorsOf(ShelfImage image) {
        Bitmap b = Bitmaps.decodeSampled(() -> image.open(ctx), SAMPLE_W, SAMPLE_W);
        if (b == null) return AppColors.NEUTRAL;
        Bitmap s = null;
        try {
            float scale = Math.min(1f, SAMPLE_W / (float) Math.max(b.getWidth(), b.getHeight()));
            int w = Math.max(1, Math.round(b.getWidth() * scale)), h = Math.max(1, Math.round(b.getHeight() * scale));
            s = Bitmap.createScaledBitmap(b, w, h, true);
            int[] px = new int[w * h];
            s.getPixels(px, 0, w, 0, 0, w, h);
            return AppColors.from(px);
        } catch (RuntimeException | OutOfMemoryError e) {
            return AppColors.NEUTRAL;
        } finally {
            if (s != null && s != b) s.recycle();
            b.recycle();
        }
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
            Rect old = d.copyBounds();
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
                if (p == null || released) return;
                cache.put(key, p);
                if (key.equals(wantedKey)) present(key, p, name);
            });
        });
    }

    /**
     * A card's backdrop, softened so its detail doesn't compete with the cards in front of it: read at a
     * {@link #CARD_BACKDROP_SOFTEN}th of the screen, box-blurred, and scaled back up by the ImageView.
     */
    private static Picture soften(Context ctx, ShelfImage source, int screenW, int screenH) {
        int tw = Math.max(1, screenW / CARD_BACKDROP_SOFTEN), th = Math.max(1, screenH / CARD_BACKDROP_SOFTEN);
        Bitmap decoded = Bitmaps.decodeSampled(() -> source.open(ctx), tw, th);
        if (decoded == null) return null;
        Bitmap image = null;
        try {
            float scale = Math.min(1f, Math.max(tw / (float) decoded.getWidth(), th / (float) decoded.getHeight()));
            int w = Math.max(1, Math.round(decoded.getWidth() * scale));
            int h = Math.max(1, Math.round(decoded.getHeight() * scale));
            int[] px = new int[w * h];
            Bitmap small = Bitmap.createScaledBitmap(decoded, w, h, true);
            small.getPixels(px, 0, w, 0, 0, w, h);
            if (small != decoded) small.recycle();
            for (int pass = 0; pass < 2; pass++) {
                px = GlassBackdrop.boxBlur(px, w, h, SOFTEN_RADIUS, true);
                px = GlassBackdrop.boxBlur(px, w, h, SOFTEN_RADIUS, false);
            }
            image = Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888);
            return new Picture(image, GlassBackdrop.make(image, screenW, screenH));
        } catch (RuntimeException | OutOfMemoryError e) {
            if (image != null) image.recycle();
            return null;
        } finally {
            decoded.recycle();
        }
    }

    private void present(String key, Picture p, CharSequence name) {
        shownKey = key;
        ImageView out = layers[front];
        front = 1 - front;
        ImageView in = layers[front];
        in.animate().cancel();
        in.setImageBitmap(p.image);
        in.setAlpha(0f);
        in.bringToFront();
        boolean first = out.getDrawable() == null;
        long fade = first ? 300 : FADE_MS;
        Motion.fade(out, 0f, FADE_MS);
        Motion.fade(in, 1f, fade, () -> {
            if (key.equals(shownKey)) out.setImageDrawable(null);
        });
        if (p.glass != null) GlassBackdrop.set(p.glass, screenW, screenH, Motion.on() ? fade : 0);
        setTitle(name);
    }

    /** Cross-fades the title to {@code name}. */
    private void setTitle(CharSequence name) {
        CharSequence now = title.getText();
        boolean same = name == null ? now.length() == 0 : name.toString().contentEquals(now);
        if (same) return;
        Motion.fade(title, 0f, 160, () -> {
            title.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                    name != null && name.length() > 18 ? longTitlePx : titlePx);
            title.setText(name == null ? "" : name);
            title.setVisibility(name == null ? View.INVISIBLE : View.VISIBLE);
            title.setAlpha(0f);
            Motion.fade(title, 1f, 320);
        });
    }

    /** Home is going away: stops decoding, and drops any picture that finishes afterwards. */
    void release() {
        released = true;
        main.removeCallbacksAndMessages(null);
        decoder.shutdownNow();
        cache.evictAll();
    }
}

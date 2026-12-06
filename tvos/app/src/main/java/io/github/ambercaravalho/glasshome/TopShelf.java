package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The full-screen picture behind Home. A focused app with a key image (wallpapers/shelf-&lt;package&gt;.jpg) shows
 * it, titled with the app's name, as tvOS apps without dynamic content do; any other app shows the landscape of the
 * moment, titled with its caption, changing every shelf_rotation_minutes. An app's title can be art instead of
 * text (wallpapers/title-&lt;package&gt;.png, a transparent wordmark), as Apple's Top Shelf titles are. Pictures
 * cross-fade, and each one's blurred copy becomes the backdrop of the Liquid Glass in front of it. An app whose
 * connector has content shows the focused card's picture instead, untitled, as tvOS does under a sectioned shelf.
 */
final class TopShelf {
    private static final long SETTLE_MS = 260;
    private static final long FADE_MS = 650;

    private final Context ctx;
    private final ImageView[] layers;
    private final TextView title;
    private final ImageView art;
    private final int screenW, screenH, artW, artH;
    private final float titlePx, longTitlePx;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService decoder = Executors.newSingleThreadExecutor();
    private final LruCache<String, Picture> cache = new LruCache<>(4);
    private Map<String, File> shelves = Collections.emptyMap(), titles = Collections.emptyMap();
    private List<File> landscapes = Collections.emptyList();
    private Map<String, String> captions = Collections.emptyMap();
    private int landscape;
    private int front;
    private String shownPath;
    private ShelfImage wantedImage;
    private String wantedArt;
    private CharSequence wantedTitle;
    private Bitmap shownArt;
    private long rotationMs;
    private boolean landscapeShown;
    private final Runnable settle = this::load;
    private final Runnable rotate = new Runnable() {
        @Override
        public void run() {
            if (landscapes.size() > 1) {
                landscape = (landscape + 1) % landscapes.size();
                if (landscapeShown) showLandscape();
            }
            if (rotationMs > 0) main.postDelayed(this, rotationMs);
        }
    };

    static final class Picture {
        final Bitmap image, art;
        final GlassBackdrop.Layers glass;

        Picture(Bitmap image, GlassBackdrop.Layers glass, Bitmap art) {
            this.image = image;
            this.glass = glass;
            this.art = art;
        }
    }

    TopShelf(Context ctx, ImageView a, ImageView b, TextView title, ImageView art, int screenW, int screenH,
             float titlePx, float longTitlePx) {
        this.ctx = ctx;
        this.titlePx = titlePx;
        this.longTitlePx = longTitlePx;
        this.layers = new ImageView[] {a, b};
        this.title = title;
        this.art = art;
        this.screenW = screenW;
        this.screenH = screenH;
        this.artW = Math.round(screenW * 0.4f);
        this.artH = Math.round(screenH * 0.2f);
        art.setAdjustViewBounds(true);
        art.setMaxWidth(artW);
        art.setMaxHeight(artH);
    }

    /** Rescans the wallpapers folder (after a theme push or a resume). */
    void reload(Config cfg) {
        File dir = Config.wallpapers(ctx);
        Map<String, File> s = new HashMap<>(), t = new HashMap<>();
        List<File> l = landscapes(ctx);
        File[] files = dir == null ? null : dir.listFiles();
        if (files != null) {
            for (File f : files) {
                if (!f.isFile()) continue;
                String pkg = ThemeFiles.shelfPackage(f.getName());
                if (pkg != null) s.put(pkg, f);
                String titled = ThemeFiles.titlePackage(f.getName());
                if (titled != null) t.put(titled, f);
            }
        }
        shelves = s;
        titles = t;
        landscapes = l;
        captions = Captions.read(dir);
        if (landscape >= l.size()) landscape = 0;
        main.removeCallbacks(rotate);
        rotationMs = cfg.shelfRotationMinutes * 60_000L;
        if (rotationMs > 0) main.postDelayed(rotate, rotationMs);
    }

    /** The collection's landscape photos in name order, or the single wallpaper.jpg when there are none. */
    static List<File> landscapes(Context ctx) {
        File dir = Config.wallpapers(ctx);
        File[] files = dir == null ? null : dir.listFiles((d, name) -> ThemeFiles.landscape(name));
        List<File> out = new ArrayList<>();
        if (files != null) {
            Arrays.sort(files);
            for (File f : files) if (f.isFile() && f.length() > 0) out.add(f);
        }
        if (out.isEmpty()) {
            File root = Config.dir(ctx);
            File single = root == null ? null : new File(root, "wallpaper.jpg");
            if (single != null && single.isFile()) out.add(single);
        }
        return out;
    }

    boolean hasShelf(String pkg) {
        return shelves.containsKey(pkg);
    }

    /** The focused app changed: its key image (or the landscape) once focus rests here for a moment. */
    void focus(Apps.App app) {
        File f = app == null ? null : shelves.get(app.pkg);
        if (f == null) {
            showLandscape();
            return;
        }
        landscapeShown = false;
        request(ShelfImage.file(f), app.label, titles.get(app.pkg));
    }

    /** A Top Shelf card is focused, or its row has come in: its picture, with no title over the cards. */
    void showItem(ShelfItem item) {
        landscapeShown = false;
        request(item == null ? null : item.image, null, null);
    }

    void showLandscape() {
        landscapeShown = true;
        if (landscapes.isEmpty()) {
            request(null, null, null);
            return;
        }
        File f = landscapes.get(landscape);
        request(ShelfImage.file(f), place(captions.get(f.getName())), null);
    }

    /** A caption's place name, without the " - photographer, licence" credit after it. */
    static String place(String caption) {
        if (caption == null) return null;
        int dash = caption.indexOf(" - ");
        return (dash > 0 ? caption.substring(0, dash) : caption).trim();
    }

    private void request(ShelfImage image, CharSequence name, File titleArt) {
        wantedImage = image;
        wantedArt = titleArt == null ? null : titleArt.getAbsolutePath();
        wantedTitle = name;
        main.removeCallbacks(settle);
        main.postDelayed(settle, shownPath == null ? 0 : SETTLE_MS);
    }

    private void load() {
        final ShelfImage image = wantedImage;
        final String artPath = wantedArt;
        final CharSequence name = wantedTitle;
        if (image == null) {
            setTitle(name, null);
            return;
        }
        final String key = artPath == null ? image.key() : image.key() + "\n" + artPath;
        Picture cached = cache.get(key);
        if (key.equals(shownPath)) {
            setTitle(name, cached == null ? null : cached.art);
            return;
        }
        if (cached != null) {
            present(key, cached, name);
            return;
        }
        decoder.execute(() -> {
            Picture p = decode(ctx, image, screenW, screenH);
            Bitmap a = artPath == null || p == null ? null : decodeArt(artPath, artW, artH);
            Picture withArt = p == null || a == null ? p : new Picture(p.image, p.glass, a);
            main.post(() -> {
                if (withArt == null) return;
                cache.put(key, withArt);
                if (wantedImage != null && image.key().equals(wantedImage.key())
                        && Objects.equals(artPath, wantedArt)) {
                    present(key, withArt, name);
                }
            });
        });
    }

    /** Title art, downsampled to the box it is shown in; it keeps its alpha, so it is not RGB_565. */
    static Bitmap decodeArt(String path, int maxW, int maxH) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            if (o.outWidth <= 0 || o.outHeight <= 0) return null;
            int sample = 1;
            while (o.outWidth / (sample * 2) >= maxW && o.outHeight / (sample * 2) >= maxH) sample *= 2;
            BitmapFactory.Options d = new BitmapFactory.Options();
            d.inSampleSize = sample;
            return BitmapFactory.decodeFile(path, d);
        } catch (OutOfMemoryError e) {
            return null;
        }
    }

    static Picture decode(Context ctx, ShelfImage source, int screenW, int screenH) {
        Bitmap image = decodeImage(ctx, source, screenW, screenH);
        if (image == null) return null;
        try {
            return new Picture(image, GlassBackdrop.make(image, screenW, screenH), null);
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

    private void present(String path, Picture p, CharSequence name) {
        shownPath = path;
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
            if (path.equals(shownPath)) out.setImageDrawable(null);
        }).start();
        out.animate().alpha(0f).setDuration(FADE_MS).start();
        if (p.glass != null) GlassBackdrop.set(p.glass, screenW, screenH);
        setTitle(name, p.art);
    }

    /** Cross-fades the title to {@code name}, drawn as {@code titleArt} when there is some. */
    private void setTitle(CharSequence name, Bitmap titleArt) {
        CharSequence now = title.getText();
        boolean same = name == null ? now.length() == 0 : name.toString().contentEquals(now);
        if (same && titleArt == shownArt) return;
        shownArt = titleArt;
        View out = art.getVisibility() == View.VISIBLE ? art : title;
        title.animate().cancel();
        art.animate().cancel();
        out.animate().alpha(0f).setDuration(160).withEndAction(() -> {
            title.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,
                    name != null && name.length() > 18 ? longTitlePx : titlePx);
            title.setText(name == null ? "" : name);
            title.setVisibility(titleArt != null ? View.GONE : name == null ? View.INVISIBLE : View.VISIBLE);
            art.setImageBitmap(titleArt);
            art.setContentDescription(name);
            art.setVisibility(titleArt != null ? View.VISIBLE : View.GONE);
            View in = titleArt != null ? art : title;
            in.setAlpha(0f);
            in.animate().alpha(1f).setDuration(320).start();
        }).start();
    }

    void stop() {
        main.removeCallbacks(rotate);
        main.removeCallbacks(settle);
    }

    void release() {
        stop();
        decoder.shutdownNow();
        cache.evictAll();
    }
}

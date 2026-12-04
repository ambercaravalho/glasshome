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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The full-screen picture behind Home. A focused app with a key image (wallpapers/shelf-&lt;package&gt;.jpg) shows
 * it, titled with the app's name, as tvOS apps without dynamic content do; any other app shows the landscape of the
 * moment, titled with its caption, changing every shelf_rotation_minutes. Pictures cross-fade, and each one's
 * blurred copy becomes the backdrop of the Liquid Glass in front of it.
 */
final class TopShelf {
    private static final long SETTLE_MS = 260;
    private static final long FADE_MS = 650;

    private final Context ctx;
    private final ImageView[] layers;
    private final TextView title;
    private final int screenW, screenH;
    private final float titlePx, longTitlePx;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService decoder = Executors.newSingleThreadExecutor();
    private final LruCache<String, Picture> cache = new LruCache<>(4);
    private Map<String, File> shelves = Collections.emptyMap();
    private List<File> landscapes = Collections.emptyList();
    private Map<String, String> captions = Collections.emptyMap();
    private int landscape;
    private int front;
    private String shownPath;
    private String wantedPath;
    private CharSequence wantedTitle;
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
        final Bitmap image, blurred;

        Picture(Bitmap image, Bitmap blurred) {
            this.image = image;
            this.blurred = blurred;
        }
    }

    TopShelf(Context ctx, ImageView a, ImageView b, TextView title, int screenW, int screenH,
             float titlePx, float longTitlePx) {
        this.ctx = ctx;
        this.titlePx = titlePx;
        this.longTitlePx = longTitlePx;
        this.layers = new ImageView[] {a, b};
        this.title = title;
        this.screenW = screenW;
        this.screenH = screenH;
    }

    /** Rescans the wallpapers folder (after a theme push or a resume). */
    void reload(Config cfg) {
        File dir = Config.wallpapers(ctx);
        Map<String, File> s = new HashMap<>();
        List<File> l = landscapes(ctx);
        File[] files = dir == null ? null : dir.listFiles();
        if (files != null) {
            for (File f : files) {
                String pkg = ThemeFiles.shelfPackage(f.getName());
                if (pkg != null && f.isFile()) s.put(pkg, f);
            }
        }
        shelves = s;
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
        request(f, app.label);
    }

    void showLandscape() {
        landscapeShown = true;
        if (landscapes.isEmpty()) {
            request(null, null);
            return;
        }
        File f = landscapes.get(landscape);
        request(f, place(captions.get(f.getName())));
    }

    /** A caption's place name, without the " - photographer, licence" credit after it. */
    static String place(String caption) {
        if (caption == null) return null;
        int dash = caption.indexOf(" - ");
        return (dash > 0 ? caption.substring(0, dash) : caption).trim();
    }

    private void request(File f, CharSequence name) {
        wantedPath = f == null ? null : f.getAbsolutePath();
        wantedTitle = name;
        main.removeCallbacks(settle);
        main.postDelayed(settle, shownPath == null ? 0 : SETTLE_MS);
    }

    private void load() {
        final String path = wantedPath;
        final CharSequence name = wantedTitle;
        if (path == null) {
            setTitle(name);
            return;
        }
        if (path.equals(shownPath)) {
            setTitle(name);
            return;
        }
        Picture cached = cache.get(path);
        if (cached != null) {
            present(path, cached, name);
            return;
        }
        decoder.execute(() -> {
            Picture p = decode(path, screenW, screenH);
            main.post(() -> {
                if (p == null) return;
                cache.put(path, p);
                if (path.equals(wantedPath)) present(path, p, name);
            });
        });
    }

    static Picture decode(String path, int screenW, int screenH) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, o);
            if (o.outWidth <= 0 || o.outHeight <= 0) return null;
            int sample = 1;
            while (o.outWidth / (sample * 2) >= screenW && o.outHeight / (sample * 2) >= screenH) sample *= 2;
            BitmapFactory.Options d = new BitmapFactory.Options();
            d.inSampleSize = sample;
            d.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap image = BitmapFactory.decodeFile(path, d);
            if (image == null) return null;
            return new Picture(image, GlassBackdrop.make(image, screenW, screenH));
        } catch (OutOfMemoryError e) {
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
        if (p.blurred != null) GlassBackdrop.set(p.blurred, screenW, screenH);
        setTitle(name);
    }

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
            title.animate().alpha(1f).setDuration(320).start();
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

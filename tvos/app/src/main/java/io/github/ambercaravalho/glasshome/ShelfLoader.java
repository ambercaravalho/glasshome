package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Log;
import android.util.LruCache;

import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Loads a connector's content for the app focus has settled on, and keeps it for the connector's
 * {@link ShelfConnector#maxAgeMs}. Nothing loads on a timer: only {@link #request} does. Connectors run on a thread
 * of their own, so a slow one never holds up the app list or the glass.
 */
final class ShelfLoader {
    private static final String TAG = "Home.Shelf";
    /** As long as the Top Shelf picture waits, so running along the top row loads nothing. */
    private static final long SETTLE_MS = 260;
    /** A failed load is not tried again for this long, however often the app is focused. */
    private static final long FAILED_MS = 60_000;

    interface Result {
        void loaded(String pkg, ShelfContent content);
    }

    private static final class Entry {
        final ShelfContent content;
        final long expires;

        Entry(ShelfContent content, long expires) {
            this.content = content;
            this.expires = expires;
        }
    }

    private final Context ctx;
    private final Handler main;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final LruCache<String, Entry> cache = new LruCache<>(16);
    private int generation;
    private Runnable pending;

    ShelfLoader(Context ctx, Handler main) {
        this.ctx = ctx.getApplicationContext();
        this.main = main;
    }

    /**
     * {@code connector}'s content for {@code pkg} to {@code result}, on the main thread: at once when it is cached
     * and fresh, else once focus has stayed for a moment and it has loaded. A newer request or {@link #cancel}
     * drops this one's result, though it is still cached.
     */
    void request(ShelfConnector connector, String pkg, Result result) {
        cancel();
        String key = connector.id() + "\n" + pkg;
        Entry e = cache.get(key);
        if (e != null && SystemClock.elapsedRealtime() < e.expires) {
            result.loaded(pkg, e.content);
            return;
        }
        final int gen = generation;
        pending = () -> io.execute(() -> {
            ShelfContent content;
            long age;
            try {
                content = connector.load(ctx, pkg);
                if (content == null) content = ShelfContent.EMPTY;
                age = Math.max(0, connector.maxAgeMs());
            } catch (IOException | RuntimeException ex) {
                Log.w(TAG, connector.id() + " failed: " + ex.getClass().getSimpleName());
                content = ShelfContent.EMPTY;
                age = FAILED_MS;
            }
            final ShelfContent loaded = content;
            final long expires = SystemClock.elapsedRealtime() + age;
            main.post(() -> {
                cache.put(key, new Entry(loaded, expires));
                if (gen == generation) result.loaded(pkg, loaded);
            });
        });
        main.postDelayed(pending, SETTLE_MS);
    }

    /** Drops the request in flight, if any. */
    void cancel() {
        generation++;
        if (pending != null) main.removeCallbacks(pending);
        pending = null;
    }

    /** Forgets everything loaded, after the settings change. */
    void clear() {
        cancel();
        cache.evictAll();
    }

    void release() {
        clear();
        io.shutdownNow();
    }
}

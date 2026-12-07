package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Log;
import android.util.LruCache;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Supplier;

/**
 * Loads the top-row apps' connector content and keeps it. While Home is in front ({@link #start} to {@link #stop})
 * it loads each one when {@link ShelfSchedule} says it is due, so content is ready before focus arrives; a refresh
 * only fills the cache, and Home shows it the next time focus comes to that app. Connectors run on a thread of their
 * own, one at a time, so a slow one never holds up the app list or the glass.
 */
final class ShelfLoader {
    private static final String TAG = "Home.Shelf";
    /** As long as the Top Shelf picture waits, so running along the top row loads nothing new. */
    private static final long SETTLE_MS = 260;
    /** The soonest a wake-up runs again, so a burst of due loads is one pass. */
    private static final long MIN_WAKE_MS = 1_000;

    interface Result {
        void loaded(String pkg, ShelfContent content);
    }

    /** An app in the top row and the connector chosen for it. */
    static final class Target {
        final ShelfConnector connector;
        final String pkg;

        Target(ShelfConnector connector, String pkg) {
            this.connector = connector;
            this.pkg = pkg;
        }

        String key() {
            return ShelfLoader.key(connector, pkg);
        }
    }

    private final Context ctx;
    private final Handler main;
    private final Supplier<List<Target>> targets;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final LruCache<String, ShelfContent> cache = new LruCache<>(16);
    private final ShelfSchedule schedule = new ShelfSchedule();
    private final Runnable wake = this::wake;
    /** Bumped by {@link #clear}, so a load started before a settings change is dropped when it lands. */
    private int epoch;
    private boolean running, released;
    private Runnable pending;
    private String waitKey;
    private Result waitResult;

    ShelfLoader(Context ctx, Handler main, Supplier<List<Target>> targets) {
        this.ctx = ctx.getApplicationContext();
        this.main = main;
        this.targets = targets;
    }

    static String key(ShelfConnector connector, String pkg) {
        return connector.id() + "\n" + pkg;
    }

    /**
     * {@code connector}'s content for {@code pkg} to {@code result}, on the main thread: at once when any is cached,
     * however old; otherwise when it has loaded, after focus has stayed a moment. Content marked stale (the app was
     * just used) waits for its load, and falls back to what was cached if that fails. A newer request or
     * {@link #cancel} drops this one's result, though what loads is still cached.
     */
    void request(ShelfConnector connector, String pkg, Result result) {
        cancel();
        String key = key(connector, pkg);
        ShelfContent have = cache.get(key);
        if (have != null && !schedule.isStale(key)) {
            result.loaded(pkg, have);
            return;
        }
        if (have == null && !schedule.isLoading(key) && !schedule.mayLoad(key, now())) {
            result.loaded(pkg, ShelfContent.EMPTY);
            return;
        }
        waitKey = key;
        waitResult = result;
        if (schedule.isLoading(key)) return;
        Target t = new Target(connector, pkg);
        if (schedule.isStale(key)) {
            load(t);
        } else {
            pending = () -> load(t);
            main.postDelayed(pending, SETTLE_MS);
        }
    }

    /** Drops the request waiting for a load, if any. */
    void cancel() {
        if (pending != null) main.removeCallbacks(pending);
        pending = null;
        waitKey = null;
        waitResult = null;
    }

    /** Loads {@code pkg}'s content again first, and holds back what is cached until then. */
    void markStale(ShelfConnector connector, String pkg) {
        schedule.markStale(key(connector, pkg));
    }

    /** Home is in front: loads what is due now, then wakes when the next thing is. */
    void start() {
        running = true;
        wake();
    }

    /** Home went behind something: no more loads start, though one running finishes into the cache. */
    void stop() {
        running = false;
        main.removeCallbacks(wake);
    }

    /** The top row changed: loads what it now needs. */
    void poke() {
        if (running) wake();
    }

    /** Forgets everything loaded, after the settings change. */
    void clear() {
        cancel();
        epoch++;
        cache.evictAll();
        schedule.clear();
        if (running) {
            main.removeCallbacks(wake);
            main.post(wake);
        }
    }

    void release() {
        released = true;
        stop();
        clear();
        io.shutdownNow();
    }

    private void wake() {
        main.removeCallbacks(wake);
        if (!running || released) return;
        Map<String, Target> byKey = new LinkedHashMap<>();
        Map<String, Long> ages = ages(byKey);
        for (String key : schedule.due(ages, now())) load(byKey.get(key));
        arm(ages);
    }

    private void arm(Map<String, Long> ages) {
        main.removeCallbacks(wake);
        if (!running || released) return;
        long next = schedule.next(ages, now());
        if (next >= 0) main.postDelayed(wake, Math.max(MIN_WAKE_MS, next - now()));
    }

    private Map<String, Long> ages(Map<String, Target> byKey) {
        Map<String, Long> ages = new LinkedHashMap<>();
        for (Target t : targets.get()) {
            String key = t.key();
            byKey.put(key, t);
            ages.put(key, Math.max(0, t.connector.maxAgeMs()));
        }
        return ages;
    }

    private void load(Target t) {
        String key = t.key();
        if (released || schedule.isLoading(key)) return;
        schedule.loading(key);
        final int started = epoch;
        io.execute(() -> {
            ShelfContent content = null;
            try {
                content = t.connector.load(ctx, t.pkg, ShelfOptions.of(Config.load(ctx)));
                if (content == null) content = ShelfContent.EMPTY;
            } catch (IOException | RuntimeException ex) {
                Log.w(TAG, t.connector.id() + " failed: " + ex.getClass().getSimpleName());
            }
            final ShelfContent loaded = content;
            main.post(() -> landed(key, t.pkg, loaded, started));
        });
    }

    private void landed(String key, String pkg, ShelfContent content, int started) {
        if (released || started != epoch) return;
        if (content != null) {
            cache.put(key, content);
            schedule.loaded(key, now());
        } else {
            schedule.failed(key, now());
        }
        if (key.equals(waitKey) && waitResult != null) {
            Result r = waitResult;
            waitKey = null;
            waitResult = null;
            ShelfContent have = cache.get(key);
            r.loaded(pkg, have != null ? have : ShelfContent.EMPTY);
        }
        if (running) arm(ages(new LinkedHashMap<>()));
    }

    private static long now() {
        return SystemClock.elapsedRealtime();
    }
}

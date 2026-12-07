package io.github.ambercaravalho.glasshome;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * When each top-row app's Top Shelf content is loaded again: once it is older than its connector's maxAgeMs, when it
 * was never loaded, or when it is marked stale (the app was just used). A failed load waits {@link #RETRY_MS}. Plain
 * Java, so the timing can be checked in a unit test; {@link ShelfLoader} runs it, only while Home is in front.
 */
final class ShelfSchedule {
    static final long RETRY_MS = 60_000;

    private static final class Slot {
        long loadedAt = -1, failedAt = -1;
        boolean stale, loading;
    }

    private final Map<String, Slot> slots = new HashMap<>();

    private Slot slot(String key) {
        Slot s = slots.get(key);
        if (s == null) {
            s = new Slot();
            slots.put(key, s);
        }
        return s;
    }

    void loading(String key) {
        slot(key).loading = true;
    }

    boolean isLoading(String key) {
        Slot s = slots.get(key);
        return s != null && s.loading;
    }

    void loaded(String key, long now) {
        Slot s = slot(key);
        s.loadedAt = now;
        s.failedAt = -1;
        s.stale = s.loading = false;
    }

    /** A failed load keeps the time of the last good one, so its content stays until a load works. */
    void failed(String key, long now) {
        Slot s = slot(key);
        s.failedAt = now;
        s.stale = s.loading = false;
    }

    /** Loaded again first, whatever its age: the app was just used, so what it shows has likely changed. */
    void markStale(String key) {
        slot(key).stale = true;
    }

    boolean isStale(String key) {
        Slot s = slots.get(key);
        return s != null && s.stale;
    }

    /** False for a minute after a failed load. */
    boolean mayLoad(String key, long now) {
        Slot s = slots.get(key);
        return s == null || s.failedAt < 0 || now - s.failedAt >= RETRY_MS;
    }

    void clear() {
        slots.clear();
    }

    /**
     * Of {@code maxAges} (key to that connector's maxAgeMs), the keys to load now: never loaded, marked stale or too
     * old, and not loading or waiting after a failure. Never loaded first, then stale, then the oldest.
     */
    List<String> due(Map<String, Long> maxAges, long now) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, Long> e : maxAges.entrySet()) {
            String key = e.getKey();
            Slot s = slots.get(key);
            if (s == null) {
                out.add(key);
                continue;
            }
            if (s.loading || !mayLoad(key, now)) continue;
            if (s.loadedAt < 0 || s.stale || now - s.loadedAt >= e.getValue()) out.add(key);
        }
        out.sort((a, b) -> Long.compare(rank(a), rank(b)));
        return out;
    }

    private long rank(String key) {
        Slot s = slots.get(key);
        if (s == null || s.loadedAt < 0) return Long.MIN_VALUE;
        if (s.stale) return Long.MIN_VALUE + 1;
        return s.loadedAt;
    }

    /** When something of {@code maxAges} is next due, or -1 when nothing will be (everything loading). */
    long next(Map<String, Long> maxAges, long now) {
        long next = -1;
        for (Map.Entry<String, Long> e : maxAges.entrySet()) {
            Slot s = slots.get(e.getKey());
            long at;
            if (s == null) {
                at = now;
            } else if (s.loading) {
                continue;
            } else {
                at = s.loadedAt < 0 || s.stale ? now : s.loadedAt + e.getValue();
                if (s.failedAt >= 0) at = Math.max(at, s.failedAt + RETRY_MS);
            }
            if (next < 0 || at < next) next = at;
        }
        return next;
    }
}

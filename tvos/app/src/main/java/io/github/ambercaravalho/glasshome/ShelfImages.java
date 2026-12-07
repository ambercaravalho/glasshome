package io.github.ambercaravalho.glasshome;

import android.content.Context;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Top Shelf pictures from the web, kept in the cache folder. A connector calls {@link #fetch} from its
 * {@code load}, so every picture is on disk before Home shows the card; Home then decodes the file like any other.
 * A picture already downloaded is not fetched again, and the ones used longest ago go first when there are too many.
 */
public final class ShelfImages {
    static final int MAX_FILES = 300, PARALLEL = 4;
    static final long MAX_BYTES = 120L << 20, WAIT_MS = 15_000, PART_AGE_MS = 60 * 60_000L;
    private static final String DIR = "shelf", PART = ".part";

    private ShelfImages() {
    }

    /**
     * The pictures at {@code urls}, by URL, downloaded unless they already are; a picture that failed or took longer
     * than {@link #WAIT_MS} is missing from the answer. At most {@link #PARALLEL} download at once. Blocks; call it
     * from {@code load} only.
     */
    public static Map<String, ShelfImage> fetch(Context ctx, Http http, Collection<String> urls) {
        File dir = new File(ctx.getCacheDir(), DIR);
        Map<String, ShelfImage> out = new HashMap<>();
        List<String> missing = new ArrayList<>();
        Set<File> used = new HashSet<>();
        long now = System.currentTimeMillis();
        for (String url : new LinkedHashSet<>(urls)) {
            if (url == null || !url.startsWith("https://")) continue;
            File f = file(dir, url);
            if (f.isFile()) {
                // When the date can't be set, the picture only looks older to prune().
                f.setLastModified(now);
                used.add(f);
                out.put(url, ShelfImage.file(f));
            } else {
                missing.add(url);
            }
        }
        if (missing.isEmpty() || (!dir.isDirectory() && !dir.mkdirs())) return out;
        ExecutorService pool = Executors.newFixedThreadPool(Math.min(PARALLEL, missing.size()));
        try {
            List<Future<File>> pending = new ArrayList<>();
            for (String url : missing) pending.add(pool.submit(() -> download(http, dir, url)));
            long deadline = System.currentTimeMillis() + WAIT_MS;
            for (int i = 0; i < pending.size(); i++) {
                try {
                    File f = pending.get(i).get(Math.max(0, deadline - System.currentTimeMillis()),
                            TimeUnit.MILLISECONDS);
                    used.add(f);
                    out.put(missing.get(i), ShelfImage.file(f));
                } catch (ExecutionException | TimeoutException e) {
                    // That card is left out; the others still show.
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            pool.shutdownNow();
        }
        prune(dir, used, System.currentTimeMillis());
        return out;
    }

    /** Deletes every picture. Off the main thread. */
    static void clear(Context ctx) {
        File[] files = new File(ctx.getCacheDir(), DIR).listFiles();
        if (files != null) for (File f : files) delete(f);
    }

    static File file(File dir, String url) {
        return new File(dir, PhotoCache.name(url));
    }

    private static File download(Http http, File dir, String url) throws IOException {
        File to = file(dir, url);
        File tmp = new File(dir, to.getName() + "." + Thread.currentThread().getId() + PART);
        http.download(url, tmp);
        Files.move(tmp.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING);
        return to;
    }

    /**
     * Deletes pictures, the ones used longest ago first, until at most {@link #MAX_FILES} taking at most
     * {@link #MAX_BYTES} are left, never one of {@code keep}; and downloads left half done for an hour.
     */
    static void prune(File dir, Set<File> keep, long now) {
        File[] files = dir.listFiles();
        if (files == null) return;
        List<File> pictures = new ArrayList<>();
        long bytes = 0;
        for (File f : files) {
            if (f.getName().endsWith(PART)) {
                if (now - f.lastModified() > PART_AGE_MS) delete(f);
                continue;
            }
            pictures.add(f);
            bytes += f.length();
        }
        long[] used = new long[pictures.size()];
        for (int i = 0; i < used.length; i++) used[i] = pictures.get(i).lastModified();
        Integer[] order = new Integer[pictures.size()];
        for (int i = 0; i < order.length; i++) order[i] = i;
        Arrays.sort(order, (a, b) -> Long.compare(used[a], used[b]));
        int count = pictures.size();
        for (int i : order) {
            if (count <= MAX_FILES && bytes <= MAX_BYTES) break;
            File f = pictures.get(i);
            if (keep.contains(f)) continue;
            bytes -= f.length();
            delete(f);
            count--;
        }
    }

    private static void delete(File f) {
        if (f.exists() && !f.delete()) f.deleteOnExit();
    }
}

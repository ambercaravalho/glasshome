package io.github.ambercaravalho.glasshome;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The screensaver's photos on disk, in the app's cache folder: the list the source last gave, which of them are
 * downloaded, and when each was last shown. The list is fetched again after a day or when the source or the
 * categories change; the photos shown longest ago go first when there are too many. One thread at a time.
 */
public final class PhotoCache {
    static final int MAX_PHOTOS = 40, MAX_LISTED = 120;
    static final long MAX_BYTES = 250L << 20, MAX_AGE_MS = 24 * 60 * 60_000L;
    private static final String DIR = "screensaver", INDEX = "index.json";

    /** One photo of the list; downloaded once it has a {@link #file}. */
    static final class Item {
        final Photo photo;
        String file;
        long shownAt;

        Item(Photo photo, String file, long shownAt) {
            this.photo = photo;
            this.file = file;
            this.shownAt = shownAt;
        }
    }

    /** A downloaded photo, for a connector that shows them. */
    public static final class Entry {
        public final Photo photo;
        public final File file;

        Entry(Photo photo, File file) {
            this.photo = photo;
            this.file = file;
        }
    }

    final File dir;
    String source = "";
    List<String> categories = Collections.emptyList();
    long fetchedAt;
    final List<Item> items = new ArrayList<>();

    PhotoCache(File dir) {
        this.dir = dir;
    }

    /** The cache as it is on disk. Off the main thread. */
    static PhotoCache open(Context ctx) {
        PhotoCache c = new PhotoCache(new File(ctx.getCacheDir(), DIR));
        c.load();
        return c;
    }

    /** The downloaded photos, most recently shown first. Off the main thread. */
    public static List<Entry> photos(Context ctx) {
        PhotoCache c = open(ctx);
        List<Item> done = c.downloaded();
        Collections.sort(done, (a, b) -> Long.compare(b.shownAt, a.shownAt));
        List<Entry> out = new ArrayList<>();
        for (Item i : done) out.add(new Entry(i.photo, c.file(i)));
        return out;
    }

    /** Deletes every photo and the list. Off the main thread. */
    static void clear(Context ctx) {
        File d = new File(ctx.getCacheDir(), DIR);
        File[] files = d.listFiles();
        if (files != null) for (File f : files) delete(f);
    }

    void load() {
        items.clear();
        File index = new File(dir, INDEX);
        if (!index.isFile()) return;
        try {
            parse(new String(Files.readAllBytes(index.toPath()), StandardCharsets.UTF_8));
        } catch (IOException e) {
            items.clear();
        }
        for (Item i : items) if (i.file != null && !file(i).isFile()) i.file = null;
    }

    void parse(String json) {
        try {
            JSONObject o = new JSONObject(json);
            source = o.optString("source", "");
            categories = new ArrayList<>();
            JSONArray cats = o.optJSONArray("categories");
            if (cats != null) for (int i = 0; i < cats.length(); i++) categories.add(cats.optString(i));
            fetchedAt = o.optLong("fetched");
            JSONArray list = o.optJSONArray("photos");
            if (list == null) return;
            for (int i = 0; i < list.length(); i++) {
                JSONObject p = list.optJSONObject(i);
                Photo photo = Photo.fromJson(p);
                if (photo == null) continue;
                String file = p.optString("file", "");
                items.add(new Item(photo, file.matches("[0-9a-f]+\\.jpg") ? file : null, p.optLong("shown")));
            }
        } catch (Exception e) {
            items.clear();
        }
    }

    String toJson() {
        try {
            JSONArray list = new JSONArray();
            for (Item i : items) {
                JSONObject p = i.photo.toJson();
                if (i.file != null) p.put("file", i.file);
                if (i.shownAt > 0) p.put("shown", i.shownAt);
                list.put(p);
            }
            return new JSONObject().put("source", source).put("categories", new JSONArray(categories))
                    .put("fetched", fetchedAt).put("photos", list).toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    void save() {
        if (!dir.isDirectory() && !dir.mkdirs()) return;
        File tmp = new File(dir, INDEX + ".tmp");
        try {
            Files.write(tmp.toPath(), toJson().getBytes(StandardCharsets.UTF_8));
            Files.move(tmp.toPath(), new File(dir, INDEX).toPath(), StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            delete(tmp);
        }
    }

    /** True when the list should be fetched again for {@code source} and {@code categories}. */
    boolean stale(String source, List<String> categories, long now) {
        return !source.equals(this.source) || !categories.equals(this.categories) || items.isEmpty()
                || now - fetchedAt > MAX_AGE_MS || now < fetchedAt;
    }

    /**
     * A new list from the source. Downloaded photos stay while the source and categories are the same; otherwise
     * they are deleted. The new photos are added after them, up to {@link #MAX_LISTED}.
     */
    void refresh(String source, List<String> categories, List<Photo> fresh, long now) {
        boolean same = source.equals(this.source) && categories.equals(this.categories);
        List<Item> kept = new ArrayList<>();
        for (Item i : items) {
            if (same && i.file != null) kept.add(i);
            else if (i.file != null) delete(file(i));
        }
        Set<String> ids = new HashSet<>();
        for (Item i : kept) ids.add(i.photo.id);
        for (Photo p : fresh) {
            if (kept.size() >= MAX_LISTED) break;
            if (ids.add(p.id)) kept.add(new Item(p, null, 0));
        }
        items.clear();
        items.addAll(kept);
        this.source = source;
        this.categories = new ArrayList<>(categories);
        fetchedAt = now;
        save();
    }

    List<Item> downloaded() {
        List<Item> out = new ArrayList<>();
        for (Item i : items) if (i.file != null) out.add(i);
        return out;
    }

    List<Item> pending() {
        List<Item> out = new ArrayList<>();
        for (Item i : items) if (i.file == null) out.add(i);
        return out;
    }

    File file(Item i) {
        return new File(dir, i.file);
    }

    /** Downloads {@code item}, then makes room. Off the main thread. */
    void download(Item item, Http http) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("no cache folder");
        String name = name(item.photo.url);
        File tmp = new File(dir, name + ".part");
        http.download(item.photo.url, tmp);
        Files.move(tmp.toPath(), new File(dir, name).toPath(), StandardCopyOption.REPLACE_EXISTING);
        item.file = name;
        evict(item);
        save();
    }

    void markShown(Item item, long now) {
        item.shownAt = now;
        save();
    }

    /** Drops {@code item} and its file, for a photo that would not download or decode. */
    void remove(Item item) {
        if (item.file != null) delete(file(item));
        items.remove(item);
        save();
    }

    /**
     * Deletes downloaded photos, the ones shown longest ago first, until there are at most {@link #MAX_PHOTOS}
     * taking at most {@link #MAX_BYTES}. Never {@code keep}, and photos not shown yet only when nothing else is left.
     */
    void evict(Item keep) {
        List<Item> done = downloaded();
        long bytes = 0;
        for (Item i : done) bytes += file(i).length();
        List<Item> order = new ArrayList<>(done);
        Collections.sort(order, (a, b) -> {
            boolean an = a.shownAt == 0, bn = b.shownAt == 0;
            if (an != bn) return an ? 1 : -1;
            return Long.compare(a.shownAt, b.shownAt);
        });
        int count = done.size();
        for (Item i : order) {
            if (count <= MAX_PHOTOS && bytes <= MAX_BYTES) break;
            if (i == keep) continue;
            bytes -= file(i).length();
            delete(file(i));
            items.remove(i);
            count--;
        }
    }

    /** The file name for the photo at {@code url}. */
    static String name(String url) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(url.getBytes(StandardCharsets.UTF_8));
            StringBuilder s = new StringBuilder();
            for (int i = 0; i < 16; i++) s.append(String.format(Locale.ROOT, "%02x", d[i]));
            return s + ".jpg";
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void delete(File f) {
        if (f.exists() && !f.delete()) f.deleteOnExit();
    }
}

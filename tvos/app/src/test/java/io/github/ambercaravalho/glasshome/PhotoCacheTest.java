package io.github.ambercaravalho.glasshome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class PhotoCacheTest {
    private static final long DAY = 24 * 60 * 60_000L;
    private static final List<String> CATS = Collections.singletonList("wikimedia/landscapes");

    @Rule
    public TemporaryFolder tmp = new TemporaryFolder();

    private static Photo photo(String id) {
        return new Photo(id, "https://example.org/" + id + ".jpg", 3840, 2160, "Title " + id, "Credit", null);
    }

    private static List<Photo> photos(String... ids) {
        List<Photo> out = new ArrayList<>();
        for (String id : ids) out.add(photo(id));
        return out;
    }

    /** Marks {@code item} downloaded with a file of {@code bytes}. */
    private static void fake(PhotoCache c, PhotoCache.Item item, int bytes) throws IOException {
        item.file = PhotoCache.name(item.photo.url);
        Files.write(c.file(item).toPath(), new byte[bytes]);
    }

    @Test
    public void staleWhenEmptyOldOrSettingsChange() {
        PhotoCache c = new PhotoCache(tmp.getRoot());
        assertTrue(c.stale("wikimedia", CATS, 1000));
        c.refresh("wikimedia", CATS, photos("a", "b"), 1000);
        assertFalse(c.stale("wikimedia", CATS, 1000 + DAY - 1));
        assertTrue(c.stale("wikimedia", CATS, 1000 + DAY + 1));
        assertTrue(c.stale("nasa", CATS, 2000));
        assertTrue(c.stale("wikimedia", Arrays.asList("wikimedia/coasts"), 2000));
        assertTrue("a clock that went back", c.stale("wikimedia", CATS, 10));
    }

    @Test
    public void indexRoundTrips() throws IOException {
        PhotoCache c = new PhotoCache(tmp.getRoot());
        c.refresh("nasa", CATS, photos("a", "b"), 5000);
        fake(c, c.items.get(0), 10);
        c.markShown(c.items.get(0), 6000);

        PhotoCache back = new PhotoCache(tmp.getRoot());
        back.load();
        assertEquals("nasa", back.source);
        assertEquals(CATS, back.categories);
        assertEquals(5000, back.fetchedAt);
        assertEquals(2, back.items.size());
        assertEquals("a", back.items.get(0).photo.id);
        assertEquals(c.items.get(0).file, back.items.get(0).file);
        assertEquals(6000, back.items.get(0).shownAt);
        assertNull(back.items.get(1).file);
        assertEquals(1, back.downloaded().size());
        assertEquals(1, back.pending().size());
    }

    @Test
    public void aMissingFileIsNotDownloaded() throws IOException {
        PhotoCache c = new PhotoCache(tmp.getRoot());
        c.refresh("nasa", CATS, photos("a"), 1);
        fake(c, c.items.get(0), 10);
        c.save();
        assertTrue(c.file(c.items.get(0)).delete());
        PhotoCache back = new PhotoCache(tmp.getRoot());
        back.load();
        assertNull(back.items.get(0).file);
    }

    @Test
    public void refreshKeepsDownloadsOnlyForTheSameSettings() throws IOException {
        PhotoCache c = new PhotoCache(tmp.getRoot());
        c.refresh("wikimedia", CATS, photos("a", "b", "c"), 1);
        fake(c, c.items.get(0), 10);
        File kept = c.file(c.items.get(0));

        c.refresh("wikimedia", CATS, photos("a", "d"), 2);
        assertEquals(Arrays.asList("a", "d"), ids(c.items));
        assertTrue(kept.isFile());

        c.refresh("nasa", CATS, photos("x"), 3);
        assertEquals(Collections.singletonList("x"), ids(c.items));
        assertFalse(kept.exists());
    }

    @Test
    public void refreshListsAtMostMaxListed() {
        PhotoCache c = new PhotoCache(tmp.getRoot());
        List<Photo> many = new ArrayList<>();
        for (int i = 0; i < PhotoCache.MAX_LISTED + 30; i++) many.add(photo("p" + i));
        c.refresh("wikimedia", CATS, many, 1);
        assertEquals(PhotoCache.MAX_LISTED, c.items.size());
    }

    @Test
    public void evictsTheLongestAgoShownFirst() throws IOException {
        PhotoCache c = new PhotoCache(tmp.getRoot());
        List<Photo> many = new ArrayList<>();
        for (int i = 0; i < PhotoCache.MAX_PHOTOS + 3; i++) many.add(photo("p" + i));
        c.refresh("wikimedia", CATS, many, 1);
        for (int i = 0; i < c.items.size(); i++) {
            fake(c, c.items.get(i), 1);
            c.items.get(i).shownAt = i < 5 ? 100 + i : 0;
        }
        PhotoCache.Item keep = c.items.get(0);
        c.evict(keep);
        assertEquals(PhotoCache.MAX_PHOTOS, c.downloaded().size());
        List<String> left = ids(c.items);
        assertTrue("kept the one asked for", left.contains("p0"));
        assertFalse(left.contains("p1"));
        assertFalse(left.contains("p2"));
        assertFalse(left.contains("p3"));
        assertTrue("not shown yet stays", left.contains("p" + (PhotoCache.MAX_PHOTOS + 2)));
    }

    @Test
    public void removeDropsTheFile() throws IOException {
        PhotoCache c = new PhotoCache(tmp.getRoot());
        c.refresh("wikimedia", CATS, photos("a"), 1);
        fake(c, c.items.get(0), 5);
        File f = c.file(c.items.get(0));
        c.remove(c.items.get(0));
        assertFalse(f.exists());
        assertTrue(c.items.isEmpty());
    }

    @Test
    public void namesAreStableHexFiles() {
        String a = PhotoCache.name("https://example.org/a.jpg");
        assertEquals(a, PhotoCache.name("https://example.org/a.jpg"));
        assertTrue(a.matches("[0-9a-f]{32}\\.jpg"));
        assertFalse(a.equals(PhotoCache.name("https://example.org/b.jpg")));
    }

    @Test
    public void aCorruptIndexIsEmpty() throws IOException {
        Files.write(new File(tmp.getRoot(), "index.json").toPath(), "not json".getBytes());
        PhotoCache c = new PhotoCache(tmp.getRoot());
        c.load();
        assertTrue(c.items.isEmpty());
    }

    private static List<String> ids(List<PhotoCache.Item> items) {
        List<String> out = new ArrayList<>();
        for (PhotoCache.Item i : items) out.add(i.photo.id);
        return out;
    }
}

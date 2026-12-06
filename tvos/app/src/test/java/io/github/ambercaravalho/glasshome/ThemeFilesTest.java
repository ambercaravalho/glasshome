package io.github.ambercaravalho.glasshome;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/** The files tools/theme.sh may write, shelf image names, captions and title text. */
public class ThemeFilesTest {

    @Test
    public void allowsOnlyThemeFiles() {
        assertEquals("config.json", ThemeFiles.path(Collections.singletonList("config.json")));
        assertEquals("wallpapers/dusk.jpg", ThemeFiles.path(Arrays.asList("wallpapers", "dusk.jpg")));
        assertEquals("wallpapers/captions.txt", ThemeFiles.path(Arrays.asList("wallpapers", "captions.txt")));
        assertEquals("wallpapers/shelf-com.spotify.tv.android.jpg",
                ThemeFiles.path(Arrays.asList("wallpapers", "shelf-com.spotify.tv.android.jpg")));
        assertNull(ThemeFiles.path(Collections.singletonList("order.txt")));
        assertNull(ThemeFiles.path(Arrays.asList("wallpapers", "..")));
        assertNull(ThemeFiles.path(Arrays.asList("wallpapers", ".hidden.jpg")));
        assertNull(ThemeFiles.path(Arrays.asList("wallpapers", "a", "b.jpg")));
        assertNull(ThemeFiles.path(Arrays.asList("other", "b.jpg")));
    }

    @Test
    public void shelfImagesAreNotLandscapes() {
        assertEquals("io.gh.reisxd.tizentube.cobalt", ThemeFiles.shelfPackage("shelf-io.gh.reisxd.tizentube.cobalt.jpg"));
        assertNull(ThemeFiles.shelfPackage("dusk.jpg"));
        assertNull(ThemeFiles.shelfPackage("shelf-.jpg"));
        assertFalse(ThemeFiles.landscape("shelf-app.stremioorigin.tv.jpg"));
        assertTrue(ThemeFiles.landscape("dusk.webp"));
        assertFalse(ThemeFiles.landscape("captions.txt"));
    }

    @Test
    public void titleArtIsNeitherShelfNorLandscape() {
        assertEquals("wallpapers/title-com.spotify.tv.android.png",
                ThemeFiles.path(Arrays.asList("wallpapers", "title-com.spotify.tv.android.png")));
        assertEquals("com.spotify.tv.android", ThemeFiles.titlePackage("title-com.spotify.tv.android.png"));
        assertNull(ThemeFiles.titlePackage("shelf-com.spotify.tv.android.jpg"));
        assertNull(ThemeFiles.shelfPackage("title-com.spotify.tv.android.png"));
        assertNull(ThemeFiles.titlePackage("title-.png"));
        assertFalse(ThemeFiles.landscape("title-app.stremioorigin.tv.png"));
    }

    @Test
    public void captionsAndPlaceNames() {
        Map<String, String> c = Captions.parse(Arrays.asList("# comment", "", "a.jpg\tMisty valley, Laos - Someone, CC BY",
                "no tab here", "b.jpg\t  "));
        assertEquals(1, c.size());
        assertEquals("Misty valley, Laos", TopShelf.place(c.get("a.jpg")));
        assertEquals("Fjord", TopShelf.place("Fjord"));
        assertNull(TopShelf.place(null));
    }
}

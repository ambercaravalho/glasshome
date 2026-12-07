package io.github.ambercaravalho.glasshome.connectors.play;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import io.github.ambercaravalho.glasshome.ShelfContent;

import org.json.JSONArray;
import org.junit.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Google Play's TV store pages, trimmed from real ones to their rows and the fields a card needs. */
public class PlayParserTest {
    private static String fixture(String name) throws Exception {
        try (InputStream in = PlayParserTest.class.getResourceAsStream("/play/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static List<String> titles(List<PlayParser.Row> rows) {
        List<String> out = new ArrayList<>();
        for (PlayParser.Row r : rows) out.add(r.title);
        return out;
    }

    private static List<String> pkgs(PlayParser.Row row) {
        List<String> out = new ArrayList<>();
        for (PlayParser.App a : row.apps) out.add(a.pkg);
        return out;
    }

    @Test
    public void readsTheRowsOfTheAppsPage() throws Exception {
        List<PlayParser.Row> rows = PlayParser.rows(fixture("apps.html"));
        assertEquals(Arrays.asList("Stream the movies & TV shows you love", "Entertainment Apps",
                "Catch live sports & highlights"), titles(rows));
        assertEquals(8, rows.get(0).apps.size());
        PlayParser.App disney = rows.get(0).apps.get(0);
        assertEquals("com.disney.disneyplus", disney.pkg);
        assertEquals("Disney+", disney.name);
        assertEquals("Entertainment", disney.category);
        assertEquals(3.41, disney.rating, 0.01);
        assertTrue(disney.icon.startsWith("https://play-lh.googleusercontent.com/"));
        assertTrue(disney.feature.startsWith("https://play-lh.googleusercontent.com/"));
        assertTrue(disney.screenshot.endsWith("rz5KOs0NC-H8"));
        assertEquals("Entertainment \u00b7 3.4 \u2605", PlayParser.subtitle(disney));
    }

    @Test
    public void readsTheRowsOfTheGamesPage() throws Exception {
        List<PlayParser.Row> rows = PlayParser.rows(fixture("games.html"));
        assertEquals(Arrays.asList("Featured Games", "Get started with these games"), titles(rows));
        assertEquals("com.yodo1.crossyroad", rows.get(0).apps.get(0).pkg);
        assertEquals("Action \u00b7 4.1 \u2605", PlayParser.subtitle(rows.get(0).apps.get(0)));
    }

    @Test
    public void theBackdropIsAWideScreenshotNeverAPhoneOrTabletOne() throws Exception {
        List<PlayParser.Row> rows = PlayParser.rows(fixture("apps.html"));
        // YouTube TV lists only phone shots, and HBO Max only 4:3 tablet ones.
        assertNull(rows.get(0).apps.get(1).screenshot);
        assertNull(rows.get(0).apps.get(2).screenshot);
        assertTrue(rows.get(0).apps.get(3).screenshot.endsWith("aAhqruWTodng"));
        for (PlayParser.Row r : rows) for (PlayParser.App a : r.apps) {
            assertNotNull(a.pkg, a.feature);
            assertTrue(a.pkg, a.feature.indexOf('=') < 0);
        }
    }

    @Test
    public void sizesAreReadHeightFirst() throws Exception {
        JSONArray image = new JSONArray("[null,2,[1080,1920],[null,null,\"https://play-lh.googleusercontent.com/a=w720\"]]");
        assertEquals(1920, PlayParser.size(image)[0]);
        assertEquals(1080, PlayParser.size(image)[1]);
        assertEquals("https://play-lh.googleusercontent.com/a", PlayParser.image(image));
        assertNull(PlayParser.image(new JSONArray("[null,2,[1,1],[null,null,\"http://example.com/a\"]]")));
        assertNull(PlayParser.size(new JSONArray("[null,2,null]")));
    }

    @Test
    public void refusesAnAppWithoutAPackageOrName() throws Exception {
        assertNull(PlayParser.app(new JSONArray("[[\"not a package\",7],null,null,\"Name\"]")));
        assertNull(PlayParser.app(new JSONArray("[[\"com.example.app\",7],null,null,null]")));
        PlayParser.App bare = PlayParser.app(new JSONArray("[[\"com.example.app\",7],null,null,\"Name\",null,null]"));
        assertNotNull(bare);
        assertNull(bare.category);
        assertTrue(Double.isNaN(bare.rating));
        assertNull(bare.icon);
        assertNull(PlayParser.subtitle(bare));
        assertTrue(PlayParser.rows("<html>no data</html>").isEmpty());
        assertTrue(PlayParser.rows("AF_initDataCallback({key: 'ds:1', data:[not json, sideChannel: {}});").isEmpty());
        assertTrue(PlayParser.rows(null).isEmpty());
    }

    @Test
    public void picksTwoAppRowsAndOneGameRowWithoutWhatIsInstalled() throws Exception {
        List<PlayParser.Row> apps = PlayParser.rows(fixture("apps.html"));
        List<PlayParser.Row> games = PlayParser.rows(fixture("games.html"));
        Set<String> installed = new HashSet<>(Arrays.asList("com.disney.disneyplus", "org.videolan.vlc"));
        List<PlayParser.Row> picked = PlayStoreConnector.pick(apps, games, installed);
        assertEquals(Arrays.asList("Stream the movies & TV shows you love", "Entertainment Apps", "Featured Games"),
                titles(picked));
        assertEquals("com.google.android.apps.youtube.unplugged", picked.get(0).apps.get(0).pkg);
        assertTrue(!pkgs(picked.get(1)).contains("org.videolan.vlc"));
        assertEquals(7, picked.get(1).apps.size());
    }

    @Test
    public void aRowLeftEmptyGivesWayToTheNext() throws Exception {
        List<PlayParser.Row> apps = PlayParser.rows(fixture("apps.html"));
        Set<String> installed = new HashSet<>(pkgs(apps.get(0)));
        List<PlayParser.Row> picked = PlayStoreConnector.pick(apps, Collections.emptyList(), installed);
        assertEquals(Arrays.asList("Entertainment Apps", "Catch live sports & highlights"), titles(picked));
    }

    @Test
    public void anAppShowsOnceAndARowKeepsTwentyAtMost() {
        List<PlayParser.App> many = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            many.add(new PlayParser.App("com.example.a" + i, "A" + i, null, Double.NaN, null, null, null));
        }
        PlayParser.Row row = new PlayParser.Row("Row", many);
        List<PlayParser.Row> picked = PlayStoreConnector.pick(Arrays.asList(row, row), Collections.singletonList(row),
                Collections.emptySet());
        assertEquals(2, picked.size());
        assertEquals(ShelfContent.MAX_ITEMS, picked.get(0).apps.size());
        assertEquals("com.example.a20", picked.get(1).apps.get(0).pkg);
        assertEquals(10, picked.get(1).apps.size());
    }

    @Test
    public void cardsLinksAndPages() {
        PlayParser.App withArt = new PlayParser.App("com.example.app", "App", "Tools", 4.0,
                "https://play-lh.googleusercontent.com/icon", "https://play-lh.googleusercontent.com/feature",
                "https://play-lh.googleusercontent.com/shot");
        assertEquals("https://play-lh.googleusercontent.com/feature=w720-rw", PlayStoreConnector.card(withArt));
        assertEquals("https://play-lh.googleusercontent.com/shot=w1280-rw", PlayStoreConnector.backdrop(withArt));
        PlayParser.App iconOnly = new PlayParser.App("com.example.app", "App", null, 4.0,
                "https://play-lh.googleusercontent.com/icon", null, null);
        assertEquals("https://play-lh.googleusercontent.com/icon=w512-rw", PlayStoreConnector.card(iconOnly));
        assertEquals("4.0 \u2605", PlayParser.subtitle(iconOnly));
        assertNull(PlayStoreConnector.card(new PlayParser.App("com.example.app", "App", null, 1, null, null, null)));
        assertEquals("market://details?id=com.example.app", PlayStoreConnector.link("com.example.app"));
        assertEquals("https://play.google.com/store/games?device=tv&hl=en&gl=US",
                PlayStoreConnector.page("games", "US"));
    }
}

package io.github.ambercaravalho.glasshome.connectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.json.JSONArray;
import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;

/** The Stremio connector's readers on a trimmed copy of what the Stremio API and Cinemeta answer. */
public class StremioConnectorTest {

    /** datastoreGet's library: two in progress, one kept unwatched, one removed, and Origin's sealed profile. */
    private static final String LIBRARY = "{\"result\":["
            + "{\"_id\":\"tt0944947\",\"name\":\"Game of Thrones\",\"type\":\"series\",\"poster\":\"\","
            + "\"removed\":false,\"temp\":false,\"_mtime\":\"2026-12-06T20:00:00.000Z\","
            + "\"state\":{\"lastWatched\":\"2026-12-06T20:00:00.000Z\",\"timeOffset\":1200000,\"duration\":3000000,"
            + "\"video_id\":\"tt0944947:2:5\"}},"
            + "{\"_id\":\"tt1375666\",\"name\":\"Inception\",\"type\":\"movie\","
            + "\"poster\":\"https://images.metahub.space/poster/small/tt1375666/img\",\"removed\":true,\"temp\":true,"
            + "\"_mtime\":\"2026-12-07T08:00:00.000Z\",\"state\":{\"lastWatched\":\"2026-12-07T08:00:00.000Z\","
            + "\"timeOffset\":3600000,\"duration\":8880000,\"video_id\":\"tt1375666\"}},"
            + "{\"_id\":\"tt0133093\",\"name\":\"The Matrix\",\"type\":\"movie\",\"poster\":\"http://example.com/m.jpg\","
            + "\"removed\":false,\"temp\":false,\"_mtime\":\"2026-11-01T10:00:00.000Z\",\"state\":{\"timeOffset\":0}},"
            + "{\"_id\":\"kitsu:1376\",\"name\":\"Frieren\",\"type\":\"series\",\"poster\":\"https://example.com/f.jpg\","
            + "\"removed\":false,\"temp\":false,\"_mtime\":\"2026-11-20T10:00:00.000Z\",\"state\":{}},"
            + "{\"_id\":\"tt0111161\",\"name\":\"The Shawshank Redemption\",\"type\":\"movie\",\"removed\":true,"
            + "\"temp\":false,\"_mtime\":\"2026-10-01T10:00:00.000Z\",\"state\":{\"timeOffset\":60000}},"
            + "{\"_id\":\"6751c0ffee0123456789abcd\",\"name\":\"U2FsdGVkX1+q3Zx9WmR0dGxlS2lkcw==\",\"type\":\"other\","
            + "\"removed\":true,"
            + "\"temp\":false,\"_mtime\":\"2026-12-01T10:00:00.000Z\",\"state\":{\"timeOffset\":5}},"
            + "{\"_id\":\"tt1/../x\",\"name\":\"Unsafe\",\"type\":\"movie\",\"state\":{\"timeOffset\":5}},"
            + "{\"_id\":\"tt0903747\",\"name\":\" \",\"type\":\"series\",\"state\":{\"timeOffset\":5}}"
            + "]}";

    private static final String CINEMETA = "{\"metas\":["
            + "{\"id\":\"tt15239678\",\"name\":\"Dune: Part Two\",\"poster\":\"https://images.metahub.space/poster/"
            + "small/tt15239678/img\",\"type\":\"movie\"},"
            + "{\"id\":\"bad id\",\"name\":\"Spaces\"},"
            + "{\"id\":\"tt0000002\",\"name\":\"\"},"
            + "{\"id\":\"tt6263850\",\"name\":\"Deadpool & Wolverine\"}]}";

    private static List<StremioConnector.Title> library() throws IOException {
        return StremioConnector.titles((JSONArray) StremioConnector.result(LIBRARY));
    }

    private static StremioConnector.Title byId(List<StremioConnector.Title> titles, String id) {
        for (StremioConnector.Title t : titles) if (t.id.equals(id)) return t;
        fail("no " + id);
        return null;
    }

    private static List<String> ids(List<StremioConnector.Title> titles) {
        List<String> out = new ArrayList<>();
        for (StremioConnector.Title t : titles) out.add(t.id);
        return out;
    }

    @Test
    public void readsTheResultOrTheError() throws IOException {
        assertEquals(0, ((JSONArray) StremioConnector.result("{\"result\":[]}")).length());
        try {
            StremioConnector.result("{\"error\":{\"code\":101,\"message\":\"Code not yet approved\"}}");
            fail();
        } catch (StremioConnector.Refused e) {
            assertEquals(StremioConnector.PENDING, e.code);
        }
        for (String bad : new String[] {"{\"result\":null}", "{}", "not json", "[]"}) {
            try {
                StremioConnector.result(bad);
                fail(bad);
            } catch (StremioConnector.Refused e) {
                fail(bad);
            } catch (IOException expected) {
                // Not an answer at all.
            }
        }
    }

    @Test
    public void sealedProfilesAndBadEntriesNeverBecomeCards() throws IOException {
        List<StremioConnector.Title> all = library();
        assertEquals(Arrays.asList("tt0944947", "tt1375666", "tt0133093", "kitsu:1376", "tt0111161"), ids(all));
        for (StremioConnector.Title t : all) assertFalse(t.type.equals("other"));
        List<StremioConnector.Title> watching = StremioConnector.continueWatching(all);
        List<String> shown = ids(watching);
        shown.addAll(ids(StremioConnector.library(all, watching)));
        assertFalse(shown.contains("6751c0ffee0123456789abcd"));
    }

    @Test
    public void continueWatchingIsStartedTitlesNewestFirst() throws IOException {
        List<StremioConnector.Title> watching = StremioConnector.continueWatching(library());
        assertEquals(Arrays.asList("tt1375666", "tt0944947"), ids(watching));
    }

    @Test
    public void theLibraryIsKeptTitlesNotInContinueWatching() throws IOException {
        List<StremioConnector.Title> all = library();
        List<StremioConnector.Title> lib = StremioConnector.library(all, StremioConnector.continueWatching(all));
        assertEquals(Arrays.asList("kitsu:1376", "tt0133093"), ids(lib));
    }

    @Test
    public void rowsAreCapped() throws Exception {
        StringBuilder b = new StringBuilder("[");
        for (int i = 0; i < 30; i++) {
            if (i > 0) b.append(',');
            b.append("{\"_id\":\"tt").append(1000 + i).append("\",\"name\":\"T").append(i)
                    .append("\",\"type\":\"movie\",\"state\":{\"timeOffset\":").append(i < 15 ? 5 : 0).append("}}");
        }
        List<StremioConnector.Title> all = StremioConnector.titles(new JSONArray(b.append(']').toString()));
        List<StremioConnector.Title> watching = StremioConnector.continueWatching(all);
        assertEquals(StremioConnector.CONTINUE, watching.size());
        assertEquals(StremioConnector.LIBRARY, StremioConnector.library(all, watching).size());
    }

    @Test
    public void picksPicturesForEachTitle() throws IOException {
        List<StremioConnector.Title> all = library();
        StremioConnector.Title got = byId(all, "tt0944947"), inception = byId(all, "tt1375666");
        StremioConnector.Title matrix = byId(all, "tt0133093"), frieren = byId(all, "kitsu:1376");
        assertEquals("https://episodes.metahub.space/tt0944947/2/5/w780.jpg", StremioConnector.still(got));
        assertNull(StremioConnector.still(inception));
        assertEquals("https://images.metahub.space/background/medium/tt1375666/img",
                StremioConnector.background(inception.id));
        assertNull(StremioConnector.background(frieren.id));
        assertEquals("https://images.metahub.space/poster/small/tt1375666/img", StremioConnector.poster(inception));
        assertEquals("https://images.metahub.space/poster/medium/tt0133093/img", StremioConnector.poster(matrix));
        assertEquals("https://example.com/f.jpg", StremioConnector.poster(frieren));
    }

    @Test
    public void theFallbackPictureIsTheNextOneThere() {
        List<String> choices = Arrays.asList(null, "b", "c");
        assertEquals("b", StremioConnector.nth(choices, 0));
        assertEquals("c", StremioConnector.nth(choices, 1));
        assertNull(StremioConnector.nth(choices, 2));
    }

    @Test
    public void subtitlesSayWhereYouAre() throws IOException {
        List<StremioConnector.Title> all = library();
        assertEquals("S2, E5", StremioConnector.subtitle(byId(all, "tt0944947")));
        assertEquals("88 min left", StremioConnector.subtitle(byId(all, "tt1375666")));
        assertNull(StremioConnector.subtitle(byId(all, "tt0133093")));
    }

    @Test
    public void originResumesAndTheOfficialAppOpensTheTitle() throws IOException {
        List<StremioConnector.Title> all = library();
        StremioConnector.Title got = byId(all, "tt0944947");
        assertEquals("stremio://play/series/tt0944947/tt0944947:2:5",
                StremioConnector.continueLink(StremioConnector.ORIGIN, got));
        assertEquals("stremio:///detail/series/tt0944947/tt0944947:2:5",
                StremioConnector.continueLink(StremioConnector.OFFICIAL, got));
        assertEquals("stremio:///detail/movie/tt0133093", StremioConnector.detailLink(byId(all, "tt0133093")));
    }

    @Test
    public void readsCinemetasCatalog() throws IOException {
        List<StremioConnector.Title> top = StremioConnector.catalog(CINEMETA, "movie");
        assertEquals(Arrays.asList("tt15239678", "tt6263850"), ids(top));
        assertEquals("movie", top.get(1).type);
        assertEquals("https://images.metahub.space/poster/medium/tt6263850/img", StremioConnector.poster(top.get(1)));
        // Each popular title's full-screen backdrop, behind its poster card.
        assertEquals("https://images.metahub.space/background/medium/tt6263850/img",
                StremioConnector.background(top.get(1).id));
        assertNull(StremioConnector.background("tt6263850/../x"));
        assertTrue(StremioConnector.catalog("{}", "series").isEmpty());
        try {
            StremioConnector.catalog("nope", "movie");
            fail();
        } catch (IOException expected) {
            // Not JSON.
        }
    }

    @Test
    public void theFixturesHoldNoAccountKeys() {
        Pattern key = Pattern.compile("authKey|[0-9a-f]{32,}", Pattern.CASE_INSENSITIVE);
        assertFalse(key.matcher(LIBRARY + CINEMETA).find());
    }
}

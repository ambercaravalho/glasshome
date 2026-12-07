package io.github.ambercaravalho.glasshome.connectors.listenbrainz;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import io.github.ambercaravalho.glasshome.connectors.listenbrainz.ListenBrainzParser.Album;
import io.github.ambercaravalho.glasshome.connectors.listenbrainz.ListenBrainzParser.Track;

import org.junit.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** ListenBrainz's answers, trimmed from real ones, with the listener's name replaced. */
public class ListenBrainzParserTest {
    private static final String TUNGUSKA = "bf860181-dfa9-4915-b73f-cfebcfbafe5c";

    static String fixture(String name) throws Exception {
        try (InputStream in = ListenBrainzParserTest.class.getResourceAsStream("/listenbrainz/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static List<String> titles(List<Track> tracks) {
        List<String> out = new ArrayList<>();
        for (Track t : tracks) out.add(t.title);
        return out;
    }

    @Test
    public void readsTheListensWithTheirCovers() throws Exception {
        List<Track> listens = ListenBrainzParser.listens(fixture("listens.json"));
        assertEquals(20, listens.size());
        Track first = listens.get(0);
        assertEquals("Sehnsucht", first.title);
        assertEquals("Sainkho Namchilak / Grace Yoon / Iris Disse", first.artist);
        assertEquals("Tunguska-Guska (Eine Meteoriten-Oper)", first.album);
        assertEquals("b183776f-97f4-4d77-920e-0c58d871b6a1", first.recording);
        assertEquals(1796647705L, first.listenedAt);
        // Mapped to a release whose cover has no id: its front cover.
        assertEquals("https://coverartarchive.org/release/" + TUNGUSKA + "/front-500", first.cover.url(500));

        Track hotJazz = listens.get(2);
        assertEquals("Hot Jazz", hotJazz.title);
        assertEquals("https://coverartarchive.org/release/aa6fc4b8-519e-4ccd-aa54-ce2df00677b0/40616099533-500.jpg",
                hotJazz.cover.url(500));
        assertEquals("https://coverartarchive.org/release/aa6fc4b8-519e-4ccd-aa54-ce2df00677b0/40616099533-1200.jpg",
                hotJazz.cover.url(1200));
        for (Track t : listens) assertTrue(t.title, t.listenedAt > 0);
    }

    @Test
    public void readsWhatIsPlayingOrNothing() throws Exception {
        assertNull(ListenBrainzParser.playingNow(fixture("playing-idle.json")));
        Track playing = ListenBrainzParser.playingNow(fixture("playing.json"));
        assertNotNull(playing);
        assertEquals("Sehnsucht", playing.title);
        assertEquals(0, playing.listenedAt);
        assertNull(playing.recording);
        assertNull(playing.cover);
        assertNull(ListenBrainzParser.playingNow(""));
        assertNull(ListenBrainzParser.playingNow("{\"payload\":{}}"));
    }

    @Test
    public void readsUserAndSitewideAlbums() throws Exception {
        List<Album> top = ListenBrainzParser.albums(fixture("releases.json"));
        assertEquals(3, top.size());
        assertEquals("Cure for Pain", top.get(0).title);
        assertEquals("Morphine", top.get(0).artist);
        assertEquals(15, top.get(0).listens);
        assertEquals("https://coverartarchive.org/release/c6f2297e-4083-439e-b141-f947de988576/14670890955-500.jpg",
                top.get(0).cover.url(500));
        assertEquals("Green Electric Chapel", top.get(2).title);
        assertNull(top.get(2).cover);

        List<Album> site = ListenBrainzParser.albums(fixture("sitewide.json"));
        assertEquals(5, site.size());
        assertEquals("ARIRANG", site.get(0).title);
        assertEquals("BTS", site.get(0).artist);
        assertEquals("Indigo", site.get(3).title);
        assertNull(site.get(3).cover);
    }

    @Test
    public void noStatsYetIsNoAlbums() throws Exception {
        assertTrue(ListenBrainzParser.albums("").isEmpty());
        assertTrue(ListenBrainzParser.albums(null).isEmpty());
        assertTrue(ListenBrainzParser.albums("{\"payload\":{\"releases\":[]}}").isEmpty());
        assertTrue(ListenBrainzParser.listens("{}").isEmpty());
    }

    @Test
    public void jsonNullsAndBadIdsAreMissing() throws Exception {
        String json = "{\"payload\":{\"listens\":["
                + "{\"listened_at\":5,\"track_metadata\":{\"track_name\":null,\"artist_name\":\"A\"}},"
                + "{\"listened_at\":6,\"track_metadata\":{\"track_name\":\"T\",\"artist_name\":\"A\","
                + "\"release_name\":null,\"mbid_mapping\":{\"recording_mbid\":null,\"caa_id\":7,"
                + "\"caa_release_mbid\":\"not an id\"},\"additional_info\":{\"release_mbid\":null}}}]}}";
        List<Track> listens = ListenBrainzParser.listens(json);
        assertEquals(1, listens.size());
        assertNull(listens.get(0).album);
        assertNull(listens.get(0).recording);
        assertNull(listens.get(0).cover);
        String albums = "{\"payload\":{\"releases\":[{\"release_name\":\"R\",\"artist_name\":null},"
                + "{\"release_name\":\"S\",\"artist_name\":\"B\",\"caa_id\":null,\"caa_release_mbid\":null,"
                + "\"listen_count\":null}]}}";
        List<Album> out = ListenBrainzParser.albums(albums);
        assertEquals(1, out.size());
        assertNull(out.get(0).cover);
        assertEquals(0, out.get(0).listens);
        assertEquals(TUNGUSKA, ListenBrainzParser.mbid(" " + TUNGUSKA.toUpperCase() + " "));
        assertNull(ListenBrainzParser.mbid("bf860181"));
    }

    @Test
    public void recentListsEachSongOnceWithoutThePlayingOne() throws Exception {
        List<Track> listens = ListenBrainzParser.listens(fixture("listens.json"));
        List<Track> recent = ListenBrainzParser.recent(listens, null, 20);
        assertEquals(18, recent.size());
        assertEquals("Sehnsucht", recent.get(0).title);
        assertEquals(1, Collections.frequency(titles(recent), "Denimclad Baboons"));
        assertEquals(1, Collections.frequency(titles(recent), "Let\u2019s Get It Right"));

        Track playing = ListenBrainzParser.playingNow(fixture("playing.json"));
        List<Track> without = ListenBrainzParser.recent(listens, playing, 20);
        assertEquals(17, without.size());
        assertEquals("Agu Kara Khan", without.get(0).title);
        assertEquals(5, ListenBrainzParser.recent(listens, playing, 5).size());
    }

    @Test
    public void aSongWithoutACoverTakesItsAlbumsFromAnotherListen() throws Exception {
        List<Track> listens = ListenBrainzParser.listens(fixture("listens.json"));
        Track playing = ListenBrainzParser.playingNow(fixture("playing.json"));
        ListenBrainzParser.Cover c = ListenBrainzParser.match(playing.album, playing.artist, listens);
        assertNotNull(c);
        assertEquals(TUNGUSKA, c.release);
        assertNotNull(ListenBrainzParser.match(" profound mysteries ii", null, listens));
        assertNull(ListenBrainzParser.match("Profound Mysteries II", "Someone Else", listens));
        assertNull(ListenBrainzParser.match("Green Electric Chapel", "Saint Howl", listens));
        assertNull(ListenBrainzParser.match(null, "Röyksopp", listens));
    }

    @Test
    public void saysHowLongAgo() {
        long now = 1_000_000_000L * 1000;
        long s = now / 1000;
        assertEquals("Just now", ListenBrainzParser.ago(s - 5, now));
        assertEquals("Just now", ListenBrainzParser.ago(s + 30, now));
        assertEquals("1 min ago", ListenBrainzParser.ago(s - 60, now));
        assertEquals("59 min ago", ListenBrainzParser.ago(s - 3599, now));
        assertEquals("1 hr ago", ListenBrainzParser.ago(s - 3600, now));
        assertEquals("23 hr ago", ListenBrainzParser.ago(s - 86399, now));
        assertEquals("Yesterday", ListenBrainzParser.ago(s - 86400, now));
        assertEquals("6 days ago", ListenBrainzParser.ago(s - 6 * 86400, now));
        assertEquals("1 wk ago", ListenBrainzParser.ago(s - 7 * 86400, now));
        assertEquals("2 mo ago", ListenBrainzParser.ago(s - 60 * 86400, now));
        assertNull(ListenBrainzParser.ago(0, now));
        assertNull(ListenBrainzParser.ago(s + 3600, now));
    }
}

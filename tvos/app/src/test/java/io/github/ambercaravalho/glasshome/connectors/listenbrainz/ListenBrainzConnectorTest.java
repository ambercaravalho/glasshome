package io.github.ambercaravalho.glasshome.connectors.listenbrainz;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import io.github.ambercaravalho.glasshome.ShelfContent;
import io.github.ambercaravalho.glasshome.ShelfItem;
import io.github.ambercaravalho.glasshome.connectors.listenbrainz.ListenBrainzConnector.Card;
import io.github.ambercaravalho.glasshome.connectors.listenbrainz.ListenBrainzConnector.Section;
import io.github.ambercaravalho.glasshome.connectors.listenbrainz.ListenBrainzParser.Album;
import io.github.ambercaravalho.glasshome.connectors.listenbrainz.ListenBrainzParser.Track;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class ListenBrainzConnectorTest {
    /** A minute after the newest listen in the fixture. */
    private static final long NOW = (1796647705L + 60) * 1000;

    private static List<String> titles(List<Section> sections) {
        List<String> out = new ArrayList<>();
        for (Section s : sections) out.add(s.title);
        return out;
    }

    @Test
    public void aUserGetsNowPlayingRecentAndTopAlbums() throws Exception {
        List<Track> listens = ListenBrainzParser.listens(ListenBrainzParserTest.fixture("listens.json"));
        Track playing = ListenBrainzParser.playingNow(ListenBrainzParserTest.fixture("playing.json"));
        List<Album> top = ListenBrainzParser.albums(ListenBrainzParserTest.fixture("releases.json"));
        List<Section> s = ListenBrainzConnector.sections(true, playing, listens, top, Collections.emptyList(), NOW);
        assertEquals(Arrays.asList(ListenBrainzConnector.NOW_PLAYING, ListenBrainzConnector.RECENT,
                ListenBrainzConnector.TOP), titles(s));
        assertTrue(s.size() <= ShelfContent.MAX_SECTIONS);

        Card now = s.get(0).cards.get(0);
        assertEquals(1, s.get(0).cards.size());
        assertEquals("Sehnsucht", now.title);
        assertEquals("Sainkho Namchilak / Grace Yoon / Iris Disse", now.subtitle);
        assertEquals(ShelfItem.Play.Kind.TRACK, now.play.kind);
        assertEquals("Tunguska-Guska (Eine Meteoriten-Oper)", now.play.album);
        // Its cover is the one the same album's listen has.
        assertEquals("bf860181-dfa9-4915-b73f-cfebcfbafe5c", now.cover.release);

        List<Card> recent = s.get(1).cards;
        assertEquals(17, recent.size());
        assertEquals("Agu Kara Khan", recent.get(0).title);
        assertEquals("Sainkho Namchilak / Grace Yoon / Iris Disse \u00b7 5 min ago", recent.get(0).subtitle);

        List<Card> albums = s.get(2).cards;
        assertEquals("Cure for Pain", albums.get(0).title);
        assertEquals("Morphine \u00b7 15 plays", albums.get(0).subtitle);
        assertEquals(ShelfItem.Play.Kind.ALBUM, albums.get(0).play.kind);
        assertEquals("Cure for Pain Morphine", albums.get(0).play.query());
        assertNull(albums.get(2).cover);

        Set<String> ids = new HashSet<>();
        for (Section sec : s) for (Card c : sec.cards) assertTrue(c.id, ids.add(c.id));
    }

    @Test
    public void rowsWithNothingAreLeftOut() throws Exception {
        List<Track> listens = ListenBrainzParser.listens(ListenBrainzParserTest.fixture("listens.json"));
        List<Section> s = ListenBrainzConnector.sections(true, null, listens, Collections.emptyList(),
                Collections.emptyList(), NOW);
        assertEquals(Collections.singletonList(ListenBrainzConnector.RECENT), titles(s));
        assertEquals(18, s.get(0).cards.size());
        assertTrue(ListenBrainzConnector.sections(true, null, Collections.emptyList(), Collections.emptyList(),
                Collections.emptyList(), NOW).isEmpty());
    }

    @Test
    public void withoutAUserItIsTheSitesTopAlbums() throws Exception {
        List<Album> site = ListenBrainzParser.albums(ListenBrainzParserTest.fixture("sitewide.json"));
        List<Section> s = ListenBrainzConnector.sections(false, null, Collections.emptyList(),
                Collections.emptyList(), site, NOW);
        assertEquals(Collections.singletonList(ListenBrainzConnector.SITEWIDE), titles(s));
        List<Card> cards = s.get(0).cards;
        // Two editions of ARIRANG are one card.
        assertEquals(4, cards.size());
        assertEquals("ARIRANG", cards.get(0).title);
        assertEquals("BTS", cards.get(0).subtitle);
        assertEquals("Indigo", cards.get(2).title);
        assertNull(cards.get(2).cover);
        assertTrue(ListenBrainzConnector.sections(false, null, Collections.emptyList(), Collections.emptyList(),
                Collections.emptyList(), NOW).isEmpty());
    }

    @Test
    public void rowsStopAtTheShelfsLimit() {
        List<Album> many = new ArrayList<>();
        for (int i = 0; i < 30; i++) many.add(new Album("Album " + i, "Artist", null, 3));
        List<Section> s = ListenBrainzConnector.sections(false, null, Collections.emptyList(),
                Collections.emptyList(), many, NOW);
        assertEquals(ShelfContent.MAX_ITEMS, s.get(0).cards.size());
    }

    @Test
    public void buildsTheApiAddresses() {
        assertEquals("https://api.listenbrainz.org/1/user/some%20one/listens?count=30",
                ListenBrainzConnector.listensUrl("some one"));
        assertEquals("https://api.listenbrainz.org/1/user/a%2Fb/playing-now",
                ListenBrainzConnector.playingNowUrl("a/b"));
        assertEquals("https://api.listenbrainz.org/1/stats/user/listener/releases?range=week&count=20",
                ListenBrainzConnector.topUrl("listener"));
        assertEquals("https://api.listenbrainz.org/1/stats/sitewide/release-groups?range=week&count=20",
                ListenBrainzConnector.sitewideUrl());
    }

    @Test
    public void tilesKeepTheirColorPerAlbum() {
        assertEquals(ListenBrainzConnector.color("Blue"), ListenBrainzConnector.color(" blue "));
        Set<Integer> colors = new HashSet<>();
        for (int i = 0; i < 40; i++) colors.add(ListenBrainzConnector.color("Album " + i));
        assertTrue(colors.size() > 1);
        for (int c : colors) assertNotEquals(0, c >>> 24);
        assertNull(ListenBrainzConnector.plays(0));
        assertEquals("1 play", ListenBrainzConnector.plays(1));
        assertEquals("Artist", ListenBrainzConnector.join("Artist", null));
        assertEquals("1 play", ListenBrainzConnector.join(null, "1 play"));
    }

    @Test
    public void servesTheMusicAppsOnly() {
        ListenBrainzConnector c = new ListenBrainzConnector();
        assertTrue(c.serves(ListenBrainzConnector.SPOTIFY));
        assertTrue(c.serves(ListenBrainzConnector.YOUTUBE_MUSIC));
        assertTrue(c.serves(ListenBrainzConnector.DEEZER));
        assertTrue(c.serves(ListenBrainzConnector.AURRAL));
        assertTrue(!c.serves("com.google.android.youtube.tv"));
        assertEquals(new HashSet<>(ListenBrainzConnector.PACKAGES).size(), ListenBrainzConnector.PACKAGES.size());
    }
}

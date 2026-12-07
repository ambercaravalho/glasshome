package io.github.ambercaravalho.glasshome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import io.github.ambercaravalho.glasshome.connectors.SettingsConnector;
import io.github.ambercaravalho.glasshome.connectors.StremioConnector;
import io.github.ambercaravalho.glasshome.connectors.listenbrainz.ListenBrainzConnector;
import io.github.ambercaravalho.glasshome.connectors.livetv.LiveTvConnector;
import io.github.ambercaravalho.glasshome.connectors.play.PlayStoreConnector;
import io.github.ambercaravalho.glasshome.connectors.youtube.YouTubeConnector;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public class ConnectorsTest {
    /** A connector for the packages it is given. */
    private static ShelfConnector connector(String id, String... pkgs) {
        Set<String> served = new HashSet<>(Arrays.asList(pkgs));
        return new ShelfConnector() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public String label() {
                return id;
            }

            @Override
            public boolean serves(String pkg) {
                return served.contains(pkg);
            }

            @Override
            public ShelfContent load(Context ctx, String pkg) {
                return ShelfContent.EMPTY;
            }
        };
    }

    private static final ShelfConnector VIDEOS = connector("videos", "com.example.tube", "com.example.tube2");
    private static final ShelfConnector MUSIC = connector("music", "com.example.music");
    private static final List<ShelfConnector> ALL = Arrays.asList(VIDEOS, MUSIC);

    @Test
    public void picksTheChosenConnector() {
        Map<String, String> chosen = new HashMap<>();
        chosen.put("com.example.tube", "videos");
        chosen.put("com.example.music", "music");
        assertSame(VIDEOS, Connectors.forPackage(ALL, chosen, "com.example.tube"));
        assertSame(MUSIC, Connectors.forPackage(ALL, chosen, "com.example.music"));
    }

    @Test
    public void noneUnknownOrNotServedIsThePicture() {
        Map<String, String> chosen = new HashMap<>();
        chosen.put("com.example.tube", "gone");
        chosen.put("com.example.music", "videos");
        assertNull(Connectors.forPackage(ALL, chosen, "com.example.tube"));
        assertNull(Connectors.forPackage(ALL, chosen, "com.example.music"));
        assertNull(Connectors.forPackage(ALL, chosen, "com.example.other"));
        assertNull(Connectors.forPackage(ALL, chosen, null));
        assertNull(Connectors.byId(ALL, null));
    }

    @Test
    public void listsTheConnectorsForAnApp() {
        assertEquals(Collections.singletonList(VIDEOS), Connectors.serving(ALL, "com.example.tube2"));
        assertTrue(Connectors.serving(ALL, "com.example.other").isEmpty());
    }

    @Test
    public void readsTheChoiceFromConfig() {
        Config c = Config.parse("{\"shelf_connectors\":{\"com.stremio.one\":\"stremio\"}}", Config.defaults());
        ShelfConnector stremio = Connectors.forPackage(c, StremioConnector.OFFICIAL);
        assertNotNull(stremio);
        assertEquals(StremioConnector.ID, stremio.id());
        assertNull(Connectors.forPackage(c, StremioConnector.ORIGIN));
        assertEquals(StremioConnector.ID, Connectors.forPackage(Config.defaults(), StremioConnector.ORIGIN).id());
        assertNull(Connectors.forPackage(Config.defaults(), "com.example.app"));
    }

    @Test
    public void bothStremioAppsUseStremioByDefault() {
        for (String pkg : Arrays.asList(StremioConnector.ORIGIN, StremioConnector.OFFICIAL)) {
            ShelfConnector c = Connectors.forPackage(Config.parse("{}", Config.defaults()), pkg);
            assertNotNull(pkg, c);
            assertEquals(StremioConnector.ID, c.id());
        }
        Config onlyOrigin = Config.parse("{\"shelf_connectors\":{\"app.stremioorigin.tv\":\"stremio\"}}",
                Config.defaults());
        assertNull(Connectors.forPackage(onlyOrigin, StremioConnector.OFFICIAL));
    }

    @Test
    public void stremioServesItsTwoApps() {
        ShelfConnector stremio = Connectors.byId(Connectors.ALL, StremioConnector.ID);
        assertNotNull(stremio);
        assertTrue(stremio.serves(StremioConnector.ORIGIN));
        assertTrue(stremio.serves(StremioConnector.OFFICIAL));
        assertTrue(!stremio.serves("com.example.app"));
        assertNotNull(stremio.account());
    }

    @Test
    public void youTubeServesTheYouTubeAppsByDefault() {
        ShelfConnector youtube = Connectors.byId(Connectors.ALL, YouTubeConnector.ID);
        assertNotNull(youtube);
        assertNull(youtube.account());
        for (String pkg : YouTubeConnector.PACKAGES) {
            assertTrue(pkg, youtube.serves(pkg));
            assertSame(youtube, Connectors.forPackage(Config.defaults(), pkg));
        }
        assertTrue(!youtube.serves(StremioConnector.ORIGIN));
    }

    @Test
    public void thePlayStoreAndTvSettingsHaveTheirOwnByDefault() {
        ShelfConnector play = Connectors.forPackage(Config.defaults(), PlayStoreConnector.PACKAGE);
        assertNotNull(play);
        assertEquals(PlayStoreConnector.ID, play.id());
        assertNull(play.account());
        ShelfConnector settings = Connectors.forPackage(Config.defaults(), SettingsConnector.PACKAGE);
        assertNotNull(settings);
        assertEquals(SettingsConnector.ID, settings.id());
        assertTrue(!play.serves(SettingsConnector.PACKAGE));
        assertTrue(!settings.serves(PlayStoreConnector.PACKAGE));
    }

    @Test
    public void theMusicAppsHaveListenBrainzByDefault() {
        for (String pkg : ListenBrainzConnector.PACKAGES) {
            ShelfConnector c = Connectors.forPackage(Config.defaults(), pkg);
            assertNotNull(pkg, c);
            assertEquals(ListenBrainzConnector.ID, c.id());
            assertEquals(Collections.singletonList(c), Connectors.serving(Connectors.ALL, pkg));
        }
        ShelfConnector lb = Connectors.byId(Connectors.ALL, ListenBrainzConnector.ID);
        assertNull(lb.account());
        assertTrue(!lb.serves(PlayStoreConnector.PACKAGE));
        assertTrue(lb.maxAgeMs() <= 5 * 60_000L);
    }

    @Test
    public void theLiveTvAppsHaveLiveTvByDefault() {
        for (String pkg : LiveTvConnector.PACKAGES) {
            ShelfConnector c = Connectors.forPackage(Config.defaults(), pkg);
            assertNotNull(pkg, c);
            assertEquals(LiveTvConnector.ID, c.id());
            assertEquals(Collections.singletonList(c), Connectors.serving(Connectors.ALL, pkg));
        }
        ShelfConnector live = Connectors.byId(Connectors.ALL, LiveTvConnector.ID);
        assertNull(live.account());
        assertTrue(!live.serves(PlayStoreConnector.PACKAGE));
        assertTrue(live.maxAgeMs() <= 10 * 60_000L);
    }

    @Test
    public void builtInConnectorsHaveUniqueStableIds() {
        Pattern id = Pattern.compile("[a-z0-9-]+");
        Set<String> ids = new HashSet<>();
        for (ShelfConnector c : Connectors.ALL) {
            assertTrue(c.id(), id.matcher(c.id()).matches());
            assertTrue("two connectors are " + c.id(), ids.add(c.id()));
            assertNotNull(c.label());
            assertTrue(c.maxAgeMs() > 0);
        }
        assertTrue(ids.contains(StremioConnector.ID));
    }
}

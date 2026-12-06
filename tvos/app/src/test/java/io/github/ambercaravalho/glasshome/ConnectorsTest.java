package io.github.ambercaravalho.glasshome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.Context;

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
        Config c = Config.parse("{\"shelf_connectors\":{\"com.example.app\":\"sample\"}}", Config.defaults());
        ShelfConnector sample = Connectors.forPackage(c, "com.example.app");
        assertNotNull(sample);
        assertEquals("sample", sample.id());
        assertNull(Connectors.forPackage(Config.defaults(), "com.example.app"));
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
    }
}

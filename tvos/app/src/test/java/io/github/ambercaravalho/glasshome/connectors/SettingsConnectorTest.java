package io.github.ambercaravalho.glasshome.connectors;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import io.github.ambercaravalho.glasshome.ShelfContent;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

public class SettingsConnectorTest {
    private static List<String> ids(List<SettingsConnector.Shown> group) {
        List<String> out = new ArrayList<>();
        for (SettingsConnector.Shown s : group) out.add(s.entry.id);
        return out;
    }

    @Test
    public void showsOnlyTheScreensThisTvHas() {
        Set<String> has = new HashSet<>(Arrays.asList("android.settings.WIFI_SETTINGS",
                "android.settings.MANAGE_APPLICATIONS_SETTINGS", "android.settings.DEVICE_INFO_SETTINGS"));
        List<List<SettingsConnector.Shown>> shown = SettingsConnector.shown(has::contains);
        assertEquals(2, shown.size());
        assertEquals(Arrays.asList("network"), ids(shown.get(0)));
        assertEquals(Arrays.asList("apps", "about"), ids(shown.get(1)));
        assertEquals("android.settings.MANAGE_APPLICATIONS_SETTINGS", shown.get(1).get(0).action);
        assertTrue(SettingsConnector.shown(a -> false).isEmpty());
    }

    @Test
    public void theFirstActionThisTvHasWins() {
        List<List<SettingsConnector.Shown>> shown = SettingsConnector.shown(a -> true);
        assertEquals(3, shown.size());
        for (List<SettingsConnector.Shown> group : shown) {
            for (SettingsConnector.Shown s : group) assertEquals(s.entry.actions.get(0), s.action);
        }
        assertEquals(Arrays.asList("network", "bluetooth", "accounts"), ids(shown.get(0)));
        assertEquals(Arrays.asList("display", "sound", "screensaver", "captions"), ids(shown.get(1)));
    }

    @Test
    public void everyEntryIsSafeAndFitsTheShelf() {
        Pattern action = Pattern.compile("android\\.settings\\.[A-Z_]+");
        Set<String> ids = new HashSet<>();
        for (SettingsConnector.Group g : SettingsConnector.CATALOG) {
            assertTrue(g.entries.size() <= ShelfContent.MAX_ITEMS);
            for (SettingsConnector.Entry e : g.entries) {
                assertTrue("two entries are " + e.id, ids.add(e.id));
                assertTrue(e.id, !e.actions.isEmpty());
                assertEquals(0xFF, e.color >>> 24);
                for (String a : e.actions) {
                    assertTrue(a, action.matcher(a).matches());
                    String lower = a.toLowerCase(Locale.ROOT);
                    for (String risky : Arrays.asList("development", "reset", "update", "factory", "usb_debug",
                            "adb", "wireless_debug")) {
                        assertTrue(a, !lower.contains(risky));
                    }
                }
            }
        }
        assertTrue(SettingsConnector.CATALOG.size() <= ShelfContent.MAX_SECTIONS);
    }

    @Test
    public void mixesTowardAnotherColorKeepingAlpha() {
        assertEquals(0xFF808080, SettingsConnector.mix(0xFF000000, 0xFFFFFFFF, 0.5f));
        assertEquals(0xFF0A84FF, SettingsConnector.mix(0xFF0A84FF, 0xFFFFFFFF, 0f));
        assertEquals(0x80FFFFFF, SettingsConnector.mix(0x80000000, 0xFFFFFFFF, 1f));
    }
}

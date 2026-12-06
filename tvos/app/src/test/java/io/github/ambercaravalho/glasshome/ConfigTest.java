package io.github.ambercaravalho.glasshome;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

public class ConfigTest {

    @Test
    public void emptyObjectKeepsDefaults() {
        Config d = Config.defaults();
        Config c = Config.parse("{}", d);
        assertEquals(d.appsOrder, c.appsOrder);
        assertEquals(d.hiddenApps, c.hiddenApps);
        assertEquals(d.liveTvPackage, c.liveTvPackage);
        assertEquals(d.idleScreensaverMinutes, c.idleScreensaverMinutes);
        assertTrue(c.inputsPill);
    }

    @Test
    public void notJsonIsTheDefaults() {
        Config d = Config.defaults();
        assertSame(d, Config.parse("not json", d));
    }

    @Test
    public void readsEveryKey() {
        Config c = Config.parse("{\"apps_order\":[\"a\",\" b \",\"a\",\"\"],\"hidden_apps\":[\"h\"],"
                + "\"labels\":{\"a\":\"Alpha\",\"x\":\"\"},\"live_tv_package\":\"tv\",\"shelf_rotation_minutes\":5,"
                + "\"idle_screensaver_minutes\":0,\"back_opens_screensaver\":false,\"grid_dim\":30,"
                + "\"inputs_pill\":false}", Config.defaults());
        assertEquals(Arrays.asList("a", "b"), c.appsOrder);
        assertEquals(Arrays.asList("h"), c.hiddenApps);
        assertEquals("Alpha", c.labels.get("a"));
        assertFalse(c.labels.containsKey("x"));
        assertEquals("tv", c.liveTvPackage);
        assertEquals(5, c.shelfRotationMinutes);
        assertEquals(0, c.idleScreensaverMinutes);
        assertFalse(c.backOpensScreensaver);
        assertEquals(30, c.gridDim);
        assertFalse(c.inputsPill);
    }

    @Test
    public void clampsNumbers() {
        Config c = Config.parse("{\"idle_screensaver_minutes\":-4,\"grid_dim\":400}", Config.defaults());
        assertEquals(0, c.idleScreensaverMinutes);
        assertEquals(90, c.gridDim);
    }
}

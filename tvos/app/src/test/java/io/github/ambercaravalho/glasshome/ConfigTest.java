package io.github.ambercaravalho.glasshome;

import io.github.ambercaravalho.glasshome.connectors.SettingsConnector;
import io.github.ambercaravalho.glasshome.connectors.StremioConnector;
import io.github.ambercaravalho.glasshome.connectors.listenbrainz.ListenBrainzConnector;
import io.github.ambercaravalho.glasshome.connectors.livetv.Lineup;
import io.github.ambercaravalho.glasshome.connectors.livetv.LiveTvConnector;
import io.github.ambercaravalho.glasshome.connectors.play.PlayStoreConnector;
import io.github.ambercaravalho.glasshome.connectors.youtube.YouTubeConnector;

import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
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
                + "\"labels\":{\"a\":\"Alpha\",\"x\":\"\"},\"live_tv_package\":\"tv\","
                + "\"idle_screensaver_minutes\":0,\"back_opens_screensaver\":false,\"grid_dim\":30,"
                + "\"inputs_pill\":false,\"screensaver_source\":\" nasa \","
                + "\"screensaver_categories\":[\"nasa/galaxies\",\"wikimedia/coasts\"]}", Config.defaults());
        assertEquals(Arrays.asList("a", "b"), c.appsOrder);
        assertEquals(Arrays.asList("h"), c.hiddenApps);
        assertEquals("Alpha", c.labels.get("a"));
        assertFalse(c.labels.containsKey("x"));
        assertEquals("tv", c.liveTvPackage);
        assertEquals(0, c.idleScreensaverMinutes);
        assertFalse(c.backOpensScreensaver);
        assertEquals(30, c.gridDim);
        assertFalse(c.inputsPill);
        assertEquals("nasa", c.screensaverSource);
        assertEquals(Arrays.asList("nasa/galaxies", "wikimedia/coasts"), c.screensaverCategories);
    }

    @Test
    public void screensaverDefaultsToWikimediaAndItsOwnCategories() {
        Config d = Config.defaults();
        assertEquals("wikimedia", d.screensaverSource);
        assertTrue(d.screensaverCategories.isEmpty());
        assertEquals("wikimedia", Config.parse("{\"screensaver_source\":\"  \"}", d).screensaverSource);
        assertEquals("wikimedia", PhotoSources.of(Config.parse("{\"screensaver_source\":\"gone\"}", d)).id());
    }

    @Test
    public void withListSetsAndRemovesAList() throws Exception {
        String set = Config.withList("{\"grid_dim\":30}", Config.SCREENSAVER_CATEGORIES, Arrays.asList("nasa/aurora"));
        Config c = Config.parse(set, Config.defaults());
        assertEquals(Arrays.asList("nasa/aurora"), c.screensaverCategories);
        assertEquals(30, c.gridDim);
        String cleared = Config.withList(set, Config.SCREENSAVER_CATEGORIES, Arrays.asList());
        assertFalse(new JSONObject(cleared).has(Config.SCREENSAVER_CATEGORIES));
    }

    @Test
    public void ignoresTheOldShelfRotationKey() {
        assertFalse(Config.KEYS.contains("shelf_rotation_minutes"));
        Config c = Config.parse("{\"shelf_rotation_minutes\":5,\"grid_dim\":60}", Config.defaults());
        assertEquals(60, c.gridDim);
    }

    @Test
    public void checksForUpdatesUnlessTurnedOff() {
        assertTrue(Config.KEYS.contains(Config.CHECK_UPDATES));
        assertTrue(Config.defaults().checkUpdates);
        assertFalse(Config.parse("{\"check_updates\":false}", Config.defaults()).checkUpdates);
        assertTrue(Config.parse("{\"check_updates\":7}", Config.defaults()).checkUpdates);
        assertFalse(Config.parse(Config.with("{}", Config.CHECK_UPDATES, false), Config.defaults()).checkUpdates);
    }

    @Test
    public void clampsNumbers() {
        Config c = Config.parse("{\"idle_screensaver_minutes\":-4,\"grid_dim\":400}", Config.defaults());
        assertEquals(0, c.idleScreensaverMinutes);
        assertEquals(90, c.gridDim);
    }

    @Test
    public void withSetsOneKeyAndKeepsTheRest() throws Exception {
        String json = "{\"grid_dim\":30,\"apps_order\":[\"a\"],\"theme_note\":\"kept\"}";
        String out = Config.with(json, Config.IDLE_SCREENSAVER_MINUTES, 10);
        Config c = Config.parse(out, Config.defaults());
        assertEquals(10, c.idleScreensaverMinutes);
        assertEquals(30, c.gridDim);
        assertEquals(Arrays.asList("a"), c.appsOrder);
        assertEquals("kept", new JSONObject(out).getString("theme_note"));

        Config again = Config.parse(Config.with(out, Config.GRID_DIM, 60), Config.defaults());
        assertEquals(60, again.gridDim);
        assertEquals(10, again.idleScreensaverMinutes);
    }

    @Test
    public void withStartsFromAnEmptyObject() {
        for (String json : new String[] {null, "", "not json", "[1,2]"}) {
            Config c = Config.parse(Config.with(json, Config.INPUTS_PILL, false), Config.defaults());
            assertFalse(c.inputsPill);
            assertEquals(Config.defaults().gridDim, c.gridDim);
        }
    }

    @Test
    public void withLabelAddsAndRemoves() throws Exception {
        String named = Config.withLabel("{\"labels\":{\"x\":\"Ex\"}}", "a", "  Alpha ");
        Config c = Config.parse(named, Config.defaults());
        assertEquals("Alpha", c.labels.get("a"));
        assertEquals("Ex", c.labels.get("x"));

        Config cleared = Config.parse(Config.withLabel(named, "a", " "), Config.defaults());
        assertFalse(cleared.labels.containsKey("a"));
        assertEquals("Ex", cleared.labels.get("x"));

        String none = Config.withLabel("{\"labels\":{\"a\":\"Alpha\"}}", "a", null);
        assertFalse(new JSONObject(none).has(Config.LABELS));
    }

    @Test
    public void performanceSwitchesFollowThePresetUntilSet() {
        Config d = Config.defaults();
        assertEquals("auto", d.performance);
        assertNull(d.animations);
        assertNull(d.glassEffects);
        assertNull(d.screensaverMotion);
        Config c = Config.parse("{\"performance\":\"minimal\",\"animations\":false,\"screensaver_motion\":true,"
                + "\"glass_effects\":1}", d);
        assertEquals("minimal", c.performance);
        assertEquals(Boolean.FALSE, c.animations);
        assertEquals(Boolean.TRUE, c.screensaverMotion);
        assertNull(c.glassEffects);
    }

    @Test
    public void withPerformanceSetsThePresetAndDropsTheSwitches() throws Exception {
        String json = "{\"grid_dim\":30,\"animations\":false,\"glass_effects\":true,\"screensaver_motion\":false}";
        JSONObject o = new JSONObject(Config.withPerformance(json, "reduced"));
        assertEquals("reduced", o.getString(Config.PERFORMANCE));
        for (String key : Config.PERFORMANCE_SWITCHES) assertFalse(o.has(key));
        assertEquals(30, o.getInt(Config.GRID_DIM));
        assertEquals("auto", new JSONObject(Config.withPerformance("not json", "turbo")).getString(Config.PERFORMANCE));
    }

    @Test
    public void readsShelfConnectors() {
        Map<String, String> origin = new HashMap<>();
        origin.put(StremioConnector.ORIGIN, StremioConnector.ID);
        origin.put(StremioConnector.OFFICIAL, StremioConnector.ID);
        for (String pkg : YouTubeConnector.PACKAGES) origin.put(pkg, YouTubeConnector.ID);
        for (String pkg : ListenBrainzConnector.PACKAGES) origin.put(pkg, ListenBrainzConnector.ID);
        for (String pkg : LiveTvConnector.PACKAGES) origin.put(pkg, LiveTvConnector.ID);
        origin.put(PlayStoreConnector.PACKAGE, PlayStoreConnector.ID);
        origin.put(SettingsConnector.PACKAGE, SettingsConnector.ID);
        assertEquals(origin, Config.defaults().shelfConnectors);
        assertEquals(origin, Config.parse("{}", Config.defaults()).shelfConnectors);
        Config c = Config.parse("{\"shelf_connectors\":{\"a\":\"stremio\",\"b\":\" \",\"c\":\" videos \"}}",
                Config.defaults());
        assertEquals("stremio", c.shelfConnectors.get("a"));
        assertFalse(c.shelfConnectors.containsKey("b"));
        assertEquals("videos", c.shelfConnectors.get("c"));
        assertFalse(c.shelfConnectors.containsKey(StremioConnector.ORIGIN));
        Config badType = Config.parse("{\"shelf_connectors\":[\"stremio\"]}", Config.defaults());
        assertEquals(origin, badType.shelfConnectors);
    }

    @Test
    public void readsTheListenBrainzUsernameOnOneLineAndCapped() {
        assertEquals("", Config.defaults().listenBrainzUser);
        assertEquals("", Config.parse("{}", Config.defaults()).listenBrainzUser);
        assertEquals("some one", Config.parse("{\"listenbrainz_user\":\"  some \\n one \"}", Config.defaults())
                .listenBrainzUser);
        assertEquals("", Config.parse("{\"listenbrainz_user\":null}", Config.defaults()).listenBrainzUser);
        assertEquals("", Config.parse("{\"listenbrainz_user\":42}", Config.defaults()).listenBrainzUser);
        StringBuilder longName = new StringBuilder();
        for (int i = 0; i < 100; i++) longName.append('a');
        assertEquals(Config.MAX_LISTENBRAINZ_USER, Config.parse("{\"listenbrainz_user\":\"" + longName + "\"}",
                Config.defaults()).listenBrainzUser.length());
        assertEquals("listener", ShelfOptions.of(Config.parse("{\"listenbrainz_user\":\"listener\"}",
                Config.defaults())).listenBrainzUser);
        assertEquals("", ShelfOptions.NONE.listenBrainzUser);
    }

    @Test
    public void readsTheLiveTvPostalCodeAndProvider() {
        Config none = Config.parse("{}", Config.defaults());
        assertEquals("", none.liveTvPostalCode);
        assertNull(none.liveTvLineup());
        assertNull(ShelfOptions.of(none).liveTv);
        assertNull(ShelfOptions.NONE.liveTv);
        Config antenna = Config.parse("{\"live_tv_postal_code\":\"10001-1234\"}", Config.defaults());
        assertEquals("10001", antenna.liveTvPostalCode);
        assertTrue(antenna.liveTvLineup().isAntenna());
        assertEquals("10001", ShelfOptions.of(antenna).liveTv.postalCode);
        Config cable = Config.parse("{\"live_tv_postal_code\":\"m5v 3l9\",\"live_tv_lineup\":"
                + "{\"headend\":\"ON12345\",\"device\":\"X\",\"name\":\" Rogers \\n Digital \"}}", Config.defaults());
        Lineup l = cable.liveTvLineup();
        assertNotNull(l);
        assertEquals("M5V3L9", l.postalCode);
        assertEquals(Lineup.CANADA, l.country);
        assertEquals("ON12345", l.headend);
        assertEquals("X", l.device);
        assertEquals("Rogers Digital", l.name);
        String[] bad = {"{\"headend\":\"../x\",\"device\":\"X\"}", "{\"headend\":\"NY1\",\"device\":\"a/b\"}",
                "{\"headend\":\"lineupId\",\"device\":\"\"}", "\"NY1\""};
        for (String b : bad) {
            Config c = Config.parse("{\"live_tv_postal_code\":\"10001\",\"live_tv_lineup\":" + b + "}",
                    Config.defaults());
            assertTrue(b, c.liveTvLineup().isAntenna());
        }
        assertNull(Config.parse("{\"live_tv_lineup\":{\"headend\":\"NY1\",\"device\":\"X\"}}", Config.defaults())
                .liveTvLineup());
        assertEquals("", Config.parse("{\"live_tv_postal_code\":\"SW1A 1AA\"}", Config.defaults()).liveTvPostalCode);
        assertEquals("", Config.parse("{\"live_tv_postal_code\":10001}", Config.defaults()).liveTvPostalCode);
    }

    @Test
    public void withLiveTvPostalCodeAndLineupSetAndRemoveTheKeys() throws Exception {
        String zip = Config.withLiveTvPostalCode("{\"grid_dim\":30}", " 10001 ");
        assertEquals("10001", new JSONObject(zip).getString(Config.LIVE_TV_POSTAL_CODE));
        String cable = Config.withLiveTvLineup(zip, new Lineup("10001", "NY31519", "X", "Spectrum"));
        JSONObject lineup = new JSONObject(cable).getJSONObject(Config.LIVE_TV_LINEUP);
        assertEquals("NY31519", lineup.getString("headend"));
        assertEquals("X", lineup.getString("device"));
        assertEquals("Spectrum", lineup.getString("name"));
        assertEquals("NY31519", Config.parse(cable, Config.defaults()).liveTvLineup().headend);
        assertTrue(new JSONObject(Config.withLiveTvPostalCode(cable, "10001-0000")).has(Config.LIVE_TV_LINEUP));
        String moved = Config.withLiveTvPostalCode(cable, "10002");
        assertEquals("10002", new JSONObject(moved).getString(Config.LIVE_TV_POSTAL_CODE));
        assertFalse(new JSONObject(moved).has(Config.LIVE_TV_LINEUP));
        assertFalse(new JSONObject(Config.withLiveTvLineup(cable, Lineup.antenna("10001"))).has(Config.LIVE_TV_LINEUP));
        assertFalse(new JSONObject(Config.withLiveTvLineup(cable, null)).has(Config.LIVE_TV_LINEUP));
        for (String clear : new String[] {null, " ", "not a zip"}) {
            JSONObject cleared = new JSONObject(Config.withLiveTvPostalCode(cable, clear));
            assertFalse(cleared.has(Config.LIVE_TV_POSTAL_CODE));
            assertFalse(cleared.has(Config.LIVE_TV_LINEUP));
            assertEquals(30, cleared.getInt(Config.GRID_DIM));
        }
    }

    @Test
    public void withListenBrainzUserSetsAndRemovesTheKey() throws Exception {
        String set = Config.withListenBrainzUser("{\"grid_dim\":30}", "  listener ");
        assertEquals("listener", new JSONObject(set).getString(Config.LISTENBRAINZ_USER));
        assertEquals(30, Config.parse(set, Config.defaults()).gridDim);
        String cleared = Config.withListenBrainzUser(set, " ");
        assertFalse(new JSONObject(cleared).has(Config.LISTENBRAINZ_USER));
        assertFalse(new JSONObject(Config.withListenBrainzUser(set, null)).has(Config.LISTENBRAINZ_USER));
        assertEquals(30, Config.parse(cleared, Config.defaults()).gridDim);
    }

    @Test
    public void withShelfConnectorSetsAndClearsOneApp() throws Exception {
        String json = "{\"grid_dim\":30,\"shelf_connectors\":{\"x\":\"stremio\"}}";
        String set = Config.withShelfConnector(json, "a", "stremio");
        Config c = Config.parse(set, Config.defaults());
        assertEquals("stremio", c.shelfConnectors.get("a"));
        assertEquals("stremio", c.shelfConnectors.get("x"));
        assertEquals(30, c.gridDim);

        Config cleared = Config.parse(Config.withShelfConnector(set, "a", null), Config.defaults());
        assertFalse(cleared.shelfConnectors.containsKey("a"));
        assertEquals("stremio", cleared.shelfConnectors.get("x"));

        String none = Config.withShelfConnector("{\"shelf_connectors\":{\"a\":\"stremio\"}}", "a", "");
        assertEquals(0, new JSONObject(none).getJSONObject(Config.SHELF_CONNECTORS).length());
        assertTrue(Config.parse(none, Config.defaults()).shelfConnectors.isEmpty());
    }

    @Test
    public void choosingAShelfStartsFromTheDefault() {
        String picture = Config.withShelfConnector("{}", StremioConnector.ORIGIN, null);
        Map<String, String> left = Config.parse(picture, Config.defaults()).shelfConnectors;
        assertFalse(left.containsKey(StremioConnector.ORIGIN));
        assertEquals(StremioConnector.ID, left.get(StremioConnector.OFFICIAL));

        Config official = Config.parse(Config.withShelfConnector("{}", StremioConnector.OFFICIAL, null),
                Config.defaults());
        assertEquals(StremioConnector.ID, official.shelfConnectors.get(StremioConnector.ORIGIN));
        assertFalse(official.shelfConnectors.containsKey(StremioConnector.OFFICIAL));
    }

    @Test
    public void readsTheYouTubeShelfSettings() {
        Config d = Config.defaults();
        assertTrue(d.youtubeChannels.isEmpty() && d.youtubeTopics.isEmpty() && d.youtubeTrending);
        Config c = Config.parse("{\"youtube_channels\":[\"@a1x\",\" \",\"@a1x\",\"UCBJycsmduvYEL83R_U4JriQ\"],"
                + "\"youtube_topics\":[\"F1\"],\"youtube_trending\":false}", d);
        assertEquals(Arrays.asList("@a1x", "UCBJycsmduvYEL83R_U4JriQ"), c.youtubeChannels);
        assertEquals(Arrays.asList("F1"), c.youtubeTopics);
        assertFalse(c.youtubeTrending);
        StringBuilder many = new StringBuilder("{\"youtube_topics\":[");
        for (int i = 0; i < 12; i++) many.append(i == 0 ? "" : ",").append("\"t").append(i).append('"');
        assertEquals(Config.MAX_YOUTUBE_TOPICS, Config.parse(many + "]}", d).youtubeTopics.size());
        ShelfOptions o = ShelfOptions.of(c);
        assertEquals(c.youtubeChannels, o.youtubeChannels);
        assertFalse(o.youtubeTrending);
        assertTrue(ShelfOptions.of(d).youtubeTrending);
    }

    @Test
    public void theFirstYouTubeEntryTurnsTrendingOffAndTheLastOneBackOn() throws Exception {
        String one = Config.withYouTubeList("{\"grid_dim\":30}", Config.YOUTUBE_CHANNELS,
                Collections.singletonList("@a1x"));
        Config c = Config.parse(one, Config.defaults());
        assertEquals(Collections.singletonList("@a1x"), c.youtubeChannels);
        assertFalse(c.youtubeTrending);
        assertEquals(30, c.gridDim);

        String on = Config.with(one, Config.YOUTUBE_TRENDING, true);
        String two = Config.withYouTubeList(on, Config.YOUTUBE_TOPICS, Collections.singletonList("Jazz"));
        assertTrue("turned back on by hand, it stays on", Config.parse(two, Config.defaults()).youtubeTrending);
        String fewer = Config.withYouTubeList(two, Config.YOUTUBE_CHANNELS, Collections.emptyList());
        Config left = Config.parse(fewer, Config.defaults());
        assertTrue(left.youtubeChannels.isEmpty());
        assertTrue(left.youtubeTrending);

        String off = Config.with(fewer, Config.YOUTUBE_TRENDING, false);
        String none = Config.withYouTubeList(off, Config.YOUTUBE_TOPICS, null);
        Config empty = Config.parse(none, Config.defaults());
        assertTrue(empty.youtubeTopics.isEmpty());
        assertTrue("removing the last entry turns it back on", empty.youtubeTrending);
        assertFalse(new JSONObject(none).has(Config.YOUTUBE_TOPICS));
    }
}

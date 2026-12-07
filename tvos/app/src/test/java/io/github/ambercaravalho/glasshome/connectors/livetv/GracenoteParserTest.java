package io.github.ambercaravalho.glasshome.connectors.livetv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Gracenote's answers for ZIP code 10001, trimmed from real ones: the providers, and seven antenna channels. */
public class GracenoteParserTest {
    static String fixture(String name) throws Exception {
        try (InputStream in = GracenoteParserTest.class.getResourceAsStream("/livetv/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static long at(String iso) {
        return Instant.parse(iso).toEpochMilli();
    }

    @Test
    public void listsTheAntennaThenCableThenSatellite() throws Exception {
        List<GracenoteParser.Provider> providers = GracenoteParser.providers(fixture("providers.json"));
        assertEquals(11, providers.size());
        GracenoteParser.Provider antenna = providers.get(0);
        assertTrue(antenna.antenna());
        assertEquals("Local Over the Air Broadcast", antenna.name);
        assertEquals(Lineup.ANTENNA, antenna.headend);
        assertEquals("", antenna.device);
        List<String> types = new ArrayList<>();
        for (GracenoteParser.Provider p : providers) types.add(p.type);
        assertEquals("[OTA, CABLE, CABLE, CABLE, CABLE, SATELLITE, SATELLITE, SATELLITE, SATELLITE, SATELLITE, "
                + "SATELLITE]", types.toString());
        GracenoteParser.Provider spectrum = providers.get(1);
        assertEquals("Charter Spectrum Southern Manhattan - Digital", spectrum.name);
        assertEquals("NY31519", spectrum.headend);
        assertEquals("X", spectrum.device);
        assertEquals("DISH New York - Satellite", providers.get(5).name);
    }

    @Test
    public void leavesOutProvidersItCannotAskFor() throws Exception {
        List<GracenoteParser.Provider> providers = GracenoteParser.providers("{\"Providers\":["
                + "{\"type\":\"CABLE\",\"name\":\"Bad\",\"headendId\":\"../grid?x=1\",\"device\":\"X\"},"
                + "{\"type\":\"CABLE\",\"name\":\"Long device\",\"headendId\":\"NY1\",\"device\":\"XXXXXXXXXX\"},"
                + "{\"type\":\"CABLE\",\"name\":\" \",\"headendId\":\"NY2\",\"device\":\"X\"},"
                + "{\"type\":\"IPTV\",\"name\":\"Streamed\",\"headendId\":\"IP3\",\"device\":null},"
                + "{\"type\":\"CABLE\",\"name\":\"Fine\\n Cable\",\"headendId\":\"NY4\",\"device\":\"X\"},"
                + "42]}");
        assertEquals(2, providers.size());
        assertEquals("Fine Cable", providers.get(0).name);
        assertEquals("Streamed", providers.get(1).name);
        assertEquals("", providers.get(1).device);
        assertTrue(GracenoteParser.providers("{}").isEmpty());
    }

    @Test
    public void readsTheGrid() throws Exception {
        List<Airing> grid = GracenoteParser.grid(fixture("grid.json"));
        assertEquals(21, grid.size());
        Airing first = grid.get(0);
        assertEquals("2.1", first.channel);
        assertEquals("WCBS", first.station);
        assertEquals("Hot Bench", first.title);
        assertEquals("Don't Go Breaking My Lease", first.episode);
        assertEquals(GracenoteParser.PICTURES + "p10911935_b_v13_ag.jpg", first.picture);
        assertEquals(at("2026-12-07T21:00:00Z"), first.startMs);
        assertEquals(at("2026-12-07T21:30:00Z"), first.endMs);
        assertTrue(first.fresh);
        assertFalse(first.sports || first.movie);
        Airing news = grid.get(2);
        assertEquals("CBS News New York 5pm", news.title);
        assertNull(news.episode);
        Airing soccer = null, movie = null;
        for (Airing a : grid) {
            if (a.sports) soccer = a;
            if (a.movie && a.channel.equals("5.2") && movie == null) movie = a;
        }
        assertEquals("F\u00fatbol Serie A", soccer.title);
        assertEquals("Fiorentina vs. Cagliari", soccer.episode);
        assertEquals("WNJU", soccer.station);
        assertTrue(soccer.fresh);
        assertEquals(GracenoteParser.PICTURES + "GNLZZGG003FKRGP.jpg", soccer.picture);
        assertEquals("Gentlemen Prefer Blondes", movie.title);
        assertFalse(movie.fresh);
        assertEquals("WNYNLD2", grid.get(15).station);
    }

    @Test
    public void leavesOutShowsWithoutAChannelATitleOrATime() throws Exception {
        String event = "{\"startTime\":\"2026-12-07T21:00:00Z\",\"endTime\":\"2026-12-07T21:30:00Z\","
                + "\"program\":{\"title\":\"Kept\"}}";
        List<Airing> grid = GracenoteParser.grid("{\"channels\":["
                + "{\"channelNo\":\"WNBC\",\"callSign\":\"WNBC\",\"events\":[" + event + "]},"
                + "{\"channelNo\":\"4.1\",\"callSign\":null,\"events\":[" + event + ","
                + "{\"startTime\":\"soon\",\"endTime\":\"2026-12-07T21:30:00Z\",\"program\":{\"title\":\"No\"}},"
                + "{\"startTime\":\"2026-12-07T21:30:00Z\",\"endTime\":\"2026-12-07T21:30:00Z\","
                + "\"program\":{\"title\":\"No\"}},"
                + "{\"startTime\":\"2026-12-07T21:00:00Z\",\"endTime\":\"2026-12-07T21:30:00Z\",\"program\":{}},"
                + "{\"startTime\":\"2026-12-07T21:00:00Z\",\"endTime\":\"2026-12-07T21:30:00Z\","
                + "\"thumbnail\":\"../../etc\",\"program\":{\"title\":\"null\"}}]}]}");
        assertEquals(1, grid.size());
        assertEquals("Kept", grid.get(0).title);
        assertNull(grid.get(0).station);
        assertNull(grid.get(0).picture);
        assertTrue(GracenoteParser.grid("{}").isEmpty());
    }

    @Test
    public void picturesAndStations() {
        assertEquals("https://zpmc.tmsimg.com/assets/p2360_p_v9_ah.jpg", GracenoteParser.picture("p2360_p_v9_ah"));
        assertNull(GracenoteParser.picture("a/b"));
        assertNull(GracenoteParser.picture("a.jpg?x"));
        assertNull(GracenoteParser.picture(""));
        assertNull(GracenoteParser.picture(null));
        assertEquals("WNBC", GracenoteParser.station("WNBCDT"));
        assertEquals("KABC", GracenoteParser.station("KABCDT2"));
        assertEquals("CBLT", GracenoteParser.station("CBLTDT"));
        assertEquals("WNYNLD2", GracenoteParser.station("WNYNLD2"));
        assertEquals("ESPNHD", GracenoteParser.station("ESPNHD"));
        assertEquals(-1, GracenoteParser.time("21:00"));
        assertEquals(-1, GracenoteParser.time(null));
    }

    @Test
    public void asksForTheChosenLineup() {
        assertEquals("https://tvlistings.gracenote.com/gapzap_webapi/api/Providers/getPostalCodeProviders/USA/10001"
                + "/gapzap/en", Gracenote.providersUrl("10001", Lineup.USA));
        long now = at("2026-12-07T21:17:42Z");
        long halfHour = at("2026-12-07T21:00:00Z") / 1000;
        assertEquals("https://tvlistings.gracenote.com/api/grid?aid=orbebb&TMSID=&AffiliateID=lat"
                + "&FromPage=TV%20Grid&lineupId=&timespan=2&headendId=lineupId&country=USA&device=-"
                + "&postalCode=10001&time=" + halfHour + "&isOverride=true&pref=-&userId=-",
                Gracenote.gridUrl(Lineup.antenna("10001"), now));
        String cable = Gracenote.gridUrl(new Lineup("M5V3L9", "ON12345", "X", "Rogers"), now);
        assertTrue(cable, cable.contains("&headendId=ON12345&country=CAN&device=X&postalCode=M5V3L9&"));
        assertEquals("Mozilla/5.0 (compatible; glasshome/1.8.0; +https://github.com/ambercaravalho/glasshome)",
                Gracenote.userAgent("1.8.0"));
    }

    @Test
    public void readsPostalCodesAndLineups() {
        assertEquals("10001", Lineup.postalCode(" 10001 "));
        assertEquals("10001", Lineup.postalCode("10001-1234"));
        assertEquals("M5V3L9", Lineup.postalCode("m5v 3l9"));
        assertNull(Lineup.postalCode("1000"));
        assertNull(Lineup.postalCode("100011"));
        assertNull(Lineup.postalCode("SW1A 1AA"));
        assertNull(Lineup.postalCode(null));
        assertEquals(Lineup.USA, Lineup.country("10001"));
        assertEquals(Lineup.CANADA, Lineup.country("M5V3L9"));
        Lineup antenna = Lineup.antenna("10001");
        assertTrue(antenna.isAntenna());
        assertTrue(antenna.sameAs(new Lineup("10001", Lineup.ANTENNA, "", "Local Over the Air Broadcast")));
        Lineup cable = new Lineup("10001", "NY31519", "X", "Spectrum");
        assertFalse(cable.isAntenna());
        assertFalse(cable.sameAs(antenna));
        assertFalse(cable.sameAs(new Lineup("10002", "NY31519", "X", "Spectrum")));
        assertTrue(new Lineup("10001", "bad headend!", "X", "x").isAntenna());
    }
}

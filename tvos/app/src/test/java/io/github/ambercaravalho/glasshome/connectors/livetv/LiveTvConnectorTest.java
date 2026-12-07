package io.github.ambercaravalho.glasshome.connectors.livetv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import io.github.ambercaravalho.glasshome.ShelfContent;

import org.junit.Test;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** The rows from the trimmed ZIP 10001 grid at 21:10 UTC, when Hot Bench and a Serie A game are on. */
public class LiveTvConnectorTest {
    private static final long NOW = at("2026-12-07T21:10:00Z");

    private static long at(String iso) {
        return Instant.parse(iso).toEpochMilli();
    }

    private static List<Airing> grid() throws Exception {
        return GracenoteParser.grid(GracenoteParserTest.fixture("grid.json"));
    }

    private static List<LiveTvConnector.Section> sections(List<TvGuide.Channel> channels, List<Airing> airings) {
        return LiveTvConnector.sections(channels, airings, NOW, ZoneOffset.UTC, true);
    }

    private static List<String> titles(LiveTvConnector.Section s) {
        List<String> out = new ArrayList<>();
        for (LiveTvConnector.Card c : s.cards) out.add(c.title);
        return out;
    }

    private static List<String> rows(List<LiveTvConnector.Section> sections) {
        List<String> out = new ArrayList<>();
        for (LiveTvConnector.Section s : sections) out.add(s.title);
        return out;
    }

    private static Airing show(String channel, String title, long start, long end) {
        return new Airing(channel, null, title, null, null, start, end, false, false, false);
    }

    @Test
    public void withoutTheTvsChannelsShowsTheWholeGuide() throws Exception {
        List<LiveTvConnector.Section> s = sections(Collections.emptyList(), grid());
        assertEquals(Arrays.asList(LiveTvConnector.ON_NOW, LiveTvConnector.SPORTS, LiveTvConnector.MOVIES), rows(s));
        // 4.3 simulcasts 4.1's news, and 39.2 is paid programming: neither gets a card.
        assertEquals(Arrays.asList("Hot Bench", "Grimm", "News 4 NY at 4"), titles(s.get(0)));
        LiveTvConnector.Card hotBench = s.get(0).cards.get(0);
        assertEquals("tv:2.1:WCBS:" + at("2026-12-07T21:00:00Z"), hotBench.id);
        assertEquals("2.1 WCBS \u00b7 ends 21:30", hotBench.subtitle);
        assertEquals(GracenoteParser.PICTURES + "p10911935_b_v13_ag.jpg", hotBench.picture);
        assertNull(hotBench.link);
        assertEquals(Collections.singletonList("F\u00fatbol Serie A"), titles(s.get(1)));
        assertEquals("47.2 WNJU \u00b7 ends 22:00", s.get(1).cards.get(0).subtitle);
        assertEquals(Collections.singletonList("Gentlemen Prefer Blondes"), titles(s.get(2)));
        assertEquals("5.2 WNYW \u00b7 ends 22:50", s.get(2).cards.get(0).subtitle);
    }

    @Test
    public void keepsToTheTvsChannelsAndTunesThem() throws Exception {
        List<TvGuide.Channel> tv = Arrays.asList(new TvGuide.Channel(10, "2-1", "WCBS-HD"),
                new TvGuide.Channel(11, "005-2", "WNYW2"), new TvGuide.Channel(12, "99-1", "Nowhere"));
        List<LiveTvConnector.Section> s = sections(tv, grid());
        assertEquals(Arrays.asList(LiveTvConnector.ON_NOW, LiveTvConnector.MOVIES, LiveTvConnector.SOON), rows(s));
        assertEquals(Collections.singletonList("Hot Bench"), titles(s.get(0)));
        assertEquals("content://android.media.tv/channel/10", s.get(0).cards.get(0).link);
        assertEquals("content://android.media.tv/channel/11", s.get(1).cards.get(0).link);
        LiveTvConnector.Card soon = s.get(2).cards.get(0);
        assertEquals("CBS News New York 5pm", soon.title);
        assertEquals("2.1 WCBS \u00b7 starts 22:00", soon.subtitle);
        assertEquals(1, s.get(2).cards.size());
    }

    @Test
    public void channelsTheGuideDoesNotKnowLeaveTheGuideWhole() throws Exception {
        List<LiveTvConnector.Section> s = sections(
                Collections.singletonList(new TvGuide.Channel(12, "99-1", "Nowhere")), grid());
        assertEquals(3, s.get(0).cards.size());
        for (LiveTvConnector.Section row : s) for (LiveTvConnector.Card c : row.cards) assertNull(c.link);
    }

    @Test
    public void startingSoonHasSportsMoviesAndNewShowsWithinTheHour() {
        long start = at("2026-12-07T21:30:00Z"), end = at("2026-12-07T22:00:00Z");
        List<Airing> airings = Arrays.asList(
                new Airing("2.1", null, "Rerun", null, null, start, end, false, false, false),
                new Airing("3.1", null, "Premiere", null, null, start, end, false, false, true),
                new Airing("4.1", null, "Game", null, null, start, end, true, false, false),
                new Airing("5.1", null, "Film", null, null, start, end, false, true, false),
                new Airing("6.1", null, "Too Late", null, null, NOW + LiveTvConnector.SOON_MS + 1,
                        NOW + LiveTvConnector.SOON_MS + 60_000, true, false, false));
        List<LiveTvConnector.Section> s = sections(Collections.emptyList(), airings);
        assertEquals(Collections.singletonList(LiveTvConnector.SOON), rows(s));
        assertEquals(Arrays.asList("Premiere", "Game", "Film"), titles(s.get(0)));
    }

    @Test
    public void onNowHasOneShowAChannelAndIsCapped() {
        long start = at("2026-12-07T21:00:00Z"), end = at("2026-12-07T22:00:00Z");
        List<Airing> airings = new ArrayList<>();
        airings.add(show("1.1", "First", start, end));
        airings.add(show("1.1", "Overlapping", start, end));
        airings.add(show("1.2", "To Be Announced", start, end));
        airings.add(show("1.3", "Ended", start - 3_600_000L, start));
        for (int i = 2; i < 40; i++) airings.add(show(i + ".1", "Show " + i, start, end));
        List<LiveTvConnector.Section> s = sections(Collections.emptyList(), airings);
        List<String> onNow = titles(s.get(0));
        assertEquals(ShelfContent.MAX_ITEMS, onNow.size());
        assertEquals("First", onNow.get(0));
        assertFalse(onNow.contains("Overlapping"));
        assertFalse(onNow.contains("To Be Announced"));
        assertFalse(onNow.contains("Ended"));
        assertEquals("Show 2", onNow.get(1));
        assertEquals("1.1 \u00b7 ends 22:00", s.get(0).cards.get(0).subtitle);
        assertTrue(sections(Collections.emptyList(), Collections.emptyList()).isEmpty());
    }

    @Test
    public void placeholdersLinksAndColors() {
        assertTrue(LiveTvConnector.placeholder("Paid Programming"));
        assertTrue(LiveTvConnector.placeholder(" SIGN OFF "));
        assertTrue(LiveTvConnector.placeholder(null));
        assertFalse(LiveTvConnector.placeholder("Hot Bench"));
        assertEquals("content://android.media.tv/channel/42", LiveTvConnector.link(42));
        assertEquals(LiveTvConnector.color("4.1"), LiveTvConnector.color("4.1"));
        boolean inPalette = false;
        for (int c : LiveTvConnector.PALETTE) inPalette |= c == LiveTvConnector.color("4.1");
        assertTrue(inPalette);
        LiveTvConnector connector = new LiveTvConnector();
        for (String pkg : LiveTvConnector.PACKAGES) assertTrue(pkg, connector.serves(pkg));
        assertFalse(connector.serves("com.example.tv"));
        assertEquals(10 * 60_000L, connector.maxAgeMs());
    }
}

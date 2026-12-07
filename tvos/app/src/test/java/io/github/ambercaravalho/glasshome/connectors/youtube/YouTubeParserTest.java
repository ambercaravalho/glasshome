package io.github.ambercaravalho.glasshome.connectors.youtube;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import io.github.ambercaravalho.glasshome.ShelfContent;

import org.json.JSONObject;
import org.junit.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** InnerTube answers trimmed from real ones: a channel's Videos tab, a search, a playlist, Music's charts. */
public class YouTubeParserTest {
    private static JSONObject fixture(String name) throws Exception {
        try (InputStream in = YouTubeParserTest.class.getResourceAsStream("/youtube/" + name)) {
            return new JSONObject(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static List<String> ids(List<InnerTubeParser.Video> videos) {
        List<String> out = new ArrayList<>();
        for (InnerTubeParser.Video v : videos) out.add(v.id);
        return out;
    }

    private static List<YouTubeConnector.Kind> kinds(List<YouTubeConnector.Planned> plan) {
        List<YouTubeConnector.Kind> out = new ArrayList<>();
        for (YouTubeConnector.Planned p : plan) out.add(p.kind);
        return out;
    }

    @Test
    public void readsAChannelsVideosTab() throws Exception {
        JSONObject page = fixture("channel.json");
        List<InnerTubeParser.Video> videos = InnerTubeParser.videos(page);
        assertEquals(4, videos.size());
        InnerTubeParser.Video first = videos.get(0);
        assertEquals("m4sSThxGQL4", first.id);
        assertEquals("Is Motorola... Back?", first.title);
        assertEquals("22 hours ago", first.when);
        assertEquals(22 * 3_600, first.ageS);
        assertNull(first.channel);
        assertEquals("Marques Brownlee", InnerTubeParser.channelTitle(page));
    }

    @Test
    public void readsSearchResults() throws Exception {
        List<InnerTubeParser.Video> videos = InnerTubeParser.videos(fixture("search.json"));
        assertEquals(Arrays.asList("gYVEQWkpIMA", "slwwnfLeQyM", "MyFpZJxmzM4", "8uRld8sRagY", "1l_DHESJufo",
                "LRkncdPXkcw"), ids(videos));
        InnerTubeParser.Video v = videos.get(0);
        assertEquals("Race Highlights | 2026 Abu Dhabi Grand Prix", v.title);
        assertEquals("FORMULA 1", v.channel);
        assertEquals(86_400, v.ageS);
        assertEquals("FORMULA 1 \u00B7 1 day ago", YouTubeConnector.subtitle(v));
    }

    @Test
    public void readsAPlaylistWithItsChannels() throws Exception {
        List<InnerTubeParser.Video> videos = InnerTubeParser.videos(fixture("playlist.json"));
        assertEquals(3, videos.size());
        assertEquals("yBLebDvxH_U", videos.get(0).id);
        assertEquals("FUERZA REGIDA", videos.get(0).channel);
    }

    @Test
    public void findsTheTrendingPlaylistAndTheResolvedChannel() throws Exception {
        assertEquals("VLOLAK5uy_kNWGJvgWVqlt5LsFDL9Sdluly4M8TvGkM",
                InnerTubeParser.trendingPlaylist(fixture("music_charts.json")));
        assertNull(InnerTubeParser.trendingPlaylist(new JSONObject("{}")));
        assertEquals("UCBJycsmduvYEL83R_U4JriQ", InnerTubeParser.channelId(fixture("resolve.json")));
        assertNull(InnerTubeParser.channelId(new JSONObject("{\"endpoint\":{\"browseEndpoint\":{\"browseId\":\"FEx\"}}}")));
    }

    @Test
    public void leavesOutShortsLiveAndUpcoming() throws Exception {
        String video = "{\"videoId\":\"aaaaaaaaaaa\",\"title\":{\"runs\":[{\"text\":\"Plain\"}]},"
                + "\"publishedTimeText\":{\"simpleText\":\"2 weeks ago\"}}";
        String live = "{\"videoId\":\"bbbbbbbbbbb\",\"title\":{\"simpleText\":\"Live\"},"
                + "\"badges\":[{\"metadataBadgeRenderer\":{\"style\":\"BADGE_STYLE_TYPE_LIVE_NOW\"}}]}";
        String upcoming = "{\"videoId\":\"ccccccccccc\",\"title\":{\"simpleText\":\"Soon\"},"
                + "\"upcomingEventData\":{\"startTime\":\"1\"}}";
        String reel = "{\"videoId\":\"ddddddddddd\",\"title\":{\"simpleText\":\"Short\"},"
                + "\"navigationEndpoint\":{\"reelWatchEndpoint\":{}}}";
        String lockupLive = "{\"contentType\":\"LOCKUP_CONTENT_TYPE_VIDEO\",\"contentId\":\"eeeeeeeeeee\","
                + "\"metadata\":{\"lockupMetadataViewModel\":{\"title\":{\"content\":\"On air\"}}},"
                + "\"contentImage\":{\"thumbnailViewModel\":{\"overlays\":[{\"thumbnailBottomOverlayViewModel\":"
                + "{\"badges\":[{\"thumbnailBadgeViewModel\":{\"text\":\"LIVE\",\"badgeStyle\":"
                + "\"THUMBNAIL_OVERLAY_BADGE_STYLE_LIVE\"}}]}}]}}}";
        String playlist = "{\"contentType\":\"LOCKUP_CONTENT_TYPE_PLAYLIST\",\"contentId\":\"PLxxxxxxxxx\","
                + "\"metadata\":{\"lockupMetadataViewModel\":{\"title\":{\"content\":\"A list\"}}}}";
        JSONObject answer = new JSONObject("{\"contents\":[{\"videoRenderer\":" + video + "},{\"videoRenderer\":"
                + live + "},{\"videoRenderer\":" + upcoming + "},{\"videoRenderer\":" + reel + "},"
                + "{\"shortsLockupViewModel\":{\"entityId\":\"x\"}},{\"lockupViewModel\":" + lockupLive + "},"
                + "{\"lockupViewModel\":" + playlist + "},{\"videoRenderer\":" + video + "}]}");
        List<InnerTubeParser.Video> videos = InnerTubeParser.videos(answer);
        assertEquals(Collections.singletonList("aaaaaaaaaaa"), ids(videos));
        assertNull(videos.get(0).channel);
        assertEquals("2 weeks ago", YouTubeConnector.subtitle(videos.get(0)));
    }

    @Test
    public void readsHowOldAVideoIs() {
        assertEquals(45, InnerTubeParser.age("45 seconds ago"));
        assertEquals(60, InnerTubeParser.age("1 minute ago"));
        assertEquals(3 * 86_400, InnerTubeParser.age("3 days ago"));
        assertEquals(2 * 604_800, InnerTubeParser.age("Streamed 2 weeks ago"));
        assertEquals(31_536_000, InnerTubeParser.age("1 year ago"));
        assertEquals(-1, InnerTubeParser.age("Premieres tomorrow"));
        assertEquals(-1, InnerTubeParser.age(null));
    }

    @Test
    public void interleavesChannelsNewestFirst() {
        InnerTubeParser.Video a1 = new InnerTubeParser.Video("aaaaaaaaaa1", "A1", "A", "1 day ago");
        InnerTubeParser.Video a2 = new InnerTubeParser.Video("aaaaaaaaaa2", "A2", "A", "1 week ago");
        InnerTubeParser.Video b1 = new InnerTubeParser.Video("bbbbbbbbbb1", "B1", "B", "3 hours ago");
        InnerTubeParser.Video b2 = new InnerTubeParser.Video("bbbbbbbbbb2", "B2", "B", "1 day ago");
        List<InnerTubeParser.Video> all = YouTubeConnector.newest(Arrays.asList(Arrays.asList(a1, a2),
                Arrays.asList(b1, b2, a1)));
        assertEquals(Arrays.asList("bbbbbbbbbb1", "aaaaaaaaaa1", "bbbbbbbbbb2", "aaaaaaaaaa2"), ids(all));
    }

    @Test
    public void acceptsHandlesLinksAndChannelIds() {
        assertEquals("@mkbhd", YouTubeConnector.channel("@mkbhd"));
        assertEquals("@mkbhd", YouTubeConnector.channel(" mkbhd "));
        assertEquals("@mkbhd", YouTubeConnector.channel("https://www.youtube.com/@mkbhd/videos"));
        assertEquals("@mkbhd", YouTubeConnector.channel("youtube.com/@mkbhd?si=abc"));
        assertEquals("UCBJycsmduvYEL83R_U4JriQ", YouTubeConnector.channel("UCBJycsmduvYEL83R_U4JriQ"));
        assertEquals("UCBJycsmduvYEL83R_U4JriQ",
                YouTubeConnector.channel("https://m.youtube.com/channel/UCBJycsmduvYEL83R_U4JriQ/featured"));
        assertNull(YouTubeConnector.channel("two words"));
        assertNull(YouTubeConnector.channel("@x"));
        assertNull(YouTubeConnector.channel(""));
        assertNull(YouTubeConnector.channel(null));
        assertEquals("F1 highlights", YouTubeConnector.topic("  F1   highlights "));
        assertNull(YouTubeConnector.topic("   "));
        assertEquals(YouTubeConnector.MAX_TOPIC, YouTubeConnector.topic(new String(new char[90]).replace('\0', 'a'))
                .length());
    }

    @Test
    public void plansTheSectionsInOrderAndCapped() {
        List<String> none = Collections.emptyList();
        assertEquals(Arrays.asList(YouTubeConnector.Kind.TRENDING_MUSIC, YouTubeConnector.Kind.TRENDING_TRAILERS),
                kinds(YouTubeConnector.plan(none, none, true)));
        assertTrue(YouTubeConnector.plan(none, none, false).isEmpty());

        List<String> channels = Collections.singletonList("@mkbhd");
        List<String> topics = Arrays.asList("F1 highlights", "  ", "Cooking", "Jazz");
        assertEquals(Arrays.asList(YouTubeConnector.Kind.CHANNELS, YouTubeConnector.Kind.TOPIC,
                YouTubeConnector.Kind.TOPIC), kinds(YouTubeConnector.plan(channels, topics, false)));
        List<YouTubeConnector.Planned> withTrending = YouTubeConnector.plan(channels, topics, true);
        assertEquals(Arrays.asList(YouTubeConnector.Kind.CHANNELS, YouTubeConnector.Kind.TOPIC,
                YouTubeConnector.Kind.TRENDING_MUSIC), kinds(withTrending));
        assertEquals("F1 highlights", withTrending.get(1).topic);
        assertEquals(Arrays.asList(YouTubeConnector.Kind.TOPIC, YouTubeConnector.Kind.TOPIC,
                YouTubeConnector.Kind.TOPIC), kinds(YouTubeConnector.plan(none, topics, false)));
        assertEquals(Arrays.asList(YouTubeConnector.Kind.CHANNELS),
                kinds(YouTubeConnector.plan(channels, none, false)));
        assertTrue(YouTubeConnector.plan(channels, topics, true).size() <= ShelfContent.MAX_SECTIONS);
    }

    @Test
    public void picturesAndLinks() {
        assertEquals("https://www.youtube.com/watch?v=m4sSThxGQL4", YouTubeConnector.link("m4sSThxGQL4"));
        assertEquals("https://i.ytimg.com/vi/m4sSThxGQL4/hq720.jpg", YouTubeConnector.picture("m4sSThxGQL4"));
        assertEquals("https://i.ytimg.com/vi/m4sSThxGQL4/maxresdefault.jpg", YouTubeConnector.still("m4sSThxGQL4"));
        assertTrue(YouTubeConnector.country().matches("[A-Z]{2}"));
    }

    @Test
    public void buildsARequestWithTheClientAndNoKey() throws Exception {
        JSONObject body = new JSONObject(InnerTube.body(InnerTube.WEB, InnerTube.WEB_VERSION, "GB", "query", "jazz",
                "params", null));
        JSONObject client = body.getJSONObject("context").getJSONObject("client");
        assertEquals("WEB", client.getString("clientName"));
        assertEquals("en", client.getString("hl"));
        assertEquals("GB", client.getString("gl"));
        assertEquals("jazz", body.getString("query"));
        assertTrue(!body.has("params") && !body.has("key"));
    }
}

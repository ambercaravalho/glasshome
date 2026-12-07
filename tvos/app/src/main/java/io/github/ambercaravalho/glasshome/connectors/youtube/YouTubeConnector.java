package io.github.ambercaravalho.glasshome.connectors.youtube;

import android.content.Context;
import android.content.SharedPreferences;

import io.github.ambercaravalho.glasshome.Http;
import io.github.ambercaravalho.glasshome.ShelfConnector;
import io.github.ambercaravalho.glasshome.ShelfContent;
import io.github.ambercaravalho.glasshome.ShelfImage;
import io.github.ambercaravalho.glasshome.ShelfImages;
import io.github.ambercaravalho.glasshome.ShelfItem;
import io.github.ambercaravalho.glasshome.ShelfOptions;
import io.github.ambercaravalho.glasshome.ShelfSection;

import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * YouTube's Top Shelf, signed out, through InnerTube: the newest uploads of the channels the owner lists, a section
 * for each topic they type, and Trending (YouTube Music's Trending playlist and this week's most watched trailers)
 * while Show Trending is on. OK on a card opens the video in the app.
 */
public final class YouTubeConnector implements ShelfConnector {
    public static final String ID = "youtube", TIZENTUBE = "io.gh.reisxd.tizentube.cobalt",
            OFFICIAL = "com.google.android.youtube.tv", SMARTTUBE = "com.liskovsoft.smarttubetv",
            SMARTTUBE_BETA = "com.liskovsoft.smarttubetv.beta";
    public static final List<String> PACKAGES = Collections.unmodifiableList(Arrays.asList(TIZENTUBE, OFFICIAL,
            SMARTTUBE, SMARTTUBE_BETA));
    static final String YOUR_CHANNELS = "Your Channels", TRENDING_MUSIC = "Trending Music Videos",
            TRENDING_TRAILERS = "Trending Trailers", TRAILER_QUERY = "official trailer";
    static final int MAX_TOPIC = 60;
    /** Resolved @handles, which are public channel ids, not secrets. */
    private static final String PREFS = "youtube", HANDLE = "handle:";
    private static final Pattern HANDLE_CHARS = Pattern.compile("[\\p{L}\\p{N}._-]{3,30}"),
            CHANNEL_PATH = Pattern.compile("channel/(UC[A-Za-z0-9_-]{22})");

    /** What one section of the shelf shows. */
    enum Kind { CHANNELS, TOPIC, TRENDING_MUSIC, TRENDING_TRAILERS }

    static final class Planned {
        final Kind kind;
        /** The topic for {@link Kind#TOPIC}, else null. */
        final String topic;

        Planned(Kind kind, String topic) {
            this.kind = kind;
            this.topic = topic;
        }
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String label() {
        return "YouTube";
    }

    @Override
    public boolean serves(String pkg) {
        return PACKAGES.contains(pkg);
    }

    @Override
    public long maxAgeMs() {
        return 30 * 60_000L;
    }

    @Override
    public ShelfContent load(Context ctx, String pkg) throws IOException {
        return load(ctx, pkg, ShelfOptions.NONE);
    }

    @Override
    public ShelfContent load(Context ctx, String pkg, ShelfOptions options) throws IOException {
        List<Planned> plan = plan(options.youtubeChannels, options.youtubeTopics, options.youtubeTrending);
        if (plan.isEmpty()) return ShelfContent.EMPTY;
        Http http = new Http(ctx);
        InnerTube api = new InnerTube(http, country());
        List<String> titles = new ArrayList<>();
        List<List<InnerTubeParser.Video>> found = new ArrayList<>();
        IOException failure = null;
        for (Planned p : plan) {
            try {
                String[] title = new String[1];
                List<InnerTubeParser.Video> videos = videos(ctx, api, p, options.youtubeChannels, title);
                if (videos.isEmpty()) continue;
                titles.add(title[0]);
                found.add(videos.size() > ShelfContent.MAX_ITEMS
                        ? new ArrayList<>(videos.subList(0, ShelfContent.MAX_ITEMS)) : videos);
            } catch (IOException e) {
                failure = e;
            }
        }
        // Nothing came back and something failed: Home keeps what it had rather than an empty shelf.
        if (found.isEmpty() && failure != null) throw failure;
        return ShelfContent.of(sections(ctx, http, titles, found));
    }

    /** {@code p}'s videos, with its section's title in {@code title}. */
    private static List<InnerTubeParser.Video> videos(Context ctx, InnerTube api, Planned p, List<String> channels,
                                                      String[] title) throws IOException {
        switch (p.kind) {
            case CHANNELS: {
                List<List<InnerTubeParser.Video>> each = new ArrayList<>();
                List<String> names = new ArrayList<>();
                IOException failure = null;
                for (String ref : channels) {
                    try {
                        String id = channelId(ctx, api, ref);
                        if (id == null) continue;
                        JSONObject page = api.browse(id, InnerTube.VIDEOS_TAB);
                        String name = InnerTubeParser.channelTitle(page);
                        List<InnerTubeParser.Video> videos = new ArrayList<>();
                        for (InnerTubeParser.Video v : InnerTubeParser.videos(page)) {
                            if (v.ageS >= 0) videos.add(name != null ? v.withChannel(name) : v);
                        }
                        each.add(videos);
                        if (name != null) names.add(name);
                    } catch (IOException e) {
                        failure = e;
                    }
                }
                if (each.isEmpty() && failure != null) throw failure;
                title[0] = each.size() == 1 && names.size() == 1 ? names.get(0) : YOUR_CHANNELS;
                return newest(each);
            }
            case TOPIC:
                title[0] = p.topic;
                return InnerTubeParser.videos(api.search(p.topic, null));
            case TRENDING_MUSIC: {
                title[0] = TRENDING_MUSIC;
                String playlist = InnerTubeParser.trendingPlaylist(api.musicCharts());
                if (playlist == null) return Collections.emptyList();
                return InnerTubeParser.videos(api.browse(playlist, null));
            }
            default:
                title[0] = TRENDING_TRAILERS;
                return InnerTubeParser.videos(api.search(TRAILER_QUERY, InnerTube.THIS_WEEK_BY_VIEWS));
        }
    }

    /** Forgets the @handles looked up, for Reset All Settings. False when that couldn't be saved. */
    public static boolean forget(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().commit();
    }

    /** The UC… id of channel {@code ref}, resolving an @handle once and keeping it; null when there is none. */
    private static String channelId(Context ctx, InnerTube api, String ref) throws IOException {
        String c = channel(ref);
        if (c == null) return null;
        if (!c.startsWith("@")) return c;
        SharedPreferences prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String key = HANDLE + c.toLowerCase(Locale.ROOT);
        String known = prefs.getString(key, null);
        if (known != null && InnerTubeParser.CHANNEL_ID.matcher(known).matches()) return known;
        String id = InnerTubeParser.channelId(api.resolve("https://www.youtube.com/" + c));
        if (id != null) prefs.edit().putString(key, id).apply();
        return id;
    }

    /** The cards: each video's wide picture, falling back to a small one, and its largest still behind it. */
    private static List<ShelfSection> sections(Context ctx, Http http, List<String> titles,
                                               List<List<InnerTubeParser.Video>> found) {
        List<String> wide = new ArrayList<>();
        for (List<InnerTubeParser.Video> vs : found) for (InnerTubeParser.Video v : vs) wide.add(picture(v.id));
        Map<String, ShelfImage> got = new HashMap<>(ShelfImages.fetch(ctx, http, wide));
        List<String> next = new ArrayList<>();
        for (List<InnerTubeParser.Video> vs : found) {
            for (InnerTubeParser.Video v : vs) if (!got.containsKey(picture(v.id))) next.add(small(v.id));
        }
        if (!next.isEmpty()) got.putAll(ShelfImages.fetch(ctx, http, next));
        List<String> stills = new ArrayList<>();
        for (List<InnerTubeParser.Video> vs : found) {
            for (InnerTubeParser.Video v : vs) if (got.containsKey(picture(v.id))) stills.add(still(v.id));
        }
        if (!stills.isEmpty()) got.putAll(ShelfImages.fetch(ctx, http, stills));
        List<ShelfSection> out = new ArrayList<>();
        for (int s = 0; s < found.size(); s++) {
            List<ShelfItem> items = new ArrayList<>();
            for (InnerTubeParser.Video v : found.get(s)) {
                ShelfImage image = got.containsKey(picture(v.id)) ? got.get(picture(v.id)) : got.get(small(v.id));
                if (image == null) continue;
                ShelfImage backdrop = got.containsKey(still(v.id)) ? got.get(still(v.id)) : got.get(picture(v.id));
                items.add(new ShelfItem("yt:" + s + ":" + v.id, v.title, subtitle(v), ShelfItem.Shape.WIDE, image,
                        link(v.id), backdrop));
            }
            out.add(new ShelfSection(titles.get(s), items));
        }
        return out;
    }

    // ---- Plain Java, for the tests ----------------------------------------------------------------

    /**
     * The sections, in order: Your Channels when there are channels, then a section per topic, then Trending while
     * {@code trending} is on. With channels or topics, Trending keeps the last of the sections and is its music
     * videos; with neither, it is both its music videos and its trailers.
     */
    static List<Planned> plan(List<String> channels, List<String> topics, boolean trending) {
        List<Planned> out = new ArrayList<>();
        boolean lists = !channels.isEmpty() || !topics.isEmpty();
        if (!lists) {
            if (trending) {
                out.add(new Planned(Kind.TRENDING_MUSIC, null));
                out.add(new Planned(Kind.TRENDING_TRAILERS, null));
            }
            return out;
        }
        int room = ShelfContent.MAX_SECTIONS - (trending ? 1 : 0);
        if (!channels.isEmpty()) out.add(new Planned(Kind.CHANNELS, null));
        for (String t : topics) {
            String topic = topic(t);
            if (topic != null && out.size() < room) out.add(new Planned(Kind.TOPIC, topic));
        }
        if (trending) out.add(new Planned(Kind.TRENDING_MUSIC, null));
        return out;
    }

    /** Every channel's videos together, newest first; videos as old as each other keep the channels' order. */
    static List<InnerTubeParser.Video> newest(List<List<InnerTubeParser.Video>> channels) {
        List<InnerTubeParser.Video> all = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (List<InnerTubeParser.Video> c : channels) for (InnerTubeParser.Video v : c) if (seen.add(v.id)) all.add(v);
        Collections.sort(all, (a, b) -> Long.compare(a.ageS, b.ageS));
        return all;
    }

    /**
     * A channel as the owner typed it, as an @handle or a UC… id: "@name", "name", a channel id, or a youtube.com
     * link to either. Null when it is none of those.
     */
    public static String channel(String input) {
        if (input == null) return null;
        String s = input.trim().replaceFirst("(?i)^https?://", "").replaceFirst("(?i)^(www\\.|m\\.)", "")
                .replaceFirst("(?i)^youtube\\.com/", "");
        int cut = s.indexOf('?');
        if (cut >= 0) s = s.substring(0, cut);
        Matcher path = CHANNEL_PATH.matcher(s);
        if (path.lookingAt()) return path.group(1);
        cut = s.indexOf('/');
        if (cut >= 0) s = s.substring(0, cut);
        if (InnerTubeParser.CHANNEL_ID.matcher(s).matches()) return s;
        String handle = s.startsWith("@") ? s.substring(1) : s;
        return HANDLE_CHARS.matcher(handle).matches() ? "@" + handle : null;
    }

    /** A topic as the owner typed it, on one line and at most {@link #MAX_TOPIC} characters; null when blank. */
    public static String topic(String input) {
        if (input == null) return null;
        String t = input.replaceAll("\\s+", " ").trim();
        if (t.isEmpty()) return null;
        return t.length() > MAX_TOPIC ? t.substring(0, MAX_TOPIC).trim() : t;
    }

    /** "Channel · 3 days ago", either part alone, or null. */
    static String subtitle(InnerTubeParser.Video v) {
        if (v.channel != null && v.when != null) return v.channel + " \u00B7 " + v.when;
        return v.channel != null ? v.channel : v.when;
    }

    static String link(String id) {
        return "https://www.youtube.com/watch?v=" + id;
    }

    /** The 1280x720 picture every video has. */
    static String picture(String id) {
        return "https://i.ytimg.com/vi/" + id + "/hq720.jpg";
    }

    /** The 320x180 picture, for an old video without {@link #picture}. */
    static String small(String id) {
        return "https://i.ytimg.com/vi/" + id + "/mqdefault.jpg";
    }

    /** The full-size still, which only some videos have. */
    static String still(String id) {
        return "https://i.ytimg.com/vi/" + id + "/maxresdefault.jpg";
    }

    /** The TV's country, as InnerTube takes it; the US when it has none. */
    static String country() {
        String c = Locale.getDefault().getCountry();
        return c != null && c.matches("[A-Za-z]{2}") ? c.toUpperCase(Locale.ROOT) : "US";
    }
}

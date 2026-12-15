package io.github.ambercaravalho.glasshome.connectors.listenbrainz;

import android.content.Context;

import io.github.ambercaravalho.glasshome.Http;
import io.github.ambercaravalho.glasshome.R;
import io.github.ambercaravalho.glasshome.ShelfConnector;
import io.github.ambercaravalho.glasshome.ShelfContent;
import io.github.ambercaravalho.glasshome.ShelfImage;
import io.github.ambercaravalho.glasshome.ShelfImages;
import io.github.ambercaravalho.glasshome.ShelfItem;
import io.github.ambercaravalho.glasshome.ShelfOptions;
import io.github.ambercaravalho.glasshome.ShelfSection;
import io.github.ambercaravalho.glasshome.connectors.Tiles;
import io.github.ambercaravalho.glasshome.connectors.listenbrainz.ListenBrainzParser.Album;
import io.github.ambercaravalho.glasshome.connectors.listenbrainz.ListenBrainzParser.Cover;
import io.github.ambercaravalho.glasshome.connectors.listenbrainz.ListenBrainzParser.Track;

import org.json.JSONException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The music apps' Top Shelf, from ListenBrainz, which keeps a public record of what its users listen to in any app
 * (Spotify's through its own import). With the owner's username: the song playing now, the recent listens and the
 * week's top albums; without one, the albums ListenBrainz's listeners played most this week. OK on a card asks the
 * app to play the song or album, as a voice search would.
 */
public final class ListenBrainzConnector implements ShelfConnector {
    public static final String ID = "listenbrainz";
    public static final String SPOTIFY = "com.spotify.tv.android", YOUTUBE_MUSIC = "com.google.android.youtube.tvmusic",
            DEEZER = "deezer.android.app", AURRAL = "com.aurral.tv";
    /** The music apps it is offered for, and is the Top Shelf of until the owner chooses otherwise. */
    public static final List<String> PACKAGES = Collections.unmodifiableList(Arrays.asList(SPOTIFY, YOUTUBE_MUSIC,
            DEEZER, "com.aspiro.tidal", "com.amazon.music.tv", "com.apple.android.music", "com.soundcloud.android",
            "com.pandora.android.atv", "com.qobuz.music", AURRAL));
    static final String NOW_PLAYING = "Now Playing", RECENT = "Recently Played", TOP = "Top Albums This Week",
            SITEWIDE = "Top Albums This Week on ListenBrainz";
    static final int LISTENS = 30;
    /** Bump when the tiles are drawn differently, so Home doesn't keep the old ones. */
    static final int LOOK = 1;
    private static final int CARD = 500, BACKDROP = 1200, TILE = 500;
    private static final String API = "https://api.listenbrainz.org/1/";
    /** The colors of the tiles drawn for songs without a cover, picked by album. */
    static final int[] PALETTE = {0xFFFF375F, 0xFFFF9F0A, 0xFF30B0C7, 0xFF5E5CE6, 0xFF34C759, 0xFFBF5AF2, 0xFF0A84FF,
            0xFFAC8E68};

    /** A card before its picture is downloaded. */
    static final class Card {
        final String id, title, subtitle;
        final ShelfItem.Play play;
        /** Null when there is no cover to download, and a tile is drawn. */
        final Cover cover;
        final int color;

        Card(String id, String title, String subtitle, ShelfItem.Play play, Cover cover, String tint) {
            this.id = id;
            this.title = title;
            this.subtitle = subtitle;
            this.play = play;
            this.cover = cover;
            this.color = color(tint);
        }
    }

    static final class Section {
        final String title;
        final List<Card> cards;

        Section(String title, List<Card> cards) {
            this.title = title;
            this.cards = cards;
        }
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String label() {
        return "ListenBrainz";
    }

    @Override
    public boolean serves(String pkg) {
        return PACKAGES.contains(pkg);
    }

    /** Short, so Now Playing follows the music while Home is in front. */
    @Override
    public long maxAgeMs() {
        return 3 * 60_000L;
    }

    @Override
    public ShelfContent load(Context ctx, String pkg) throws IOException {
        return load(ctx, pkg, ShelfOptions.NONE);
    }

    @Override
    public ShelfContent load(Context ctx, String pkg, ShelfOptions options) throws IOException {
        Http http = new Http(ctx);
        String user = options.listenBrainzUser.trim();
        List<Section> sections;
        try {
            if (user.isEmpty()) {
                sections = sections(false, null, Collections.emptyList(), Collections.emptyList(),
                        ListenBrainzParser.albums(http.text(sitewideUrl())), System.currentTimeMillis());
            } else {
                // An unknown username fails here, and nothing else is asked.
                List<Track> listens = ListenBrainzParser.listens(http.text(listensUrl(user)));
                Track playing = null;
                List<Album> top = Collections.emptyList();
                try {
                    playing = ListenBrainzParser.playingNow(http.text(playingNowUrl(user)));
                } catch (IOException | JSONException ignored) {
                }
                try {
                    top = ListenBrainzParser.albums(http.text(topUrl(user)));
                } catch (IOException | JSONException ignored) {
                }
                sections = sections(true, playing, listens, top, Collections.emptyList(), System.currentTimeMillis());
            }
        } catch (JSONException e) {
            throw new IOException("unexpected answer", e);
        }
        return ShelfContent.of(items(ctx, http, sections));
    }

    /** The cards with their covers, downloaded, and a full-size cover behind each; a tile where there is none. */
    private static List<ShelfSection> items(Context ctx, Http http, List<Section> sections) {
        List<String> cards = new ArrayList<>();
        for (Section s : sections) for (Card c : s.cards) if (c.cover != null) cards.add(c.cover.url(CARD));
        Map<String, ShelfImage> got = new HashMap<>(ShelfImages.fetch(ctx, http, cards));
        List<String> backdrops = new ArrayList<>();
        for (Section s : sections) for (Card c : s.cards) {
            if (c.cover != null && got.containsKey(c.cover.url(CARD))) backdrops.add(c.cover.url(BACKDROP));
        }
        if (!backdrops.isEmpty()) got.putAll(ShelfImages.fetch(ctx, http, backdrops));
        List<ShelfSection> out = new ArrayList<>();
        for (Section s : sections) {
            List<ShelfItem> items = new ArrayList<>();
            for (Card c : s.cards) {
                ShelfImage image = c.cover == null ? null : got.get(c.cover.url(CARD));
                ShelfImage backdrop = image == null ? null : got.get(c.cover.url(BACKDROP));
                if (image == null) image = tile(c.color);
                items.add(new ShelfItem(c.id, c.title, c.subtitle, ShelfItem.Shape.SQUARE, image, null, backdrop,
                        null, c.play));
            }
            out.add(new ShelfSection(s.title, items));
        }
        return out;
    }

    private static ShelfImage tile(int color) {
        return ShelfImage.drawn("listenbrainz:" + LOOK + ":" + Integer.toHexString(color),
                c -> Tiles.paint(c, TILE, TILE, color, R.drawable.ic_music));
    }

    // ---- Plain Java, for the tests ----------------------------------------------------------------

    /**
     * The rows: {@code forUser}, Now Playing, Recently Played and the week's top albums, each only when it has
     * something; otherwise the site's top albums this week.
     */
    static List<Section> sections(boolean forUser, Track playing, List<Track> listens, List<Album> top,
                                  List<Album> sitewide, long nowMs) {
        List<Section> out = new ArrayList<>();
        if (!forUser) {
            List<Card> cards = new ArrayList<>();
            for (Album a : sitewide) add(cards, album("lb:site:", a, a.artist, listens));
            if (!cards.isEmpty()) out.add(new Section(SITEWIDE, cards));
            return out;
        }
        if (playing != null) {
            out.add(new Section(NOW_PLAYING, Collections.singletonList(track("lb:now:", playing, playing.artist,
                    listens))));
        }
        List<Card> recent = new ArrayList<>();
        for (Track t : ListenBrainzParser.recent(listens, playing, ShelfContent.MAX_ITEMS)) {
            recent.add(track("lb:recent:", t, join(t.artist, ListenBrainzParser.ago(t.listenedAt, nowMs)), listens));
        }
        if (!recent.isEmpty()) out.add(new Section(RECENT, recent));
        List<Card> albums = new ArrayList<>();
        for (Album a : top) add(albums, album("lb:top:", a, join(a.artist, plays(a.listens)), listens));
        if (!albums.isEmpty()) out.add(new Section(TOP, albums));
        return out;
    }

    private static Card track(String prefix, Track t, String subtitle, List<Track> pool) {
        Cover cover = t.cover != null ? t.cover : ListenBrainzParser.match(t.album, t.artist, pool);
        String id = prefix + (t.recording != null ? t.recording : t.nameKey());
        return new Card(id, t.title, subtitle, new ShelfItem.Play(ShelfItem.Play.Kind.TRACK, t.title, t.artist,
                t.album), cover, t.album != null ? t.album : t.title);
    }

    private static Card album(String prefix, Album a, String subtitle, List<Track> pool) {
        Cover cover = a.cover != null ? a.cover : ListenBrainzParser.match(a.title, a.artist, pool);
        String id = prefix + (a.title + "\n" + a.artist).toLowerCase(Locale.ROOT);
        return new Card(id, a.title, subtitle, new ShelfItem.Play(ShelfItem.Play.Kind.ALBUM, a.title, a.artist,
                null), cover, a.title);
    }

    /** Adds {@code card} unless the row is full or has it: two editions of an album are one card. */
    private static void add(List<Card> row, Card card) {
        if (row.size() >= ShelfContent.MAX_ITEMS) return;
        for (Card c : row) if (c.id.equals(card.id)) return;
        row.add(card);
    }

    static String plays(int n) {
        if (n <= 0) return null;
        return n == 1 ? "1 play" : n + " plays";
    }

    /** "Artist · 5 min ago", either part alone, or null. */
    static String join(String a, String b) {
        if (a == null) return b;
        return b == null ? a : a + " \u00b7 " + b;
    }

    /** The tile color for an album or song name: the same name always gets the same one. */
    static int color(String name) {
        String k = name == null ? "" : name.trim().toLowerCase(Locale.ROOT);
        return PALETTE[Math.floorMod(k.hashCode(), PALETTE.length)];
    }

    static String listensUrl(String user) {
        return API + "user/" + Http.encode(user) + "/listens?count=" + LISTENS;
    }

    static String playingNowUrl(String user) {
        return API + "user/" + Http.encode(user) + "/playing-now";
    }

    static String topUrl(String user) {
        return API + "stats/user/" + Http.encode(user) + "/releases?range=week&count=" + ShelfContent.MAX_ITEMS;
    }

    static String sitewideUrl() {
        return API + "stats/sitewide/release-groups?range=week&count=" + ShelfContent.MAX_ITEMS;
    }
}

package io.github.ambercaravalho.glasshome.connectors.livetv;

import android.content.Context;
import android.text.format.DateFormat;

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

import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The Live TV app's Top Shelf: what is on the TV's channels now. The channels come from the TV's own list, so OK
 * tunes the Live TV app straight to one; the shows and their pictures from Gracenote's guide for the owner's ZIP or
 * postal code and provider, matched by channel number. Without a postal code, or when Gracenote fails, the TV's own
 * guide is used, which needs no network but often has no pictures, or nothing at all.
 */
public final class LiveTvConnector implements ShelfConnector {
    public static final String ID = "livetv";
    /** The Live TV apps it is offered for, and is the Top Shelf of until the owner chooses otherwise. */
    public static final List<String> PACKAGES = Collections.unmodifiableList(Arrays.asList("com.vt.tv.tvcenter",
            "com.mediatek.wwtv.tvcenter", "com.google.android.tv", "com.android.tv"));
    static final String ON_NOW = "On Now", SPORTS = "Sports", MOVIES = "Movies", SOON = "Starting Soon";
    /** How far ahead Starting Soon looks. */
    static final long SOON_MS = 60 * 60_000L;
    /** Bump when the tiles are drawn differently, so Home doesn't keep the old ones. */
    static final int LOOK = 1;
    /** A picture's width for the open row's focused poster, and a tile's size. */
    private static final int CARD = 360, TILE_W = 400, TILE_H = 600;
    /** Shows that are no show: off air, infomercials, a slot not yet filled. */
    static final Set<String> PLACEHOLDERS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "paid programming", "paid program", "to be announced", "tba", "sign off", "sign-off", "off air",
            "station off air", "programming to be announced")));
    /** The colors of the tiles drawn for shows without a picture, picked by channel. */
    static final int[] PALETTE = {0xFF0A84FF, 0xFF5E5CE6, 0xFF30B0C7, 0xFFFF9F0A, 0xFF34C759, 0xFFFF375F, 0xFFBF5AF2,
            0xFFAC8E68};

    /** A card before its picture is downloaded. */
    static final class Card {
        final String id, title, subtitle;
        /** Null when there is no picture to download, and a tile is drawn. */
        final String picture;
        /** The TV channel to tune to, or null to open the Live TV app as it is. */
        final String link;
        final int color;

        Card(String id, String title, String subtitle, String picture, String link, int color) {
            this.id = id;
            this.title = title;
            this.subtitle = subtitle;
            this.picture = picture;
            this.link = link;
            this.color = color;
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
        return "Live TV";
    }

    @Override
    public boolean serves(String pkg) {
        return PACKAGES.contains(pkg);
    }

    /** Short, so On Now moves on soon after a show ends while Home is in front. */
    @Override
    public long maxAgeMs() {
        return 10 * 60_000L;
    }

    @Override
    public ShelfContent load(Context ctx, String pkg) throws IOException {
        return load(ctx, pkg, ShelfOptions.NONE);
    }

    @Override
    public ShelfContent load(Context ctx, String pkg, ShelfOptions options) throws IOException {
        long now = System.currentTimeMillis();
        Http http = new Http(ctx);
        List<TvGuide.Channel> channels = TvGuide.channels(ctx);
        List<Airing> airings = Collections.emptyList();
        IOException failed = null;
        if (options.liveTv != null) {
            try {
                airings = Gracenote.grid(ctx, http, options.liveTv, now);
            } catch (IOException e) {
                failed = e;
            }
        }
        if (airings.isEmpty()) airings = TvGuide.airings(ctx, channels, now, now + SOON_MS);
        List<Section> sections = sections(channels, airings, now, ZoneId.systemDefault(),
                DateFormat.is24HourFormat(ctx));
        // Gracenote down and nothing from the TV: keep what the row had rather than empty it.
        if (sections.isEmpty() && failed != null) throw failed;
        return ShelfContent.of(items(ctx, http, sections));
    }

    /** The cards with their pictures, downloaded; a tile where there is none or it didn't download. */
    private static List<ShelfSection> items(Context ctx, Http http, List<Section> sections) {
        List<String> urls = new ArrayList<>();
        for (Section s : sections) for (Card c : s.cards) if (c.picture != null) urls.add(sized(c.picture));
        Map<String, ShelfImage> got = new HashMap<>(ShelfImages.fetch(ctx, http, urls));
        List<ShelfSection> out = new ArrayList<>();
        for (Section s : sections) {
            List<ShelfItem> items = new ArrayList<>();
            for (Card c : s.cards) {
                ShelfImage image = c.picture == null ? null : got.get(sized(c.picture));
                if (image == null) image = tile(c.color);
                items.add(new ShelfItem(c.id, c.title, c.subtitle, ShelfItem.Shape.POSTER, image, c.link));
            }
            out.add(new ShelfSection(s.title, items));
        }
        return out;
    }

    private static String sized(String picture) {
        return picture.startsWith(GracenoteParser.PICTURES) ? picture + "?w=" + CARD : picture;
    }

    private static ShelfImage tile(int color) {
        return ShelfImage.drawn("livetv:" + LOOK + ":" + Integer.toHexString(color),
                c -> Tiles.paint(c, TILE_W, TILE_H, color, R.drawable.ic_livetv));
    }

    // ---- Plain Java, for the tests ----------------------------------------------------------------

    /**
     * The rows from {@code airings}, kept to the TV's {@code channels} when any of them are in the guide: On Now (one
     * show a channel), Sports and Movies on now, and Starting Soon (sports, movies and new episodes within the hour).
     * A show is on one card only, however many channels carry it; rows with nothing are left out.
     */
    static List<Section> sections(List<TvGuide.Channel> channels, List<Airing> airings, long nowMs, ZoneId zone,
                                  boolean h24) {
        Map<String, Long> tuned = new HashMap<>();
        for (TvGuide.Channel ch : channels) tuned.put(ChannelNumbers.key(ch.number), ch.id);
        boolean matched = false;
        for (Airing a : airings) matched |= tuned.containsKey(ChannelNumbers.key(a.channel));
        List<Airing> pool = new ArrayList<>();
        for (Airing a : airings) {
            if (matched && !tuned.containsKey(ChannelNumbers.key(a.channel))) continue;
            if (!placeholder(a.title)) pool.add(a);
        }
        pool.sort((a, b) -> {
            int c = ChannelNumbers.compare(a.channel, b.channel);
            return c != 0 ? c : Long.compare(a.startMs, b.startMs);
        });
        DateTimeFormatter clock = DateTimeFormatter.ofPattern(h24 ? "H:mm" : "h:mm a", Locale.getDefault())
                .withZone(zone);
        Set<String> shows = new HashSet<>(), onNowChannels = new HashSet<>();
        List<Card> onNow = new ArrayList<>(), sports = new ArrayList<>(), movies = new ArrayList<>(),
                soon = new ArrayList<>();
        for (Airing a : pool) {
            if (!a.onAt(nowMs)) continue;
            String channel = ChannelNumbers.key(a.channel);
            List<Card> row = a.sports ? sports : a.movie ? movies : onNow;
            if (row == onNow && onNowChannels.contains(channel)) continue;
            if (add(row, shows, a, card(a, tuned, clock, nowMs)) && row == onNow) onNowChannels.add(channel);
        }
        for (Airing a : pool) {
            if (a.startMs <= nowMs || a.startMs > nowMs + SOON_MS || !(a.sports || a.movie || a.fresh)) continue;
            add(soon, shows, a, card(a, tuned, clock, nowMs));
        }
        List<Section> out = new ArrayList<>();
        if (!onNow.isEmpty()) out.add(new Section(ON_NOW, onNow));
        if (!sports.isEmpty()) out.add(new Section(SPORTS, sports));
        if (!movies.isEmpty()) out.add(new Section(MOVIES, movies));
        if (!soon.isEmpty()) out.add(new Section(SOON, soon));
        return out.size() > ShelfContent.MAX_SECTIONS ? out.subList(0, ShelfContent.MAX_SECTIONS) : out;
    }

    /** Adds {@code card} for {@code a} unless the row is full or the show already has a card; true if it did. */
    private static boolean add(List<Card> row, Set<String> shows, Airing a, Card card) {
        if (row.size() >= ShelfContent.MAX_ITEMS) return false;
        if (!shows.add(show(a))) return false;
        row.add(card);
        return true;
    }

    /** The same show at the same time: an HD channel and its SD twin carry one. */
    private static String show(Airing a) {
        return (a.title + "\n" + (a.episode == null ? "" : a.episode) + "\n" + a.startMs).toLowerCase(Locale.ROOT);
    }

    private static Card card(Airing a, Map<String, Long> tuned, DateTimeFormatter clock, long nowMs) {
        String channel = ChannelNumbers.key(a.channel);
        Long id = tuned.get(channel);
        String where = a.station == null ? a.channel : a.channel + " " + a.station;
        String when = a.onAt(nowMs) ? "ends " + clock.format(Instant.ofEpochMilli(a.endMs))
                : "starts " + clock.format(Instant.ofEpochMilli(a.startMs));
        return new Card("tv:" + channel + ":" + a.station + ":" + a.startMs, a.title, where + " \u00b7 " + when,
                a.picture, id == null ? null : link(id), color(channel));
    }

    /** The TV provider's address for channel {@code id}, which the Live TV app tunes to. */
    static String link(long id) {
        return "content://android.media.tv/channel/" + id;
    }

    static boolean placeholder(String title) {
        return title == null || PLACEHOLDERS.contains(title.trim().toLowerCase(Locale.ROOT));
    }

    /** The tile color for a channel: the same channel always gets the same one. */
    static int color(String channel) {
        return PALETTE[Math.floorMod(String.valueOf(channel).hashCode(), PALETTE.length)];
    }
}

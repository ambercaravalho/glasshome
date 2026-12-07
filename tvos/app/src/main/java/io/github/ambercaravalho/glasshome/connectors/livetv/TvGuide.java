package io.github.ambercaravalho.glasshome.connectors.livetv;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.tv.TvContract;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.net.Uri;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The TV's own channel list and guide, from Android's TV provider, where the TV's tuner keeps them. Reading another
 * app's rows takes {@link #PERMISSION}, which the owner grants from Home Settings; without it there is nothing.
 */
public final class TvGuide {
    /** Lets an app read the channels and programmes other apps mark searchable, as they are by default. */
    public static final String PERMISSION = "android.permission.READ_TV_LISTINGS";
    /** The most programmes read at once. */
    private static final int MAX_PROGRAMS = 2000;

    /** A channel the TV's tuner can tune to. */
    static final class Channel {
        final long id;
        final String number, name;

        Channel(long id, String number, String name) {
            this.id = id;
            this.number = number;
            this.name = name;
        }
    }

    private TvGuide() {
    }

    public static boolean allowed(Context ctx) {
        return ctx.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED;
    }

    /**
     * The TV's tuner channels, in channel order: from the system's own inputs, not HDMI and not radio. When the TV
     * marks some as in its lineup, only those. Empty without {@link #PERMISSION}, or when the TV keeps none here.
     */
    static List<Channel> channels(Context ctx) {
        if (!allowed(ctx)) return Collections.emptyList();
        Set<String> tuners = tuners(ctx);
        if (tuners.isEmpty()) return Collections.emptyList();
        String[] columns = {TvContract.Channels._ID, TvContract.Channels.COLUMN_INPUT_ID,
                TvContract.Channels.COLUMN_DISPLAY_NUMBER, TvContract.Channels.COLUMN_DISPLAY_NAME,
                TvContract.Channels.COLUMN_BROWSABLE, TvContract.Channels.COLUMN_SERVICE_TYPE,
                TvContract.Channels.COLUMN_TYPE};
        List<Channel> all = new ArrayList<>(), browsable = new ArrayList<>();
        // The provider refuses a selection from an app without full access, so every row is read and sorted here.
        try (Cursor c = ctx.getContentResolver().query(TvContract.Channels.CONTENT_URI, columns, null, null, null)) {
            while (c != null && c.moveToNext()) {
                if (!tuners.contains(c.getString(1))) continue;
                if (TvContract.Channels.SERVICE_TYPE_AUDIO.equals(c.getString(5))) continue;
                if (TvContract.Channels.TYPE_PREVIEW.equals(c.getString(6))) continue;
                String number = c.getString(2);
                if (ChannelNumbers.key(number) == null) continue;
                Channel ch = new Channel(c.getLong(0), number, c.getString(3));
                all.add(ch);
                if (c.getInt(4) == 1) browsable.add(ch);
            }
        } catch (RuntimeException e) {
            return Collections.emptyList();
        }
        List<Channel> out = browsable.isEmpty() ? all : browsable;
        out.sort((a, b) -> ChannelNumbers.compare(a.number, b.number));
        List<Channel> unique = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Channel ch : out) if (seen.add(ChannelNumbers.key(ch.number))) unique.add(ch);
        return unique;
    }

    /** The TV's own guide for {@code channels} between {@code fromMs} and {@code toMs}; often empty. */
    static List<Airing> airings(Context ctx, List<Channel> channels, long fromMs, long toMs) {
        if (channels.isEmpty() || !allowed(ctx)) return Collections.emptyList();
        Map<Long, Channel> byId = new HashMap<>();
        for (Channel ch : channels) byId.put(ch.id, ch);
        Uri uri = TvContract.Programs.CONTENT_URI.buildUpon()
                .appendQueryParameter("start_time", String.valueOf(fromMs))
                .appendQueryParameter("end_time", String.valueOf(toMs))
                .build();
        String[] columns = {TvContract.Programs.COLUMN_CHANNEL_ID, TvContract.Programs.COLUMN_TITLE,
                TvContract.Programs.COLUMN_EPISODE_TITLE, TvContract.Programs.COLUMN_START_TIME_UTC_MILLIS,
                TvContract.Programs.COLUMN_END_TIME_UTC_MILLIS, TvContract.Programs.COLUMN_POSTER_ART_URI,
                TvContract.Programs.COLUMN_CANONICAL_GENRE};
        List<Airing> out = new ArrayList<>();
        try (Cursor c = ctx.getContentResolver().query(uri, columns, null, null, null)) {
            while (c != null && c.moveToNext() && out.size() < MAX_PROGRAMS) {
                Channel ch = byId.get(c.getLong(0));
                String title = c.getString(1);
                long start = c.getLong(3), end = c.getLong(4);
                if (ch == null || title == null || title.trim().isEmpty() || end <= start) continue;
                String poster = c.getString(5);
                String genre = c.getString(6);
                List<String> genres = genre == null ? Collections.emptyList()
                        : Arrays.asList(TvContract.Programs.Genres.decode(genre));
                out.add(new Airing(ch.number, ch.name, title, c.getString(2),
                        poster != null && poster.startsWith("https://") ? poster : null, start, end,
                        genres.contains(TvContract.Programs.Genres.SPORTS),
                        genres.contains(TvContract.Programs.Genres.MOVIES), false));
            }
        } catch (RuntimeException e) {
            return Collections.emptyList();
        }
        return out;
    }

    /** The TV's own tuner inputs: not passthrough (HDMI and the like) and part of the system. */
    private static Set<String> tuners(Context ctx) {
        Set<String> out = new HashSet<>();
        TvInputManager tim = ctx.getSystemService(TvInputManager.class);
        if (tim == null) return out;
        for (TvInputInfo info : tim.getTvInputList()) {
            if (info.isPassthroughInput()) continue;
            ApplicationInfo app = info.getServiceInfo().applicationInfo;
            if (app != null && (app.flags & ApplicationInfo.FLAG_SYSTEM) != 0) out.add(info.getId());
        }
        return out;
    }
}

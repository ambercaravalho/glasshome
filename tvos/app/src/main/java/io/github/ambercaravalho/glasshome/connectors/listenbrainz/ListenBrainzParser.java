package io.github.ambercaravalho.glasshome.connectors.listenbrainz;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** ListenBrainz's answers, read into songs and albums: what is playing, the recent listens and the top albums. */
final class ListenBrainzParser {
    private static final Pattern MBID = Pattern.compile("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private static final String CAA = "https://coverartarchive.org/release/";

    private ListenBrainzParser() {
    }

    /** A release's cover in the Cover Art Archive: a picture by its id, or the release's front cover. */
    static final class Cover {
        final String release;
        /** The picture's id; 0 asks for whatever the release has as its front. */
        final long id;

        Cover(String release, long id) {
            this.release = release;
            this.id = id;
        }

        /** The cover {@code size} pixels wide: 250, 500 or 1200. */
        String url(int size) {
            return CAA + release + "/" + (id > 0 ? id + "-" + size + ".jpg" : "front-" + size);
        }
    }

    static final class Track {
        final String title, artist, album, recording;
        final Cover cover;
        /** When it was listened to, in seconds; 0 for the song playing now. */
        final long listenedAt;

        Track(String title, String artist, String album, String recording, Cover cover, long listenedAt) {
            this.title = title;
            this.artist = artist;
            this.album = album;
            this.recording = recording;
            this.cover = cover;
            this.listenedAt = listenedAt;
        }

        /** The song by name, for a listen that has no recording id, as the playing song never does. */
        String nameKey() {
            return key(title) + "\n" + key(artist);
        }
    }

    static final class Album {
        final String title, artist;
        final Cover cover;
        final int listens;

        Album(String title, String artist, Cover cover, int listens) {
            this.title = title;
            this.artist = artist;
            this.cover = cover;
            this.listens = listens;
        }
    }

    /** The song playing now, or null when there is none. */
    static Track playingNow(String json) throws JSONException {
        List<Track> all = tracks(json);
        return all.isEmpty() ? null : all.get(0);
    }

    /** The listens, newest first as ListenBrainz gives them, without those that have no song or artist. */
    static List<Track> listens(String json) throws JSONException {
        return tracks(json);
    }

    /**
     * The albums of a stats answer: {@code releases} for a user's, {@code release_groups} for the whole site's. An
     * empty body (204, no stats yet) has none.
     */
    static List<Album> albums(String json) throws JSONException {
        if (json == null || json.trim().isEmpty()) return Collections.emptyList();
        JSONObject payload = new JSONObject(json).optJSONObject("payload");
        if (payload == null) return Collections.emptyList();
        JSONArray a = payload.optJSONArray("releases");
        if (a == null) a = payload.optJSONArray("release_groups");
        if (a == null) return Collections.emptyList();
        List<Album> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o == null) continue;
            String title = string(o, "release_name");
            if (title == null) title = string(o, "release_group_name");
            String artist = string(o, "artist_name");
            if (title == null || artist == null) continue;
            String release = mbid(string(o, "caa_release_mbid"));
            long caa = release == null ? 0 : o.optLong("caa_id", 0);
            if (release == null) release = mbid(string(o, "release_mbid"));
            out.add(new Album(title, artist, cover(release, caa), Math.max(0, o.optInt("listen_count"))));
        }
        return out;
    }

    private static List<Track> tracks(String json) throws JSONException {
        if (json == null || json.trim().isEmpty()) return Collections.emptyList();
        JSONObject payload = new JSONObject(json).optJSONObject("payload");
        JSONArray a = payload == null ? null : payload.optJSONArray("listens");
        if (a == null) return Collections.emptyList();
        List<Track> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            JSONObject l = a.optJSONObject(i);
            JSONObject m = l == null ? null : l.optJSONObject("track_metadata");
            if (m == null) continue;
            String title = string(m, "track_name"), artist = string(m, "artist_name");
            if (title == null || artist == null) continue;
            JSONObject map = m.optJSONObject("mbid_mapping"), info = m.optJSONObject("additional_info");
            if (map == null) map = new JSONObject();
            if (info == null) info = new JSONObject();
            String recording = mbid(string(map, "recording_mbid"));
            if (recording == null) recording = mbid(string(info, "recording_mbid"));
            String release = mbid(string(map, "caa_release_mbid"));
            long caa = release == null ? 0 : map.optLong("caa_id", 0);
            if (release == null) release = mbid(string(map, "release_mbid"));
            if (release == null) release = mbid(string(info, "release_mbid"));
            long at = l.optBoolean("playing_now") ? 0 : Math.max(0, l.optLong("listened_at", 0));
            out.add(new Track(title, artist, string(m, "release_name"), recording, cover(release, caa), at));
        }
        return out;
    }

    // ---- Plain Java, for the tests ----------------------------------------------------------------

    /**
     * Up to {@code max} of {@code listens}, each song once (its newest listen) and without {@code playing}, which
     * is the newest listen while it plays.
     */
    static List<Track> recent(List<Track> listens, Track playing, int max) {
        Set<String> seen = new HashSet<>();
        if (playing != null) {
            seen.add(playing.nameKey());
            if (playing.recording != null) seen.add(playing.recording);
        }
        List<Track> out = new ArrayList<>();
        for (Track t : listens) {
            if (out.size() >= max) break;
            boolean fresh = seen.add(t.nameKey());
            if (t.recording != null) fresh = seen.add(t.recording) && fresh;
            if (fresh) out.add(t);
        }
        return out;
    }

    /**
     * The cover of the first of {@code pool} on album {@code album} by {@code artist}, for a song or album that
     * came without one; null when there is none.
     */
    static Cover match(String album, String artist, Collection<Track> pool) {
        if (album == null) return null;
        for (Track t : pool) {
            if (t.cover != null && t.album != null && key(t.album).equals(key(album))
                    && (artist == null || key(t.artist).equals(key(artist)))) {
                return t.cover;
            }
        }
        return null;
    }

    /** How long ago {@code at} (seconds) was at {@code nowMs}, as "5 min ago"; null for a time to come or none. */
    static String ago(long at, long nowMs) {
        if (at <= 0) return null;
        long s = nowMs / 1000 - at;
        if (s < -60) return null;
        if (s < 60) return "Just now";
        long m = s / 60, h = m / 60, d = h / 24;
        if (m < 60) return m + " min ago";
        if (h < 24) return h + " hr ago";
        if (d == 1) return "Yesterday";
        if (d < 7) return d + " days ago";
        if (d < 56) return (d / 7) + " wk ago";
        return (d / 30) + " mo ago";
    }

    static Cover cover(String release, long id) {
        return release == null ? null : new Cover(release, Math.max(0, id));
    }

    static String mbid(String s) {
        if (s == null) return null;
        String t = s.trim().toLowerCase(Locale.ROOT);
        return MBID.matcher(t).matches() ? t : null;
    }

    private static String key(String s) {
        return s == null ? "" : s.replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
    }

    /** The string at {@code key}, trimmed, or null when it is missing, blank or not a string (JSON null). */
    private static String string(JSONObject o, String key) {
        Object v = o.opt(key);
        if (!(v instanceof String)) return null;
        String t = ((String) v).trim();
        return t.isEmpty() ? null : t;
    }
}

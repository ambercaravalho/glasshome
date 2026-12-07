package io.github.ambercaravalho.glasshome.connectors.youtube;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads InnerTube's answers, plain Java for the tests. YouTube moves its wrappers around often, so this never follows
 * a path from the top: it walks the whole answer and takes every video object it meets, wherever it is nested. Only a
 * change to the video objects themselves breaks it.
 */
final class InnerTubeParser {
    static final Pattern VIDEO_ID = Pattern.compile("[A-Za-z0-9_-]{11}"),
            CHANNEL_ID = Pattern.compile("UC[A-Za-z0-9_-]{22}"),
            PLAYLIST = Pattern.compile("VL[A-Za-z0-9_-]{2,64}");
    private static final Pattern AGO = Pattern.compile(
            "(?:streamed |premiered )?(\\d+) (second|minute|hour|day|week|month|year)s? ago", Pattern.CASE_INSENSITIVE),
            VIEWS = Pattern.compile("(?:[\\d.,]+[KMB]?|no) (?:views?|watching)", Pattern.CASE_INSENSITIVE);
    /** The objects a video comes in: search and channel results, grids, playlists, and the newer lockups. */
    private static final Set<String> RENDERERS = new HashSet<>(Arrays.asList("videoRenderer",
            "gridVideoRenderer", "compactVideoRenderer", "playlistVideoRenderer"));
    private static final String LOCKUP = "lockupViewModel";
    private static final int MAX_DEPTH = 80;

    /** One video, as far as a card needs it. */
    static final class Video {
        final String id, title;
        /** The channel's name, or null when the answer doesn't say. */
        final String channel;
        /** "3 days ago" as YouTube says it, or null; and that in seconds, or -1. */
        final String when;
        final long ageS;

        Video(String id, String title, String channel, String when) {
            this.id = id;
            this.title = title;
            this.channel = channel;
            this.when = when;
            this.ageS = age(when);
        }

        Video withChannel(String name) {
            return new Video(id, title, name, when);
        }
    }

    private InnerTubeParser() {
    }

    static JSONObject parse(String body) throws IOException {
        try {
            return new JSONObject(body);
        } catch (JSONException e) {
            throw new IOException("not json");
        }
    }

    /**
     * Every video in {@code root}, in the order they appear and each once. Shorts, live streams and premieres yet
     * to start are left out: a Short isn't a TV video, and the others have no fixed picture or time.
     */
    static List<Video> videos(JSONObject root) {
        List<Video> out = new ArrayList<>();
        walk(root, out, new HashSet<>(), 0);
        return out;
    }

    private static void walk(Object node, List<Video> out, Set<String> seen, int depth) {
        if (depth > MAX_DEPTH) return;
        if (node instanceof JSONArray) {
            JSONArray a = (JSONArray) node;
            for (int i = 0; i < a.length(); i++) walk(a.opt(i), out, seen, depth + 1);
            return;
        }
        if (!(node instanceof JSONObject)) return;
        JSONObject o = (JSONObject) node;
        for (Iterator<String> it = o.keys(); it.hasNext(); ) {
            String key = it.next();
            Object v = o.opt(key);
            if (v instanceof JSONObject && (RENDERERS.contains(key) || LOCKUP.equals(key))) {
                Video video = LOCKUP.equals(key) ? lockup((JSONObject) v) : renderer((JSONObject) v);
                if (video != null && seen.add(video.id)) out.add(video);
            } else {
                walk(v, out, seen, depth + 1);
            }
        }
    }

    /** A {@code videoRenderer} and its kin, or null when it isn't a plain video. */
    static Video renderer(JSONObject r) {
        String id = r.optString("videoId", "");
        String title = text(r.opt("title"));
        if (!VIDEO_ID.matcher(id).matches() || title == null) return null;
        if (r.has("upcomingEventData")) return null;
        JSONObject nav = r.optJSONObject("navigationEndpoint");
        if (nav != null && nav.has("reelWatchEndpoint")) return null;
        JSONArray badges = r.optJSONArray("badges");
        for (int i = 0; badges != null && i < badges.length(); i++) {
            JSONObject b = badges.optJSONObject(i);
            JSONObject m = b == null ? null : b.optJSONObject("metadataBadgeRenderer");
            if (m != null && m.optString("style", "").contains("LIVE")) return null;
        }
        JSONArray overlays = r.optJSONArray("thumbnailOverlays");
        for (int i = 0; overlays != null && i < overlays.length(); i++) {
            JSONObject b = overlays.optJSONObject(i);
            JSONObject s = b == null ? null : b.optJSONObject("thumbnailOverlayTimeStatusRenderer");
            String style = s == null ? "" : s.optString("style", "");
            if (style.equals("LIVE") || style.equals("SHORTS") || style.equals("UPCOMING")) return null;
        }
        String channel = text(r.opt("ownerText"));
        if (channel == null) channel = text(r.opt("longBylineText"));
        if (channel == null) channel = text(r.opt("shortBylineText"));
        return new Video(id, title, channel, text(r.opt("publishedTimeText")));
    }

    /** A {@code lockupViewModel}, or null when it isn't a plain video. */
    static Video lockup(JSONObject l) {
        if (!"LOCKUP_CONTENT_TYPE_VIDEO".equals(l.optString("contentType", ""))) return null;
        String id = l.optString("contentId", "");
        JSONObject meta = object(l, "metadata", "lockupMetadataViewModel");
        String title = meta == null ? null : text(meta.opt("title"));
        if (!VIDEO_ID.matcher(id).matches() || title == null) return null;
        if (liveBadge(l.opt("contentImage"), 0)) return null;
        List<String> parts = new ArrayList<>();
        JSONArray rows = meta == null ? null : arrayAt(meta, "metadata", "contentMetadataViewModel", "metadataRows");
        for (int i = 0; rows != null && i < rows.length(); i++) {
            JSONObject row = rows.optJSONObject(i);
            JSONArray ps = row == null ? null : row.optJSONArray("metadataParts");
            for (int j = 0; ps != null && j < ps.length(); j++) {
                JSONObject p = ps.optJSONObject(j);
                String t = p == null ? null : text(p.opt("text"));
                if (t != null) parts.add(t);
            }
        }
        String when = null, channel = null;
        for (String p : parts) {
            String lower = p.toLowerCase(Locale.ROOT);
            if (lower.startsWith("scheduled for") || lower.startsWith("premieres")) return null;
            if (when == null && AGO.matcher(p).matches()) when = p;
            else if (channel == null && !AGO.matcher(p).matches() && !VIEWS.matcher(p).matches()) channel = p;
        }
        return new Video(id, title, channel, when);
    }

    /** Whether a lockup's picture carries a LIVE or UPCOMING badge. */
    private static boolean liveBadge(Object node, int depth) {
        if (depth > 12) return false;
        if (node instanceof JSONArray) {
            JSONArray a = (JSONArray) node;
            for (int i = 0; i < a.length(); i++) if (liveBadge(a.opt(i), depth + 1)) return true;
            return false;
        }
        if (!(node instanceof JSONObject)) return false;
        JSONObject o = (JSONObject) node;
        JSONObject badge = o.optJSONObject("thumbnailBadgeViewModel");
        if (badge != null) {
            String style = badge.optString("badgeStyle", ""), text = badge.optString("text", "");
            if (style.contains("LIVE") || text.equalsIgnoreCase("live") || text.equalsIgnoreCase("upcoming")) return true;
        }
        for (Iterator<String> it = o.keys(); it.hasNext(); ) {
            if (liveBadge(o.opt(it.next()), depth + 1)) return true;
        }
        return false;
    }

    /** The channel's name on a channel's page, or null. */
    static String channelTitle(JSONObject root) {
        JSONObject m = object(root, "metadata", "channelMetadataRenderer");
        String t = m == null ? null : clean(m.optString("title", null));
        if (t != null) return t;
        JSONObject h = object(root, "header", "pageHeaderRenderer");
        return h == null ? null : clean(h.optString("pageTitle", null));
    }

    /** The UC… id a resolved channel link points to, or null. */
    static String channelId(JSONObject root) {
        JSONObject b = object(root, "endpoint", "browseEndpoint");
        String id = b == null ? "" : b.optString("browseId", "");
        return CHANNEL_ID.matcher(id).matches() ? id : null;
    }

    /** The browse id (VL…) of the Trending playlist on YouTube Music's charts, or null. */
    static String trendingPlaylist(JSONObject root) {
        return trending(root, 0);
    }

    private static String trending(Object node, int depth) {
        if (depth > MAX_DEPTH) return null;
        if (node instanceof JSONArray) {
            JSONArray a = (JSONArray) node;
            for (int i = 0; i < a.length(); i++) {
                String id = trending(a.opt(i), depth + 1);
                if (id != null) return id;
            }
            return null;
        }
        if (!(node instanceof JSONObject)) return null;
        JSONObject o = (JSONObject) node;
        JSONObject item = o.optJSONObject("musicTwoRowItemRenderer");
        if (item != null) {
            String title = text(item.opt("title"));
            JSONObject b = object(item, "navigationEndpoint", "browseEndpoint");
            String id = b == null ? "" : b.optString("browseId", "");
            if (title != null && title.toLowerCase(Locale.ROOT).startsWith("trending")
                    && PLAYLIST.matcher(id).matches()) {
                return id;
            }
        }
        for (Iterator<String> it = o.keys(); it.hasNext(); ) {
            String id = trending(o.opt(it.next()), depth + 1);
            if (id != null) return id;
        }
        return null;
    }

    /** "3 days ago" (or "Streamed 3 days ago") in seconds, or -1 when it isn't one. */
    static long age(String when) {
        if (when == null) return -1;
        Matcher m = AGO.matcher(when.trim());
        if (!m.matches()) return -1;
        long n;
        try {
            n = Long.parseLong(m.group(1));
        } catch (NumberFormatException e) {
            return -1;
        }
        switch (m.group(2).toLowerCase(Locale.ROOT)) {
            case "second": return n;
            case "minute": return n * 60;
            case "hour": return n * 3_600;
            case "day": return n * 86_400;
            case "week": return n * 604_800;
            case "month": return n * 2_592_000;
            default: return n * 31_536_000;
        }
    }

    /** The text of a {simpleText}, {runs: [{text}]} or {content} object, or of a string; null when blank. */
    static String text(Object o) {
        if (o instanceof String) return clean((String) o);
        if (!(o instanceof JSONObject)) return null;
        JSONObject j = (JSONObject) o;
        if (j.has("simpleText")) return clean(j.optString("simpleText", null));
        if (j.has("content")) return clean(j.optString("content", null));
        JSONArray runs = j.optJSONArray("runs");
        if (runs == null) return null;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < runs.length(); i++) {
            JSONObject r = runs.optJSONObject(i);
            if (r != null) b.append(r.optString("text", ""));
        }
        return clean(b.toString());
    }

    private static String clean(String s) {
        if (s == null) return null;
        String t = s.replaceAll("\\s+", " ").trim();
        return t.isEmpty() ? null : t;
    }

    private static JSONObject object(JSONObject o, String... path) {
        JSONObject at = o;
        for (String key : path) {
            at = at.optJSONObject(key);
            if (at == null) return null;
        }
        return at;
    }

    private static JSONArray arrayAt(JSONObject o, String... path) {
        JSONObject at = o;
        for (int i = 0; i < path.length - 1; i++) {
            at = at.optJSONObject(path[i]);
            if (at == null) return null;
        }
        return at.optJSONArray(path[path.length - 1]);
    }
}

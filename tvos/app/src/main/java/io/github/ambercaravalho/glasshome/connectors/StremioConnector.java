package io.github.ambercaravalho.glasshome.connectors;

import android.content.Context;

import io.github.ambercaravalho.glasshome.Http;
import io.github.ambercaravalho.glasshome.ShelfAccount;
import io.github.ambercaravalho.glasshome.ShelfConnector;
import io.github.ambercaravalho.glasshome.ShelfContent;
import io.github.ambercaravalho.glasshome.ShelfImage;
import io.github.ambercaravalho.glasshome.ShelfImages;
import io.github.ambercaravalho.glasshome.ShelfItem;
import io.github.ambercaravalho.glasshome.ShelfSection;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.time.Instant;
import java.time.format.DateTimeParseException;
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
 * Stremio's Top Shelf: Continue Watching and the Library from the owner's Stremio account, or Cinemeta's popular
 * movies and series when signed out. OK on a Continue Watching card resumes it in Stremio Origin (the official app
 * opens the episode); any other card opens the title's page. It shows the account's main profile: Stremio Origin
 * keeps its other profiles sealed in the library, as entries of type "other" that are left out here.
 */
public final class StremioConnector implements ShelfConnector, ShelfAccount {
    public static final String ID = "stremio", ORIGIN = "app.stremioorigin.tv", OFFICIAL = "com.stremio.one";
    static final int CONTINUE = 10, LIBRARY = 12, POPULAR = 12;
    /** The link service's answer while the code is not approved yet. */
    static final int PENDING = 101;
    private static final String API = "https://api.strem.io/api/", LINK = "https://link.stremio.com/api/v2/",
            CINEMETA = "https://v3-cinemeta.strem.io/catalog/";
    private static final String KEY = "stremio.key", USER = "stremio.user";
    private static final Pattern TT = Pattern.compile("tt\\d+"),
            EPISODE = Pattern.compile("(tt\\d+):(\\d+):(\\d+)"),
            SAFE = Pattern.compile("[A-Za-z0-9:._-]+");

    /** One title of the library or a catalog, as far as the Top Shelf needs it. */
    static final class Title {
        final String type, id, name, poster, videoId;
        final boolean removed, temp;
        final long offsetMs, durationMs, watchedAt, changedAt;

        Title(String type, String id, String name, String poster, String videoId, boolean removed, boolean temp,
              long offsetMs, long durationMs, long watchedAt, long changedAt) {
            this.type = type;
            this.id = id;
            this.name = name;
            this.poster = poster;
            this.videoId = videoId;
            this.removed = removed;
            this.temp = temp;
            this.offsetMs = offsetMs;
            this.durationMs = durationMs;
            this.watchedAt = watchedAt;
            this.changedAt = changedAt;
        }
    }

    /** An API answer that came back with an error instead of a result. */
    static final class Refused extends IOException {
        final int code;

        Refused(int code) {
            super("refused " + code);
            this.code = code;
        }
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String label() {
        return "Stremio";
    }

    @Override
    public boolean serves(String pkg) {
        return ORIGIN.equals(pkg) || OFFICIAL.equals(pkg);
    }

    @Override
    public long maxAgeMs() {
        return 5 * 60_000L;
    }

    @Override
    public ShelfAccount account() {
        return this;
    }

    @Override
    public ShelfContent load(Context ctx, String pkg) throws IOException {
        Http http = new Http(ctx);
        String key = ShelfAccount.stored(ctx, KEY);
        if (key != null) {
            try {
                String body = http.post(API + "datastoreGet", json("authKey", key, "collection", "libraryItem",
                        "ids", new JSONArray(), "all", true));
                List<Title> all = titles(array(result(body)));
                List<Title> watching = continueWatching(all);
                List<Title> library = library(all, watching);
                if (!watching.isEmpty() || !library.isEmpty()) {
                    List<ShelfSection> sections = new ArrayList<>();
                    sections.add(new ShelfSection("Continue Watching", cards(ctx, http, pkg, watching, true)));
                    sections.add(new ShelfSection("Library", cards(ctx, http, pkg, library, false)));
                    return ShelfContent.of(sections);
                }
            } catch (Refused e) {
                signOut(ctx);
            }
        }
        List<ShelfSection> sections = new ArrayList<>();
        for (String type : Arrays.asList("movie", "series")) {
            List<Title> top = catalog(http.text(CINEMETA + type + "/top.json"), type);
            sections.add(new ShelfSection(type.equals("movie") ? "Popular Movies" : "Popular Series",
                    cards(ctx, http, pkg, top, false)));
        }
        return ShelfContent.of(sections);
    }

    /**
     * The cards for {@code titles}, each with the first of its pictures that downloads, wide ones for watching, and
     * the title's full-screen background behind it when it has one.
     */
    private static List<ShelfItem> cards(Context ctx, Http http, String pkg, List<Title> titles, boolean watching) {
        List<List<String>> choices = new ArrayList<>();
        for (Title t : titles) choices.add(watching ? Arrays.asList(still(t), background(t.id), poster(t))
                : Collections.singletonList(poster(t)));
        Map<String, ShelfImage> got = new HashMap<>();
        for (int pass = 0; pass < 3; pass++) {
            List<String> next = new ArrayList<>();
            for (List<String> c : choices) {
                if (Collections.disjoint(c, got.keySet()) && nth(c, pass) != null) next.add(nth(c, pass));
            }
            if (next.isEmpty()) break;
            got.putAll(ShelfImages.fetch(ctx, http, next));
        }
        String[] pictures = new String[titles.size()];
        List<String> backgrounds = new ArrayList<>();
        for (int i = 0; i < titles.size(); i++) {
            for (String u : choices.get(i)) {
                if (u != null && got.containsKey(u)) {
                    pictures[i] = u;
                    break;
                }
            }
            String b = background(titles.get(i).id);
            if (pictures[i] != null && b != null && !got.containsKey(b)) backgrounds.add(b);
        }
        if (!backgrounds.isEmpty()) got.putAll(ShelfImages.fetch(ctx, http, backgrounds));
        List<ShelfItem> out = new ArrayList<>();
        for (int i = 0; i < titles.size(); i++) {
            Title t = titles.get(i);
            String url = pictures[i];
            if (url == null) continue;
            boolean wide = watching && !url.equals(poster(t));
            String link = watching ? continueLink(pkg, t) : detailLink(t);
            String b = background(t.id);
            out.add(new ShelfItem((watching ? "cw:" : "t:") + t.type + ":" + t.id, t.name,
                    watching ? subtitle(t) : null, wide ? ShelfItem.Shape.WIDE : ShelfItem.Shape.POSTER,
                    got.get(url), link, b == null ? null : got.get(b)));
        }
        return out;
    }

    /** The {@code n}th picture of {@code choices} that exists, counting from 0, or null. */
    static String nth(List<String> choices, int n) {
        for (String u : choices) if (u != null && n-- == 0) return u;
        return null;
    }

    // ---- The account -----------------------------------------------------------------------------

    @Override
    public String name() {
        return "Stremio";
    }

    @Override
    public boolean signedIn(Context ctx) {
        return ShelfAccount.stored(ctx, KEY) != null;
    }

    @Override
    public String user(Context ctx) {
        return signedIn(ctx) ? ShelfAccount.stored(ctx, USER) : null;
    }

    @Override
    public Code start(Context ctx, Http http) throws IOException {
        JSONObject r = object(result(http.text(LINK + "create?type=Create")));
        String code = r.optString("code", ""), link = r.optString("link", ""), qr = r.optString("qrcode", "");
        if (!SAFE.matcher(code).matches() || !link.startsWith("https://") || !qr.startsWith("https://")) {
            throw new IOException("no code");
        }
        return new Code(code, link, qr);
    }

    @Override
    public boolean check(Context ctx, Http http, Code code) throws IOException {
        String key;
        try {
            key = object(result(http.text(LINK + "read?type=Read&code=" + Http.encode(code.code))))
                    .optString("authKey", "");
        } catch (Refused e) {
            if (e.code == PENDING) return false;
            throw new ShelfAccount.CodeRefused(e.getMessage());
        }
        if (key.isEmpty()) throw new IOException("no key");
        JSONObject user = object(result(http.post(API + "getUser", json("type", "GetUser", "authKey", key))));
        if (user.optString("_id", "").isEmpty()) throw new IOException("no account");
        String email = user.optString("email", "");
        if (!ShelfAccount.store(ctx, KEY, key, USER, email.isEmpty() ? null : email)) {
            throw new IOException("not saved");
        }
        return true;
    }

    @Override
    public void signOut(Context ctx) {
        ShelfAccount.store(ctx, KEY, null, USER, null);
    }

    // ---- Reading the answers (plain Java, for the tests) -------------------------------------------

    /** The "result" of an API answer, or {@link Refused} with the error's code. */
    static Object result(String body) throws IOException {
        try {
            JSONObject o = new JSONObject(body);
            Object error = o.opt("error");
            if (error != null && error != JSONObject.NULL && !Boolean.FALSE.equals(error)) {
                throw new Refused(error instanceof JSONObject ? ((JSONObject) error).optInt("code", 0) : 0);
            }
            Object r = o.opt("result");
            if (r == null || r == JSONObject.NULL) throw new IOException("no result");
            return r;
        } catch (JSONException e) {
            throw new IOException("not json");
        }
    }

    /** The library's titles worth a card: a named movie, series or other kind of video, never "other". */
    static List<Title> titles(JSONArray items) {
        List<Title> out = new ArrayList<>();
        for (int i = 0; i < items.length(); i++) {
            JSONObject o = items.optJSONObject(i);
            if (o == null) continue;
            String type = o.optString("type", ""), id = o.optString("_id", ""), name = o.optString("name", "");
            if (type.isEmpty() || type.equals("other") || !SAFE.matcher(type).matches()
                    || !SAFE.matcher(id).matches() || name.trim().isEmpty()) continue;
            JSONObject s = o.optJSONObject("state");
            if (s == null) s = new JSONObject();
            String video = s.optString("video_id", "");
            out.add(new Title(type, id, name, o.optString("poster", ""), SAFE.matcher(video).matches() ? video : null,
                    o.optBoolean("removed", false), o.optBoolean("temp", false), s.optLong("timeOffset", 0),
                    s.optLong("duration", 0), time(s.optString("lastWatched", "")),
                    time(o.optString("_mtime", ""))));
        }
        return out;
    }

    /** Stremio's Continue Watching: started and not finished, most recently watched first. */
    static List<Title> continueWatching(List<Title> all) {
        List<Title> out = new ArrayList<>();
        for (Title t : all) if ((!t.removed || t.temp) && t.offsetMs > 0) out.add(t);
        Collections.sort(out, (a, b) -> Long.compare(b.watchedAt, a.watchedAt));
        return out.size() > CONTINUE ? new ArrayList<>(out.subList(0, CONTINUE)) : out;
    }

    /** The titles kept in the library, most recently changed first, without the ones in {@code watching}. */
    static List<Title> library(List<Title> all, List<Title> watching) {
        Set<String> skip = new HashSet<>();
        for (Title t : watching) skip.add(t.id);
        List<Title> out = new ArrayList<>();
        for (Title t : all) if (!t.removed && !t.temp && !skip.contains(t.id)) out.add(t);
        Collections.sort(out, (a, b) -> Long.compare(b.changedAt, a.changedAt));
        return out.size() > LIBRARY ? new ArrayList<>(out.subList(0, LIBRARY)) : out;
    }

    /** A Cinemeta catalog's titles of {@code type}, up to {@link #POPULAR}. */
    static List<Title> catalog(String body, String type) throws IOException {
        JSONArray metas;
        try {
            metas = new JSONObject(body).optJSONArray("metas");
        } catch (JSONException e) {
            throw new IOException("not json");
        }
        List<Title> out = new ArrayList<>();
        if (metas == null) return out;
        for (int i = 0; i < metas.length() && out.size() < POPULAR; i++) {
            JSONObject m = metas.optJSONObject(i);
            if (m == null) continue;
            String id = m.optString("id", ""), name = m.optString("name", "");
            if (!SAFE.matcher(id).matches() || name.trim().isEmpty()) continue;
            out.add(new Title(type, id, name, m.optString("poster", ""), null, false, false, 0, 0, 0, 0));
        }
        return out;
    }

    /** The still of the episode {@code t} was watching, or null for a film or a title not on IMDb. */
    static String still(Title t) {
        if (t.videoId == null) return null;
        Matcher m = EPISODE.matcher(t.videoId);
        if (!m.matches() || !m.group(1).equals(t.id)) return null;
        return "https://episodes.metahub.space/" + m.group(1) + "/" + m.group(2) + "/" + m.group(3) + "/w780.jpg";
    }

    /** The wide picture of an IMDb title, or null. */
    static String background(String id) {
        return TT.matcher(id).matches() ? "https://images.metahub.space/background/medium/" + id + "/img" : null;
    }

    /** The title's own poster when it is https, else the IMDb title's poster, else null. */
    static String poster(Title t) {
        if (t.poster.startsWith("https://")) return t.poster;
        return TT.matcher(t.id).matches() ? "https://images.metahub.space/poster/medium/" + t.id + "/img" : null;
    }

    /** "S2, E5" for an episode, "38 min left" for a film, or null. */
    static String subtitle(Title t) {
        if (t.videoId != null) {
            Matcher m = EPISODE.matcher(t.videoId);
            if (m.matches() && m.group(1).equals(t.id)) {
                return "S" + Integer.parseInt(m.group(2)) + ", E" + Integer.parseInt(m.group(3));
            }
        }
        if (t.durationMs <= 0 || t.offsetMs >= t.durationMs) return null;
        long left = Math.max(1, Math.round((t.durationMs - t.offsetMs) / 60_000.0));
        return String.format(Locale.ROOT, "%d min left", left);
    }

    /** What OK on a Continue Watching card opens: playback where it stopped in Origin, the episode elsewhere. */
    static String continueLink(String pkg, Title t) {
        String video = t.videoId != null ? t.videoId : t.id;
        if (ORIGIN.equals(pkg)) return "stremio://play/" + t.type + "/" + t.id + "/" + video;
        return "stremio:///detail/" + t.type + "/" + t.id + "/" + video;
    }

    static String detailLink(Title t) {
        return "stremio:///detail/" + t.type + "/" + t.id;
    }

    private static long time(String iso) {
        if (iso == null || iso.isEmpty()) return 0;
        try {
            return Instant.parse(iso).toEpochMilli();
        } catch (DateTimeParseException e) {
            return 0;
        }
    }

    private static JSONArray array(Object o) throws IOException {
        if (o instanceof JSONArray) return (JSONArray) o;
        throw new IOException("not a list");
    }

    private static JSONObject object(Object o) throws IOException {
        if (o instanceof JSONObject) return (JSONObject) o;
        throw new IOException("not an object");
    }

    private static String json(Object... pairs) {
        try {
            JSONObject o = new JSONObject();
            for (int i = 0; i + 1 < pairs.length; i += 2) o.put((String) pairs[i], pairs[i + 1]);
            return o.toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }
}

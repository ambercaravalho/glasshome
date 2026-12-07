package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.util.AtomicFile;
import android.util.Log;

import io.github.ambercaravalho.glasshome.connectors.SettingsConnector;
import io.github.ambercaravalho.glasshome.connectors.StremioConnector;
import io.github.ambercaravalho.glasshome.connectors.listenbrainz.ListenBrainzConnector;
import io.github.ambercaravalho.glasshome.connectors.livetv.Lineup;
import io.github.ambercaravalho.glasshome.connectors.livetv.LiveTvConnector;
import io.github.ambercaravalho.glasshome.connectors.play.PlayStoreConnector;
import io.github.ambercaravalho.glasshome.connectors.youtube.YouTubeConnector;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * Home's settings: the defaults below, overlaid by {@code config.json} in the app's private files folder, which
 * Home Settings edits a key at a time. Every key is optional; a missing or badly typed one keeps its default.
 */
final class Config {
    private static final String TAG = "Home.Config";
    static final String FILE_NAME = "config.json";
    static final String APPS_ORDER = "apps_order", HIDDEN_APPS = "hidden_apps", LABELS = "labels",
            LIVE_TV_PACKAGE = "live_tv_package", IDLE_SCREENSAVER_MINUTES = "idle_screensaver_minutes",
            BACK_OPENS_SCREENSAVER = "back_opens_screensaver", GRID_DIM = "grid_dim", INPUTS_PILL = "inputs_pill",
            SHELF_CONNECTORS = "shelf_connectors", SCREENSAVER_SOURCE = "screensaver_source",
            SCREENSAVER_CATEGORIES = "screensaver_categories", PERFORMANCE = "performance",
            ANIMATIONS = "animations", GLASS_EFFECTS = "glass_effects", SCREENSAVER_MOTION = "screensaver_motion",
            CHECK_UPDATES = "check_updates", YOUTUBE_CHANNELS = "youtube_channels", YOUTUBE_TOPICS = "youtube_topics",
            YOUTUBE_TRENDING = "youtube_trending", LISTENBRAINZ_USER = "listenbrainz_user",
            LIVE_TV_POSTAL_CODE = "live_tv_postal_code", LIVE_TV_LINEUP = "live_tv_lineup";
    /** Every key {@link #parse} reads. */
    static final List<String> KEYS = Collections.unmodifiableList(Arrays.asList(APPS_ORDER, HIDDEN_APPS, LABELS,
            LIVE_TV_PACKAGE, IDLE_SCREENSAVER_MINUTES, BACK_OPENS_SCREENSAVER, GRID_DIM, INPUTS_PILL, SHELF_CONNECTORS,
            SCREENSAVER_SOURCE, SCREENSAVER_CATEGORIES, PERFORMANCE, ANIMATIONS, GLASS_EFFECTS, SCREENSAVER_MOTION,
            CHECK_UPDATES, YOUTUBE_CHANNELS, YOUTUBE_TOPICS, YOUTUBE_TRENDING, LISTENBRAINZ_USER, LIVE_TV_POSTAL_CODE,
            LIVE_TV_LINEUP));
    /** How many channels and topics the YouTube Top Shelf takes. */
    static final int MAX_YOUTUBE_CHANNELS = 10, MAX_YOUTUBE_TOPICS = 5;
    /** The longest ListenBrainz username kept; a longer one is cut. */
    static final int MAX_LISTENBRAINZ_USER = 64;
    /** The switches a preset gives values to; choosing a preset removes the owner's own. */
    static final List<String> PERFORMANCE_SWITCHES = Collections.unmodifiableList(Arrays.asList(ANIMATIONS,
            GLASS_EFFECTS, SCREENSAVER_MOTION));
    static final int MAX_IDLE = 120, MAX_GRID_DIM = 90;
    static final String DEFAULT_SOURCE = "wikimedia";
    private static final long MAX_BYTES = 64 * 1024;
    /** What tools/theme.sh used to leave in the external files folder, removed once the settings have moved. */
    private static final String[] LEGACY_FILES = {FILE_NAME, "wallpaper.jpg", "theme_revision"};
    private static boolean migrated;

    /** Packages first in this order (the top row); the rest follow alphabetically. */
    final List<String> appsOrder;
    final List<String> hiddenApps;
    /** Package to the name shown instead of the app's own. */
    final Map<String, String> labels;
    /** The TV's Live TV app: the Inputs menu's last row, and the app HDMI and the tuner open through. */
    final String liveTvPackage;
    /** Idle time on Home before the screensaver; 0 is off. */
    final int idleScreensaverMinutes;
    final boolean backOpensScreensaver;
    /** Percent of black over the blurred backdrop behind the lower rows. */
    final int gridDim;
    /** The Inputs button in the status pill beside the time. Apple has none; Control Center has Inputs too. */
    final boolean inputsPill;
    /** Package to the id of the connector whose content its Top Shelf shows; an app not listed shows its picture. */
    final Map<String, String> shelfConnectors;
    /** The id of the screensaver's photo source; an unknown one is the default source. */
    final String screensaverSource;
    /** The chosen categories of every source, each as "source/category"; none for a source means its defaults. */
    final List<String> screensaverCategories;
    /** The {@link Performance.Preset} id: auto, full, reduced or minimal. */
    final String performance;
    /** The owner's switches over the preset; null follows it. */
    final Boolean animations, glassEffects, screensaverMotion;
    /** Home asks GitHub for a newer glasshome once a day; installing always waits for the owner. */
    final boolean checkUpdates;
    /** The YouTube Top Shelf's channels (an @handle or a UC… id each) and search topics. */
    final List<String> youtubeChannels, youtubeTopics;
    /** Whether the YouTube Top Shelf shows Trending; adding the first channel or topic turns it off. */
    final boolean youtubeTrending;
    /** Whose listening the music apps' Top Shelf shows; "" shows what ListenBrainz's listeners play most. */
    final String listenBrainzUser;
    /** The ZIP or postal code the Live TV Top Shelf's listings are for; "" leaves it to the TV's own guide. */
    final String liveTvPostalCode;
    /** The provider there, as Gracenote names it; an empty headend is the antenna's channels. */
    final String liveTvHeadend, liveTvDevice, liveTvLineupName;

    private Config(List<String> appsOrder, List<String> hiddenApps, Map<String, String> labels, String liveTvPackage,
                   int idleScreensaverMinutes, boolean backOpensScreensaver, int gridDim, boolean inputsPill,
                   Map<String, String> shelfConnectors, String screensaverSource, List<String> screensaverCategories,
                   String performance, Boolean animations, Boolean glassEffects, Boolean screensaverMotion,
                   boolean checkUpdates, List<String> youtubeChannels, List<String> youtubeTopics,
                   boolean youtubeTrending, String listenBrainzUser, String liveTvPostalCode, String liveTvHeadend,
                   String liveTvDevice, String liveTvLineupName) {
        this.listenBrainzUser = listenBrainzUser;
        this.liveTvPostalCode = liveTvPostalCode;
        this.liveTvHeadend = liveTvHeadend;
        this.liveTvDevice = liveTvDevice;
        this.liveTvLineupName = liveTvLineupName;
        this.youtubeChannels = Collections.unmodifiableList(youtubeChannels);
        this.youtubeTopics = Collections.unmodifiableList(youtubeTopics);
        this.youtubeTrending = youtubeTrending;
        this.performance = performance;
        this.animations = animations;
        this.glassEffects = glassEffects;
        this.screensaverMotion = screensaverMotion;
        this.appsOrder = Collections.unmodifiableList(appsOrder);
        this.hiddenApps = Collections.unmodifiableList(hiddenApps);
        this.labels = Collections.unmodifiableMap(labels);
        this.liveTvPackage = liveTvPackage;
        this.idleScreensaverMinutes = idleScreensaverMinutes;
        this.backOpensScreensaver = backOpensScreensaver;
        this.gridDim = gridDim;
        this.inputsPill = inputsPill;
        this.shelfConnectors = Collections.unmodifiableMap(shelfConnectors);
        this.screensaverSource = screensaverSource;
        this.screensaverCategories = Collections.unmodifiableList(screensaverCategories);
        this.checkUpdates = checkUpdates;
    }

    /** The defaults: this TV's apps (Hisense hengshan, Google TV 12). */
    static Config defaults() {
        return new Config(
                new ArrayList<>(Arrays.asList("io.gh.reisxd.tizentube.cobalt", "app.stremioorigin.tv",
                        "com.spotify.tv.android", "com.vt.tv.tvcenter")),
                new ArrayList<>(Arrays.asList("com.vt.tv.ai_sense", "com.vt.tv.singlelisten")),
                new HashMap<>(), "com.vt.tv.tvcenter", 3, true, 45, true,
                defaultConnectors(), DEFAULT_SOURCE, new ArrayList<>(), Performance.Preset.AUTO.id, null, null, null,
                true, new ArrayList<>(), new ArrayList<>(), true, "", "", "", "", "");
    }

    /**
     * Both Stremio apps, the YouTube apps, the music apps, the Live TV apps, the Play Store and TV Settings show their
     * Top Shelf until the owner chooses otherwise.
     */
    private static Map<String, String> defaultConnectors() {
        Map<String, String> m = new HashMap<>();
        m.put(StremioConnector.ORIGIN, StremioConnector.ID);
        m.put(StremioConnector.OFFICIAL, StremioConnector.ID);
        for (String pkg : YouTubeConnector.PACKAGES) m.put(pkg, YouTubeConnector.ID);
        for (String pkg : ListenBrainzConnector.PACKAGES) m.put(pkg, ListenBrainzConnector.ID);
        for (String pkg : LiveTvConnector.PACKAGES) m.put(pkg, LiveTvConnector.ID);
        m.put(PlayStoreConnector.PACKAGE, PlayStoreConnector.ID);
        m.put(SettingsConnector.PACKAGE, SettingsConnector.ID);
        return m;
    }

    static File dir(Context ctx) {
        migrate(ctx);
        return ctx.getFilesDir();
    }

    /**
     * Moves a config.json that tools/theme.sh or an older Home Settings left on /sdcard, where other apps can read
     * it, into private storage, and removes the wallpapers that came with it. Once a process.
     */
    private static synchronized void migrate(Context ctx) {
        if (migrated) return;
        migrated = true;
        File legacy = ctx.getExternalFilesDir(null);
        if (legacy == null) return;
        File old = new File(legacy, FILE_NAME);
        File now = new File(ctx.getFilesDir(), FILE_NAME);
        try {
            if (old.isFile() && !now.exists() && old.length() <= MAX_BYTES) {
                Files.copy(old.toPath(), now.toPath());
            }
        } catch (IOException e) {
            Log.w(TAG, "cannot move config.json: " + e);
            return;
        }
        for (String name : LEGACY_FILES) deleteQuietly(new File(legacy, name));
        File wallpapers = new File(legacy, "wallpapers");
        File[] files = wallpapers.listFiles();
        if (files != null) for (File f : files) deleteQuietly(f);
        deleteQuietly(wallpapers);
    }

    private static void deleteQuietly(File f) {
        if (f.exists() && !f.delete()) Log.w(TAG, "cannot delete " + f.getName());
    }

    static Config load(Context ctx) {
        Config d = defaults();
        File dir = dir(ctx);
        File file = dir == null ? null : new File(dir, FILE_NAME);
        if (file == null || !file.isFile() || file.length() > MAX_BYTES) return d;
        try {
            return parse(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8), d);
        } catch (Exception e) {
            Log.w(TAG, "config.json ignored: " + e);
            return d;
        }
    }

    static Config parse(String text, Config d) {
        JSONObject json;
        try {
            json = new JSONObject(text);
        } catch (Exception e) {
            return d;
        }
        String postal = liveTvPostalCode(json.opt(LIVE_TV_POSTAL_CODE), d.liveTvPostalCode);
        JSONObject lineup = postal.isEmpty() ? null : json.optJSONObject(LIVE_TV_LINEUP);
        String headend = lineup == null ? null : Lineup.headend(lineup.optString("headend", ""));
        String device = headend == null ? null : Lineup.device(lineup.optString("device", ""));
        boolean provider = device != null && !Lineup.ANTENNA.equals(headend);
        return new Config(
                strings(json, APPS_ORDER, d.appsOrder),
                strings(json, HIDDEN_APPS, d.hiddenApps),
                map(json, LABELS, d.labels),
                json.optString(LIVE_TV_PACKAGE, d.liveTvPackage),
                clamp(json.optInt(IDLE_SCREENSAVER_MINUTES, d.idleScreensaverMinutes), 0, MAX_IDLE),
                json.optBoolean(BACK_OPENS_SCREENSAVER, d.backOpensScreensaver),
                clamp(json.optInt(GRID_DIM, d.gridDim), 0, MAX_GRID_DIM),
                json.optBoolean(INPUTS_PILL, d.inputsPill),
                map(json, SHELF_CONNECTORS, d.shelfConnectors),
                nonBlank(json.optString(SCREENSAVER_SOURCE, d.screensaverSource), d.screensaverSource),
                strings(json, SCREENSAVER_CATEGORIES, d.screensaverCategories),
                Performance.Preset.of(json.optString(PERFORMANCE, d.performance).trim()).id,
                bool(json, ANIMATIONS, d.animations),
                bool(json, GLASS_EFFECTS, d.glassEffects),
                bool(json, SCREENSAVER_MOTION, d.screensaverMotion),
                json.optBoolean(CHECK_UPDATES, d.checkUpdates),
                capped(strings(json, YOUTUBE_CHANNELS, d.youtubeChannels), MAX_YOUTUBE_CHANNELS),
                capped(strings(json, YOUTUBE_TOPICS, d.youtubeTopics), MAX_YOUTUBE_TOPICS),
                json.optBoolean(YOUTUBE_TRENDING, d.youtubeTrending),
                listenBrainzUser(json.opt(LISTENBRAINZ_USER), d.listenBrainzUser),
                postal, provider ? headend : "", provider ? device : "",
                provider ? Lineup.name(lineup.optString("name", "")) : "");
    }

    /** The Live TV Top Shelf's lineup: the chosen provider, else the antenna's; null without a postal code. */
    Lineup liveTvLineup() {
        if (liveTvPostalCode.isEmpty()) return null;
        if (liveTvHeadend.isEmpty()) return Lineup.antenna(liveTvPostalCode);
        return new Lineup(liveTvPostalCode, liveTvHeadend, liveTvDevice, liveTvLineupName);
    }

    /** A ZIP or postal code as {@link Lineup#postalCode} writes it; "" for none, and anything else keeps {@code d}. */
    static String liveTvPostalCode(Object v, String d) {
        if (!(v instanceof String)) return d;
        if (((String) v).trim().isEmpty()) return "";
        String code = Lineup.postalCode((String) v);
        return code != null ? code : d;
    }

    /**
     * {@code json} with the Live TV postal code {@code raw}, or without one when it is blank or not a postal code. A
     * different code drops the provider, which served the old one.
     */
    static String withLiveTvPostalCode(String json, String raw) {
        JSONObject o = object(json);
        String code = Lineup.postalCode(raw);
        try {
            if (code == null) {
                o.remove(LIVE_TV_POSTAL_CODE);
                o.remove(LIVE_TV_LINEUP);
            } else if (!code.equals(liveTvPostalCode(o.opt(LIVE_TV_POSTAL_CODE), ""))) {
                o.put(LIVE_TV_POSTAL_CODE, code);
                o.remove(LIVE_TV_LINEUP);
            }
            return o.toString(2);
        } catch (Exception e) {
            return json;
        }
    }

    /** {@code json} with the Live TV provider {@code lineup}; the antenna, or null, removes the choice. */
    static String withLiveTvLineup(String json, Lineup lineup) {
        JSONObject o = object(json);
        try {
            if (lineup == null || lineup.isAntenna()) {
                o.remove(LIVE_TV_LINEUP);
            } else {
                o.put(LIVE_TV_LINEUP, new JSONObject().put("headend", lineup.headend).put("device", lineup.device)
                        .put("name", lineup.name));
            }
            return o.toString(2);
        } catch (Exception e) {
            return json;
        }
    }

    /** A username on one line, trimmed and cut to {@link #MAX_LISTENBRAINZ_USER}; not a string keeps {@code d}. */
    static String listenBrainzUser(Object v, String d) {
        if (!(v instanceof String)) return d;
        String t = ((String) v).replaceAll("\\s+", " ").trim();
        return t.length() > MAX_LISTENBRAINZ_USER ? t.substring(0, MAX_LISTENBRAINZ_USER).trim() : t;
    }

    /** {@code json} with the ListenBrainz username {@code user}, or without one when it is blank. */
    static String withListenBrainzUser(String json, String user) {
        JSONObject o = object(json);
        String v = listenBrainzUser(user, "");
        try {
            if (v.isEmpty()) o.remove(LISTENBRAINZ_USER);
            else o.put(LISTENBRAINZ_USER, v);
            return o.toString(2);
        } catch (Exception e) {
            return json;
        }
    }

    private static List<String> capped(List<String> list, int max) {
        return list.size() > max ? new ArrayList<>(list.subList(0, max)) : list;
    }

    /**
     * {@code json} with the YouTube list at {@code key} set to {@code values}. When that takes the channels and
     * topics from none to some, Trending turns off; from some to none, back on. Otherwise it stays as the owner left
     * it.
     */
    static String withYouTubeList(String json, String key, List<String> values) {
        JSONObject o = object(json);
        try {
            boolean before = isEmpty(o, YOUTUBE_CHANNELS) && isEmpty(o, YOUTUBE_TOPICS);
            if (values == null || values.isEmpty()) o.remove(key);
            else o.put(key, new JSONArray(values));
            boolean after = isEmpty(o, YOUTUBE_CHANNELS) && isEmpty(o, YOUTUBE_TOPICS);
            if (before && !after) o.put(YOUTUBE_TRENDING, false);
            else if (!before && after) o.put(YOUTUBE_TRENDING, true);
            return o.toString(2);
        } catch (Exception e) {
            return json;
        }
    }

    private static boolean isEmpty(JSONObject o, String key) {
        return strings(o, key, Collections.emptyList()).isEmpty();
    }

    /** The boolean at {@code key}, or {@code fallback} when it is missing or not a boolean. */
    private static Boolean bool(JSONObject json, String key, Boolean fallback) {
        Object v = json.opt(key);
        return v instanceof Boolean ? (Boolean) v : fallback;
    }

    private static String nonBlank(String s, String fallback) {
        String t = s == null ? "" : s.trim();
        return t.isEmpty() ? fallback : t;
    }

    /** {@code json} with the list at {@code key} set to {@code values}, or removed when there are none. */
    static String withList(String json, String key, List<String> values) {
        JSONObject o = object(json);
        try {
            if (values == null || values.isEmpty()) o.remove(key);
            else o.put(key, new JSONArray(values));
            return o.toString(2);
        } catch (Exception e) {
            return json;
        }
    }

    // ---- writing, for Home Settings -------------------------------------------------------------

    /** {@code json} with {@code key} set to {@code value} and every other key kept; not JSON starts from {}. */
    static String with(String json, String key, Object value) {
        JSONObject o = object(json);
        try {
            o.put(key, value);
            return o.toString(2);
        } catch (Exception e) {
            return json;
        }
    }

    /** {@code json} with the performance preset {@code preset} and the owner's switches over it removed. */
    static String withPerformance(String json, String preset) {
        JSONObject o = object(json);
        try {
            o.put(PERFORMANCE, Performance.Preset.of(preset).id);
            for (String key : PERFORMANCE_SWITCHES) o.remove(key);
            return o.toString(2);
        } catch (Exception e) {
            return json;
        }
    }

    /** {@code json} with {@code pkg} shown as {@code name}, or under its own name again when the name is blank. */
    static String withLabel(String json, String pkg, String name) {
        return withEntry(json, LABELS, pkg, name);
    }

    /**
     * {@code json} with {@code pkg}'s Top Shelf from connector {@code id}, or its picture when the id is blank. A file
     * without the key starts from the default choices, and the key stays even when empty, so the picture chosen for
     * an app with a default connector sticks.
     */
    static String withShelfConnector(String json, String pkg, String id) {
        JSONObject o = object(json);
        try {
            JSONObject entries = o.optJSONObject(SHELF_CONNECTORS);
            if (entries == null) entries = new JSONObject(defaults().shelfConnectors);
            String v = id == null ? "" : id.trim();
            if (v.isEmpty()) entries.remove(pkg);
            else entries.put(pkg, v);
            o.put(SHELF_CONNECTORS, entries);
            return o.toString(2);
        } catch (Exception e) {
            return json;
        }
    }

    /** {@code json} with {@code pkg} set to {@code value} in the object at {@code key}; blank removes it. */
    private static String withEntry(String json, String key, String pkg, String value) {
        JSONObject o = object(json);
        try {
            JSONObject entries = o.optJSONObject(key);
            if (entries == null) entries = new JSONObject();
            String v = value == null ? "" : value.trim();
            if (v.isEmpty()) entries.remove(pkg);
            else entries.put(pkg, v);
            if (entries.length() == 0) o.remove(key);
            else o.put(key, entries);
            return o.toString(2);
        } catch (Exception e) {
            return json;
        }
    }

    private static JSONObject object(String json) {
        try {
            return new JSONObject(json == null || json.trim().isEmpty() ? "{}" : json);
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    /** The text of config.json, or "" when there is none or {@link #load} would ignore it. Off the main thread. */
    static String read(Context ctx) {
        File dir = dir(ctx);
        File file = dir == null ? null : new File(dir, FILE_NAME);
        if (file == null || !file.isFile() || file.length() > MAX_BYTES) return "";
        try {
            return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
        } catch (IOException e) {
            Log.w(TAG, "cannot read config.json: " + e);
            return "";
        }
    }

    /** Replaces config.json atomically. False (and a log line) when it is too large or the write failed. */
    static boolean save(Context ctx, String json) {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        File dir = dir(ctx);
        if (dir == null || bytes.length > MAX_BYTES) return false;
        AtomicFile af = new AtomicFile(new File(dir, FILE_NAME));
        FileOutputStream out = null;
        try {
            out = af.startWrite();
            out.write(bytes);
            af.finishWrite(out);
            return true;
        } catch (IOException e) {
            Log.w(TAG, "cannot write config.json: " + e);
            if (out != null) af.failWrite(out);
            return false;
        }
    }

    /** Removes config.json, which puts every setting back to its default. */
    static void delete(Context ctx) {
        File dir = dir(ctx);
        if (dir != null) new AtomicFile(new File(dir, FILE_NAME)).delete();
    }

    private static List<String> strings(JSONObject json, String key, List<String> fallback) {
        JSONArray a = json.optJSONArray(key);
        if (a == null) return new ArrayList<>(fallback);
        List<String> out = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            String s = a.optString(i, "").trim();
            if (!s.isEmpty() && !out.contains(s)) out.add(s);
        }
        return out;
    }

    private static Map<String, String> map(JSONObject json, String key, Map<String, String> fallback) {
        JSONObject o = json.optJSONObject(key);
        if (o == null) return new HashMap<>(fallback);
        Map<String, String> out = new HashMap<>();
        for (Iterator<String> it = o.keys(); it.hasNext(); ) {
            String k = it.next();
            String v = o.optString(k, "").trim();
            if (!v.isEmpty()) out.put(k, v);
        }
        return out;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}

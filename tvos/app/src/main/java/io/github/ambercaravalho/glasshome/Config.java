package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.util.AtomicFile;
import android.util.Log;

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
 * Home's settings: the defaults below, overlaid by {@code config.json} in the app's external files folder
 * ({@code /sdcard/Android/data/io.github.ambercaravalho.glasshome/files/}), which {@code tools/theme.sh} pushes along with the
 * wallpapers and Home Settings edits a key at a time. Every key is optional; a missing or badly typed one keeps its
 * default.
 */
final class Config {
    private static final String TAG = "Home.Config";
    static final String FILE_NAME = "config.json";
    static final String APPS_ORDER = "apps_order", HIDDEN_APPS = "hidden_apps", LABELS = "labels",
            LIVE_TV_PACKAGE = "live_tv_package", SHELF_ROTATION_MINUTES = "shelf_rotation_minutes",
            IDLE_SCREENSAVER_MINUTES = "idle_screensaver_minutes", BACK_OPENS_SCREENSAVER = "back_opens_screensaver",
            GRID_DIM = "grid_dim", INPUTS_PILL = "inputs_pill", SHELF_CONNECTORS = "shelf_connectors";
    /** Every key {@link #parse} reads. */
    static final List<String> KEYS = Collections.unmodifiableList(Arrays.asList(APPS_ORDER, HIDDEN_APPS, LABELS,
            LIVE_TV_PACKAGE, SHELF_ROTATION_MINUTES, IDLE_SCREENSAVER_MINUTES, BACK_OPENS_SCREENSAVER, GRID_DIM,
            INPUTS_PILL, SHELF_CONNECTORS));
    static final int MAX_SHELF_ROTATION = 24 * 60, MAX_IDLE = 120, MAX_GRID_DIM = 90;
    private static final long MAX_BYTES = 64 * 1024;

    /** Packages first in this order (the top row); the rest follow alphabetically. */
    final List<String> appsOrder;
    final List<String> hiddenApps;
    /** Package to the name shown instead of the app's own. */
    final Map<String, String> labels;
    /** The TV's Live TV app: the Inputs menu's last row, and the app HDMI and the tuner open through. */
    final String liveTvPackage;
    /** How often the fallback Top Shelf photo changes; 0 keeps one photo. */
    final int shelfRotationMinutes;
    /** Idle time on Home before the screensaver; 0 is off. */
    final int idleScreensaverMinutes;
    final boolean backOpensScreensaver;
    /** Percent of black over the blurred backdrop behind the lower rows. */
    final int gridDim;
    /** The Inputs button in the status pill beside the time. Apple has none; Control Center has Inputs too. */
    final boolean inputsPill;
    /** Package to the id of the connector whose content its Top Shelf shows; an app not listed shows its picture. */
    final Map<String, String> shelfConnectors;

    private Config(List<String> appsOrder, List<String> hiddenApps, Map<String, String> labels, String liveTvPackage,
                   int shelfRotationMinutes, int idleScreensaverMinutes, boolean backOpensScreensaver, int gridDim,
                   boolean inputsPill, Map<String, String> shelfConnectors) {
        this.appsOrder = Collections.unmodifiableList(appsOrder);
        this.hiddenApps = Collections.unmodifiableList(hiddenApps);
        this.labels = Collections.unmodifiableMap(labels);
        this.liveTvPackage = liveTvPackage;
        this.shelfRotationMinutes = shelfRotationMinutes;
        this.idleScreensaverMinutes = idleScreensaverMinutes;
        this.backOpensScreensaver = backOpensScreensaver;
        this.gridDim = gridDim;
        this.inputsPill = inputsPill;
        this.shelfConnectors = Collections.unmodifiableMap(shelfConnectors);
    }

    /** The defaults: this TV's apps (Hisense hengshan, Google TV 12). */
    static Config defaults() {
        return new Config(
                new ArrayList<>(Arrays.asList("io.gh.reisxd.tizentube.cobalt", "app.stremioorigin.tv",
                        "com.spotify.tv.android", "com.vt.tv.tvcenter")),
                new ArrayList<>(Arrays.asList("com.vt.tv.ai_sense", "com.vt.tv.singlelisten")),
                new HashMap<>(), "com.vt.tv.tvcenter", 15, 3, true, 45, true, new HashMap<>());
    }

    static File dir(Context ctx) {
        return ctx.getExternalFilesDir(null);
    }

    static File wallpapers(Context ctx) {
        File dir = dir(ctx);
        return dir == null ? null : new File(dir, ThemeFiles.WALLPAPERS);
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
        return new Config(
                strings(json, APPS_ORDER, d.appsOrder),
                strings(json, HIDDEN_APPS, d.hiddenApps),
                map(json, LABELS, d.labels),
                json.optString(LIVE_TV_PACKAGE, d.liveTvPackage),
                clamp(json.optInt(SHELF_ROTATION_MINUTES, d.shelfRotationMinutes), 0, MAX_SHELF_ROTATION),
                clamp(json.optInt(IDLE_SCREENSAVER_MINUTES, d.idleScreensaverMinutes), 0, MAX_IDLE),
                json.optBoolean(BACK_OPENS_SCREENSAVER, d.backOpensScreensaver),
                clamp(json.optInt(GRID_DIM, d.gridDim), 0, MAX_GRID_DIM),
                json.optBoolean(INPUTS_PILL, d.inputsPill),
                map(json, SHELF_CONNECTORS, d.shelfConnectors));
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

    /** {@code json} with {@code pkg} shown as {@code name}, or under its own name again when the name is blank. */
    static String withLabel(String json, String pkg, String name) {
        return withEntry(json, LABELS, pkg, name);
    }

    /** {@code json} with {@code pkg}'s Top Shelf from connector {@code id}, or its picture when the id is blank. */
    static String withShelfConnector(String json, String pkg, String id) {
        return withEntry(json, SHELF_CONNECTORS, pkg, id);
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

package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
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
 * wallpapers. Every key is optional; a missing or badly typed one keeps its default.
 */
final class Config {
    private static final String TAG = "Home.Config";
    static final String FILE_NAME = "config.json";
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

    private Config(List<String> appsOrder, List<String> hiddenApps, Map<String, String> labels, String liveTvPackage,
                   int shelfRotationMinutes, int idleScreensaverMinutes, boolean backOpensScreensaver, int gridDim,
                   boolean inputsPill) {
        this.appsOrder = Collections.unmodifiableList(appsOrder);
        this.hiddenApps = Collections.unmodifiableList(hiddenApps);
        this.labels = Collections.unmodifiableMap(labels);
        this.liveTvPackage = liveTvPackage;
        this.shelfRotationMinutes = shelfRotationMinutes;
        this.idleScreensaverMinutes = idleScreensaverMinutes;
        this.backOpensScreensaver = backOpensScreensaver;
        this.gridDim = gridDim;
        this.inputsPill = inputsPill;
    }

    /** The defaults: this TV's apps (Hisense hengshan, Google TV 12). */
    static Config defaults() {
        return new Config(
                new ArrayList<>(Arrays.asList("io.gh.reisxd.tizentube.cobalt", "app.stremioorigin.tv",
                        "com.spotify.tv.android", "com.vt.tv.tvcenter")),
                new ArrayList<>(Arrays.asList("com.vt.tv.ai_sense", "com.vt.tv.singlelisten")),
                new HashMap<>(), "com.vt.tv.tvcenter", 15, 3, true, 45, true);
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
                strings(json, "apps_order", d.appsOrder),
                strings(json, "hidden_apps", d.hiddenApps),
                map(json, "labels", d.labels),
                json.optString("live_tv_package", d.liveTvPackage),
                clamp(json.optInt("shelf_rotation_minutes", d.shelfRotationMinutes), 0, 24 * 60),
                clamp(json.optInt("idle_screensaver_minutes", d.idleScreensaverMinutes), 0, 120),
                json.optBoolean("back_opens_screensaver", d.backOpensScreensaver),
                clamp(json.optInt("grid_dim", d.gridDim), 0, 90),
                json.optBoolean("inputs_pill", d.inputsPill));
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

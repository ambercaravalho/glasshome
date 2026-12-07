package io.github.ambercaravalho.glasshome.connectors.play;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Reads Google Play's store pages, plain Java for the tests. A page carries its rows as JSON in
 * {@code AF_initDataCallback} calls. This takes every row it finds in them, wherever it is nested, so only a change to
 * the rows and apps themselves breaks it. A row is an array whose 22nd entry is {@code [apps, [title]]}; an app is
 * an array of package, icon, screenshots, name, rating and category, with its feature graphic at 22.
 */
final class PlayParser {
    static final Pattern PACKAGE = Pattern.compile("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z0-9_]+)+");
    private static final String CALL = "AF_initDataCallback(", DATA = "data:", END = ", sideChannel:";
    private static final int ROW = 21, PKG = 0, ICON = 1, SHOTS = 2, NAME = 3, RATING = 4, CATEGORY = 5,
            FEATURE = 22, MAX_DEPTH = 40, MAX_PACKAGE = 150, MIN_BACKDROP_W = 1280;
    private static final float MIN_WIDE = 1.6f, MAX_WIDE = 1.9f;

    /** One app, as far as a card needs it. */
    static final class App {
        final String pkg, name, category;
        /** Out of 5, or NaN when Play shows none. */
        final double rating;
        /** URLs without a size; null when the app has none. */
        final String icon, feature, screenshot;

        App(String pkg, String name, String category, double rating, String icon, String feature,
            String screenshot) {
            this.pkg = pkg;
            this.name = name;
            this.category = category;
            this.rating = rating;
            this.icon = icon;
            this.feature = feature;
            this.screenshot = screenshot;
        }
    }

    /** A row of apps under its title, as the store shows it. */
    static final class Row {
        final String title;
        final List<App> apps;

        Row(String title, List<App> apps) {
            this.title = title;
            this.apps = Collections.unmodifiableList(apps);
        }
    }

    private PlayParser() {
    }

    /** Every row on {@code page}, in the order the page has them. Empty when there are none. */
    static List<Row> rows(String page) {
        List<Row> out = new ArrayList<>();
        if (page == null) return out;
        Set<String> seen = new HashSet<>();
        for (int at = page.indexOf(CALL); at >= 0; at = page.indexOf(CALL, at + CALL.length())) {
            int data = page.indexOf(DATA, at);
            if (data < 0) break;
            int end = page.indexOf(END, data);
            if (end < 0) break;
            JSONArray blob;
            try {
                blob = new JSONArray(page.substring(data + DATA.length(), end).trim());
            } catch (JSONException e) {
                continue;
            }
            walk(blob, 0, out, seen);
        }
        return out;
    }

    private static void walk(JSONArray a, int depth, List<Row> out, Set<String> seen) {
        if (depth > MAX_DEPTH) return;
        Row row = row(a);
        if (row != null) {
            if (!row.apps.isEmpty() && seen.add(row.title)) out.add(row);
            return;
        }
        for (int i = 0; i < a.length(); i++) {
            JSONArray child = a.optJSONArray(i);
            if (child != null) walk(child, depth + 1, out, seen);
        }
    }

    /** {@code a} as a row, or null when it isn't one. */
    private static Row row(JSONArray a) {
        JSONArray r = a.length() > ROW ? a.optJSONArray(ROW) : null;
        if (r == null) return null;
        JSONArray items = r.optJSONArray(0), heading = r.optJSONArray(1);
        String title = clean(string(heading, 0));
        if (items == null || title == null) return null;
        List<App> apps = new ArrayList<>();
        Set<String> pkgs = new HashSet<>();
        for (int i = 0; i < items.length(); i++) {
            App app = app(items.optJSONArray(i));
            if (app != null && pkgs.add(app.pkg)) apps.add(app);
        }
        return apps.isEmpty() && items.length() > 0 ? null : new Row(title, apps);
    }

    /** {@code a} as an app, or null when it has no package or name. */
    static App app(JSONArray a) {
        if (a == null) return null;
        JSONArray id = a.optJSONArray(PKG);
        String pkg = string(id, 0);
        if (pkg == null || pkg.length() > MAX_PACKAGE || !PACKAGE.matcher(pkg).matches()) return null;
        String name = clean(string(a, NAME));
        if (name == null) return null;
        JSONArray rating = a.optJSONArray(RATING);
        double stars = rating == null ? Double.NaN : rating.optDouble(1, Double.NaN);
        if (stars < 0 || stars > 5) stars = Double.NaN;
        return new App(pkg, name, clean(string(a, CATEGORY)), stars, image(a.optJSONArray(ICON)),
                image(a.optJSONArray(FEATURE)), screenshot(a.optJSONArray(SHOTS)));
    }

    /** The first screenshot about as wide as a TV screen and at least 1280 pixels wide, or null. */
    private static String screenshot(JSONArray shots) {
        if (shots == null) return null;
        for (int i = 0; i < shots.length(); i++) {
            JSONArray s = shots.optJSONArray(i);
            int[] size = size(s);
            if (size == null || size[0] < MIN_BACKDROP_W) continue;
            float aspect = size[0] / (float) size[1];
            if (aspect >= MIN_WIDE && aspect <= MAX_WIDE) {
                String url = image(s);
                if (url != null) return url;
            }
        }
        return null;
    }

    /** An image's width and height; Play lists them height first. Null when it doesn't say. */
    static int[] size(JSONArray image) {
        JSONArray s = image == null ? null : image.optJSONArray(2);
        if (s == null) return null;
        int h = s.optInt(0, 0), w = s.optInt(1, 0);
        return w > 0 && h > 0 ? new int[] {w, h} : null;
    }

    /** An image's https URL without a size, or null. */
    static String image(JSONArray image) {
        JSONArray at = image == null ? null : image.optJSONArray(3);
        String url = string(at, 2);
        if (url == null || !url.startsWith("https://")) return null;
        int slash = url.lastIndexOf('/'), eq = url.indexOf('=', slash);
        return eq > 0 ? url.substring(0, eq) : url;
    }

    /** The string at {@code i} in {@code a}, or null when there is none: org.json reads a JSON null as "null". */
    private static String string(JSONArray a, int i) {
        Object o = a == null ? null : a.opt(i);
        return o instanceof String ? (String) o : null;
    }

    /** {@code s} on one line and trimmed, or null when nothing is left. */
    private static String clean(String s) {
        if (s == null) return null;
        String t = s.replaceAll("\\s+", " ").trim();
        return t.isEmpty() ? null : t;
    }

    /** "Entertainment · 4.5 ★", or just the category or the rating when the other is missing. */
    static String subtitle(App app) {
        String stars = Double.isNaN(app.rating) || app.rating <= 0 ? null
                : String.format(Locale.US, "%.1f \u2605", app.rating);
        if (app.category == null) return stars;
        return stars == null ? app.category : app.category + " \u00b7 " + stars;
    }
}

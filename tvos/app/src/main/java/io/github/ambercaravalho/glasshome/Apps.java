package io.github.ambercaravalho.glasshome;

import android.app.SearchManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.media.tv.TvContract;
import android.net.Uri;
import android.provider.MediaStore;
import android.util.DisplayMetrics;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The TV's leanback apps as Home shows them: hidden ones left out, sorted by the saved order then config. */
final class Apps {
    static final String PREFS = "home";
    private static final String KEY_HIDDEN = "hidden_apps";

    static final class App {
        final String pkg;
        final ComponentName component;
        final String key;
        final String label;
        /** The app's banner, drawn edge to edge on the card; null when it has none (the icon is drawn instead). */
        final Drawable banner;
        final Drawable icon;

        App(ComponentName component, String label, Drawable banner, Drawable icon) {
            this.pkg = component.getPackageName();
            this.component = component;
            this.key = component.flattenToShortString();
            this.label = label;
            this.banner = banner;
            this.icon = icon;
        }
    }

    private Apps() {
    }

    /** Every launchable app, hidden ones included when {@code withHidden}. Runs off the main thread. */
    static List<App> load(Context ctx, Config cfg, boolean withHidden) {
        PackageManager pm = ctx.getPackageManager();
        Set<String> hidden = hidden(ctx, cfg);
        List<ResolveInfo> found = pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0);
        Map<String, Integer> ranks = Order.ranks(Order.load(Order.file(ctx)), cfg.appsOrder);
        Set<String> seen = new HashSet<>();
        List<App> apps = new ArrayList<>();
        for (ResolveInfo ri : found) {
            if (ri.activityInfo == null || !ri.activityInfo.exported) continue;
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(ctx.getPackageName()) || !seen.add(pkg)) continue;
            if (!withHidden && hidden.contains(pkg)) continue;
            String label = cfg.labels.containsKey(pkg) ? cfg.labels.get(pkg) : String.valueOf(ri.loadLabel(pm));
            Drawable banner = loadBanner(ctx, pm, ri);
            Drawable icon = banner == null ? ri.loadIcon(pm) : null;
            apps.add(new App(new ComponentName(pkg, ri.activityInfo.name), label.trim(), banner, icon));
        }
        Collections.sort(apps, (a, b) -> {
            int saved = Order.compare(ranks, a.key, b.key);
            if (saved != 0) return saved;
            int fa = cfg.appsOrder.indexOf(a.pkg), fb = cfg.appsOrder.indexOf(b.pkg);
            if (fa >= 0 || fb >= 0) {
                if (fa < 0) return 1;
                if (fb < 0) return -1;
                return Integer.compare(fa, fb);
            }
            return a.label.compareToIgnoreCase(b.label);
        });
        return apps;
    }

    /** Every launchable app's package and its own name (not a config.json label), by name. Off the main thread. */
    static Map<String, String> names(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        List<ResolveInfo> found = pm.queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0);
        List<String[]> rows = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (ResolveInfo ri : found) {
            if (ri.activityInfo == null || !ri.activityInfo.exported) continue;
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(ctx.getPackageName()) || !seen.add(pkg)) continue;
            rows.add(new String[] {pkg, String.valueOf(ri.loadLabel(pm)).trim()});
        }
        Collections.sort(rows, (a, b) -> a[1].compareToIgnoreCase(b[1]));
        Map<String, String> out = new LinkedHashMap<>();
        for (String[] r : rows) out.put(r[0], r[1]);
        return out;
    }

    /** Hidden by config.json, plus those hidden from the app menu; one unhidden from the menu is a "-pkg" entry. */
    static Set<String> hidden(Context ctx, Config cfg) {
        Set<String> out = new HashSet<>(cfg.hiddenApps);
        for (String s : prefs(ctx).getStringSet(KEY_HIDDEN, Collections.emptySet())) {
            if (s.startsWith("-")) out.remove(s.substring(1));
            else out.add(s);
        }
        return out;
    }

    static void setHidden(Context ctx, String pkg, boolean hide) {
        Set<String> set = new HashSet<>(prefs(ctx).getStringSet(KEY_HIDDEN, Collections.emptySet()));
        set.remove(pkg);
        set.remove("-" + pkg);
        set.add(hide ? pkg : "-" + pkg);
        prefs(ctx).edit().putStringSet(KEY_HIDDEN, set).apply();
    }

    /** Forgets every Hide and Show from the app menu, leaving config.json's hidden_apps. */
    static void clearHidden(Context ctx) {
        prefs(ctx).edit().remove(KEY_HIDDEN).apply();
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Opens the app with the same leanback intent as the stock launcher, so a running app resumes. */
    static boolean launch(Context ctx, App app) {
        Intent i = new Intent(Intent.ACTION_MAIN)
                .setComponent(app.component)
                .addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            ctx.startActivity(i);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    /**
     * Opens a Top Shelf card in {@code app} and nowhere else: asks it to play the card's song or album, else opens
     * its action or link, else the app itself, so a card can only ever open the app it belongs to. An app that
     * declares no link it opens (TizenTube, say) gets the link at its own launch activity, which may still read it.
     */
    static boolean open(Context ctx, App app, ShelfItem item) {
        if (item.play != null && start(ctx, play(item.play).setPackage(app.pkg)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))) {
            return true;
        }
        String action = item.action, link = item.link;
        if (action != null && start(ctx, new Intent(action).setPackage(app.pkg)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))) {
            return true;
        }
        if (link != null) {
            Uri uri = Uri.parse(link);
            String type = ShelfContent.isTvChannel(link) ? TvContract.Channels.CONTENT_ITEM_TYPE : null;
            Intent i = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, type)
                    .setPackage(app.pkg)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (start(ctx, i)) return true;
            Intent direct = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, type)
                    .setComponent(app.component)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (start(ctx, direct)) return true;
        }
        return launch(ctx, app);
    }

    /** The voice-search intent that asks a music app to find and play {@code p}. */
    private static Intent play(ShelfItem.Play p) {
        boolean album = p.kind == ShelfItem.Play.Kind.ALBUM;
        Intent i = new Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH)
                .putExtra(SearchManager.QUERY, p.query())
                .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, album ? MediaStore.Audio.Albums.ENTRY_CONTENT_TYPE
                        : MediaStore.Audio.Media.ENTRY_CONTENT_TYPE);
        if (!album) i.putExtra(MediaStore.EXTRA_MEDIA_TITLE, p.title);
        if (p.artist != null) i.putExtra(MediaStore.EXTRA_MEDIA_ARTIST, p.artist);
        String albumName = album ? p.title : p.album;
        if (albumName != null) i.putExtra(MediaStore.EXTRA_MEDIA_ALBUM, albumName);
        return i;
    }

    private static boolean start(Context ctx, Intent i) {
        try {
            ctx.startActivity(i);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    private static Drawable loadBanner(Context ctx, PackageManager pm, ResolveInfo ri) {
        int id = ri.activityInfo.banner;
        if (id == 0) id = ri.activityInfo.applicationInfo.banner;
        Drawable banner = null;
        if (id != 0) {
            try {
                Resources resources = pm.getResourcesForApplication(ri.activityInfo.applicationInfo);
                // At least xhdpi detail, so the 1.2x focus zoom stays sharp.
                int density = Math.max(DisplayMetrics.DENSITY_XHIGH, ctx.getResources().getDisplayMetrics().densityDpi);
                banner = resources.getDrawableForDensity(id, density, null);
            } catch (PackageManager.NameNotFoundException | Resources.NotFoundException ignored) {
            }
        }
        if (banner == null) banner = ri.activityInfo.loadBanner(pm);
        return banner != null && isBannerShaped(banner.getIntrinsicWidth(), banner.getIntrinsicHeight()) ? banner : null;
    }

    /** A small square image declared as a banner would be a blur cropped over a wide card: it counts as none. */
    static boolean isBannerShaped(int width, int height) {
        return width <= 0 || height <= 0 || width >= height * 1.4f;
    }
}

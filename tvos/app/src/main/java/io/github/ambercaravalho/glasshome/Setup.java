package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import io.github.ambercaravalho.glasshome.connectors.livetv.LiveTvConnector;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * The first-run setup: a page for each part of Home worth choosing on a new TV, each ending in Continue to the next
 * one that applies here. Its rows are Home Settings' own, or links to its pages, so they write, ask and sign in as
 * those do. Plain Java like {@link HomeSettings}, but for {@link #due} and {@link #markDone}, which keep whether it
 * has run.
 */
final class Setup {
    static final String WELCOME = "setup", SHELF = "setup:shelf", LIVE_TV = "setup:livetv", ACCESS = "setup:access",
            SCREENSAVER = "setup:screensaver", PERFORMANCE = "setup:performance", UPDATES = "setup:updates",
            DONE = "setup:done";
    /** Every step in order; {@link #steps} leaves out the ones that don't apply. */
    static final List<String> ORDER = Collections.unmodifiableList(Arrays.asList(WELCOME, SHELF, LIVE_TV, ACCESS,
            SCREENSAVER, PERFORMANCE, UPDATES, DONE));
    private static final String PREFS = "setup", KEY_DONE = "done";

    private final HomeSettings.State s;
    private final HomeSettings.Strings str;
    private final HomeSettings.Host host;
    private final HomeSettings rows;

    Setup(HomeSettings.State s, HomeSettings.Strings str, HomeSettings.Host host, HomeSettings rows) {
        this.s = s;
        this.str = str;
        this.host = host;
        this.rows = rows;
    }

    static boolean isSetup(String id) {
        return id.equals(WELCOME) || id.startsWith(WELCOME + ":");
    }

    /** The steps that apply: Top Shelf with an app it serves, Live TV with a Live TV app, and missing permissions. */
    static List<String> steps(HomeSettings.State s) {
        List<String> out = new ArrayList<>();
        for (String id : ORDER) {
            if (id.equals(SHELF) && shelfApps(s).isEmpty()) continue;
            if (id.equals(LIVE_TV) && liveTvApps(s.names.keySet()).isEmpty()) continue;
            if (id.equals(ACCESS) && !locationMissing(s) && !installsMissing(s) && !nowPlayingMissing(s)) continue;
            out.add(id);
        }
        return out;
    }

    /** The step after {@code id} that applies, or null after the last. */
    static String next(HomeSettings.State s, String id) {
        int at = ORDER.indexOf(id);
        for (String step : steps(s)) if (ORDER.indexOf(step) > at) return step;
        return null;
    }

    /** The shown apps a Top Shelf connector serves, but the Live TV apps, which have their own step; by name. */
    static List<String> shelfApps(HomeSettings.State s) {
        List<String> out = new ArrayList<>();
        for (String pkg : s.names.keySet()) {
            if (s.hidden.contains(pkg) || LiveTvConnector.PACKAGES.contains(pkg)) continue;
            if (!Connectors.serving(Connectors.ALL, pkg).isEmpty()) out.add(pkg);
        }
        Collections.sort(out, (a, b) -> s.label(a).compareToIgnoreCase(s.label(b)));
        return out;
    }

    /** The Live TV apps among {@code installed}, in the order the Live TV Top Shelf lists them. */
    static List<String> liveTvApps(Set<String> installed) {
        List<String> out = new ArrayList<>();
        for (String pkg : LiveTvConnector.PACKAGES) if (installed.contains(pkg)) out.add(pkg);
        return out;
    }

    /** {@code current} when it is installed, else the first Live TV app installed, else {@code current} still. */
    static String liveTvApp(Set<String> installed, String current) {
        if (!current.isEmpty() && installed.contains(current)) return current;
        List<String> found = liveTvApps(installed);
        return found.isEmpty() ? current : found.get(0);
    }

    static boolean locationMissing(HomeSettings.State s) {
        return s.location != HomeSettings.LiveTvState.Access.ALLOWED;
    }

    static boolean nowPlayingMissing(HomeSettings.State s) {
        return s.nowPlaying != HomeSettings.LiveTvState.Access.ALLOWED;
    }

    /** Installs aren't allowed yet, and the TV has the switch for them. */
    static boolean installsMissing(HomeSettings.State s) {
        return !s.update.canInstall && s.update.canAllow;
    }

    SettingsPage page(String id) {
        switch (id) {
            case WELCOME: return welcome();
            case SHELF: return shelf();
            case LIVE_TV: return liveTv();
            case ACCESS: return access();
            case SCREENSAVER: return screensaver();
            case PERFORMANCE: return performance();
            case UPDATES: return updates();
            case DONE: return done();
            default: return null;
        }
    }

    private SettingsPage welcome() {
        List<SettingsItem> items = new ArrayList<>();
        items.add(SettingsItem.link(str.get(R.string.st_set_up), null, next(s, WELCOME), null));
        items.add(SettingsItem.action(str.get(R.string.st_not_now), str.get(R.string.st_not_now_about),
                host::finishSetup));
        return new SettingsPage(WELCOME, str.get(R.string.st_welcome), R.drawable.ic_home_settings,
                str.get(R.string.st_welcome_about), items);
    }

    /** A switch for each app's Top Shelf, then the accounts and options of the connectors switched on. */
    private SettingsPage shelf() {
        List<SettingsItem> items = new ArrayList<>();
        List<ShelfConnector> on = new ArrayList<>();
        for (String pkg : shelfApps(s)) {
            ShelfConnector c = shelfToggle(pkg, s.label(pkg), items);
            if (c != null && !on.contains(c)) on.add(c);
        }
        for (ShelfConnector c : on) rows.connectorRows(c, items);
        return step(SHELF, R.string.hs_top_shelf, R.drawable.ic_apps, R.string.st_shelf_about, items);
    }

    /**
     * A switch for {@code pkg}'s Top Shelf: on, its connector's content; off, its picture. Returns the connector
     * that is on, or null.
     */
    private ShelfConnector shelfToggle(String pkg, String title, List<SettingsItem> items) {
        ShelfConnector current = Connectors.forPackage(s.cfg, pkg);
        ShelfConnector offered = current != null ? current : Connectors.serving(Connectors.ALL, pkg).get(0);
        items.add(SettingsItem.toggle(Config.SHELF_CONNECTORS, title, rows.onOff(current != null),
                str.get(R.string.st_shelf_app_about, offered.label(), s.label(pkg)),
                () -> host.setShelfConnector(pkg, current != null ? null : offered.id())));
        return current;
    }

    /** The app Live TV and the inputs open in, its Top Shelf, and once that's on, its channels and listings. */
    private SettingsPage liveTv() {
        List<SettingsItem> items = new ArrayList<>();
        items.add(rows.liveTvAppRow());
        String pkg = s.cfg.liveTvPackage;
        if (LiveTvConnector.PACKAGES.contains(pkg) && s.names.containsKey(pkg)
                && shelfToggle(pkg, str.get(R.string.hs_top_shelf), items) != null) {
            rows.liveTvRows(items);
        }
        return step(LIVE_TV, R.string.live_tv, R.drawable.ic_livetv, R.string.st_live_tv_about, items);
    }

    /** What glasshome may not do yet: see what's playing, see the Wi-Fi name, install its updates. */
    private SettingsPage access() {
        List<SettingsItem> items = new ArrayList<>();
        String notAllowed = str.get(R.string.hs_lt_not_allowed);
        if (nowPlayingMissing(s)) items.add(rows.nowPlayingRow());
        if (locationMissing(s)) {
            items.add(SettingsItem.action(str.get(R.string.st_location), notAllowed,
                    str.get(s.location == HomeSettings.LiveTvState.Access.BLOCKED ? R.string.st_location_blocked
                            : R.string.st_location_about), host::requestLocation));
        }
        if (installsMissing(s)) {
            items.add(SettingsItem.action(str.get(R.string.st_installs), notAllowed, str.get(R.string.st_installs_about),
                    host::allowInstalls));
        }
        return step(ACCESS, R.string.st_access, R.drawable.ic_privacy, R.string.st_access_about, items);
    }

    private SettingsPage screensaver() {
        List<SettingsItem> items = new ArrayList<>();
        rows.screensaverRows(items);
        return step(SCREENSAVER, R.string.screensaver, R.drawable.ic_screensaver, R.string.st_screensaver_about, items);
    }

    private SettingsPage performance() {
        List<SettingsItem> items = new ArrayList<>();
        items.add(rows.presetRow());
        return step(PERFORMANCE, R.string.hs_performance, R.drawable.ic_performance, R.string.st_performance_about,
                items);
    }

    private SettingsPage updates() {
        List<SettingsItem> items = new ArrayList<>();
        items.add(rows.toggle(Config.CHECK_UPDATES, R.string.su_automatic, s.cfg.checkUpdates,
                R.string.su_automatic_about));
        return step(UPDATES, R.string.su_title, R.drawable.ic_about, R.string.st_updates_about, items);
    }

    private SettingsPage done() {
        List<SettingsItem> items = new ArrayList<>();
        items.add(SettingsItem.action(str.get(R.string.st_finish), null, host::finishSetup));
        return new SettingsPage(DONE, str.get(R.string.st_done), R.drawable.ic_check, str.get(R.string.st_done_about),
                items);
    }

    /** A step's page: its rows, then Continue to the next step. */
    private SettingsPage step(String id, int title, int icon, int about, List<SettingsItem> items) {
        items.add(SettingsItem.link(str.get(R.string.st_continue), null, next(s, id), null));
        return new SettingsPage(id, str.get(title), icon, str.get(about), items);
    }

    // ---- whether it has run ---------------------------------------------------------------------

    /**
     * Whether Home should open the setup: not once it has finished, nor on a glasshome updated from one older than
     * the setup, whose owner has set it up already. Off the main thread.
     */
    static boolean due(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (p.getBoolean(KEY_DONE, false)) return false;
        try {
            PackageInfo info = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            if (info.firstInstallTime == info.lastUpdateTime) return true;
        } catch (PackageManager.NameNotFoundException ignored) {
            // Treated as an update: better no setup than one every time.
        }
        markDone(ctx);
        return false;
    }

    static void markDone(Context ctx) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_DONE, true).apply();
    }
}

package io.github.ambercaravalho.glasshome;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The Home Settings pages, built afresh from the settings each time one is shown. Every config.json key but the
 * app order (Edit Home Screen) and hidden_apps (Show on Home) has a row here, shelf_connectors on each app's page;
 * pictures stay with theme.sh. Plain
 * Java: the activity supplies the strings and does the writing through {@link Host}.
 */
final class HomeSettings {
    /** Writes the settings, one change after another; Home reads them back on the same thread. */
    static final ExecutorService IO = Executors.newSingleThreadExecutor();

    static final String ROOT = "root", HOME_SCREEN = "home_screen", SCREENSAVER = "screensaver", INPUTS = "inputs",
            APPS = "apps", RESET = "reset";
    static final String APP = "app:", NAME = "name:", CHOICE = "choice:", SHELF = "shelf:";

    static final int[] GRID_DIMS = {0, 15, 30, 45, 60, 75, 90};
    static final int[] SHELF_ROTATIONS = {0, 5, 15, 30, 60, 1440};
    static final int[] IDLE_TIMES = {0, 1, 3, 5, 10, 15, 30, 60};

    /** The text the pages show, from the app's resources. */
    interface Strings {
        String get(int res, Object... args);

        String plural(int res, int count);
    }

    /** What the rows do. */
    interface Host {
        void set(String key, Object value);

        void setLabel(String pkg, String name);

        void setHidden(String pkg, boolean hidden);

        /** {@code pkg}'s Top Shelf from connector {@code id}, or its picture when {@code id} is null. */
        void setShelfConnector(String pkg, String id);

        void resetAll();

        void startScreensaver();

        void back();
    }

    /** The settings and the TV's apps, as the pages show them. */
    static final class State {
        final Config cfg;
        /** Each leanback app's package and its own name, by name. */
        final Map<String, String> names;
        final Set<String> hidden;

        State(Config cfg, Map<String, String> names, Set<String> hidden) {
            this.cfg = cfg;
            this.names = names;
            this.hidden = hidden;
        }

        /** The name Home shows for {@code pkg}: its label, else its own name, else the package. */
        String label(String pkg) {
            String l = cfg.labels.get(pkg);
            if (l != null) return l;
            String n = names.get(pkg);
            return n != null ? n : pkg;
        }
    }

    private final State s;
    private final Strings str;
    private final Host host;

    HomeSettings(State s, Strings str, Host host) {
        this.s = s;
        this.str = str;
        this.host = host;
    }

    /** The page {@code id}, or null when it names no page (an app since removed, say). */
    SettingsPage page(String id) {
        switch (id) {
            case ROOT: return root();
            case HOME_SCREEN: return homeScreen();
            case SCREENSAVER: return screensaver();
            case INPUTS: return inputs();
            case APPS: return apps();
            case RESET: return reset();
            default: break;
        }
        if (id.startsWith(CHOICE)) return choices(id.substring(CHOICE.length()));
        if (id.startsWith(APP)) return app(id.substring(APP.length()));
        if (id.startsWith(NAME)) return name(id.substring(NAME.length()));
        if (id.startsWith(SHELF)) return shelf(id.substring(SHELF.length()));
        return null;
    }

    private SettingsPage root() {
        List<SettingsItem> items = new ArrayList<>();
        items.add(SettingsItem.link(str.get(R.string.hs_home_screen), null, HOME_SCREEN, str.get(R.string.hs_home_screen_about)));
        items.add(SettingsItem.link(str.get(R.string.screensaver), null, SCREENSAVER, str.get(R.string.hs_screensaver_about)));
        items.add(SettingsItem.link(str.get(R.string.inputs), null, INPUTS, str.get(R.string.hs_inputs_about)));
        items.add(SettingsItem.link(str.get(R.string.hs_apps), null, APPS, str.get(R.string.hs_apps_about)));
        items.add(SettingsItem.link(str.get(R.string.hs_reset), null, RESET, str.get(R.string.hs_reset_about)));
        return new SettingsPage(ROOT, str.get(R.string.home_settings), R.drawable.ic_sliders,
                str.get(R.string.hs_root_about), items);
    }

    private SettingsPage homeScreen() {
        Config c = s.cfg;
        List<SettingsItem> items = new ArrayList<>();
        items.add(toggle(Config.INPUTS_PILL, R.string.hs_inputs_pill, c.inputsPill, R.string.hs_inputs_pill_about));
        items.add(SettingsItem.choice(Config.GRID_DIM, str.get(R.string.hs_grid_dim), percent(c.gridDim),
                CHOICE + Config.GRID_DIM, str.get(R.string.hs_grid_dim_about)));
        items.add(SettingsItem.choice(Config.SHELF_ROTATION_MINUTES, str.get(R.string.hs_shelf_rotation),
                minutes(c.shelfRotationMinutes, str), CHOICE + Config.SHELF_ROTATION_MINUTES,
                str.get(R.string.hs_shelf_rotation_about)));
        return new SettingsPage(HOME_SCREEN, str.get(R.string.hs_home_screen), R.drawable.ic_home_settings, null, items);
    }

    private SettingsPage screensaver() {
        Config c = s.cfg;
        List<SettingsItem> items = new ArrayList<>();
        items.add(SettingsItem.choice(Config.IDLE_SCREENSAVER_MINUTES, str.get(R.string.hs_idle),
                minutes(c.idleScreensaverMinutes, str), CHOICE + Config.IDLE_SCREENSAVER_MINUTES,
                str.get(R.string.hs_idle_about)));
        items.add(toggle(Config.BACK_OPENS_SCREENSAVER, R.string.hs_back_screensaver, c.backOpensScreensaver,
                R.string.hs_back_screensaver_about));
        items.add(SettingsItem.action(str.get(R.string.hs_start_screensaver), str.get(R.string.hs_start_screensaver_about),
                host::startScreensaver));
        return new SettingsPage(SCREENSAVER, str.get(R.string.screensaver), R.drawable.ic_screensaver, null, items);
    }

    private SettingsPage inputs() {
        String pkg = s.cfg.liveTvPackage;
        String value = pkg.isEmpty() ? str.get(R.string.hs_none) : s.label(pkg);
        List<SettingsItem> items = new ArrayList<>();
        items.add(SettingsItem.choice(Config.LIVE_TV_PACKAGE, str.get(R.string.hs_live_tv_app), value,
                CHOICE + Config.LIVE_TV_PACKAGE, str.get(R.string.hs_live_tv_app_about)));
        return new SettingsPage(INPUTS, str.get(R.string.inputs), R.drawable.ic_input, null, items);
    }

    private SettingsPage apps() {
        List<String> pkgs = new ArrayList<>(s.names.keySet());
        Collections.sort(pkgs, (a, b) -> s.label(a).compareToIgnoreCase(s.label(b)));
        List<SettingsItem> items = new ArrayList<>();
        for (String pkg : pkgs) {
            items.add(SettingsItem.link(s.label(pkg), s.hidden.contains(pkg) ? str.get(R.string.hs_hidden) : null,
                    APP + pkg, null));
        }
        return new SettingsPage(APPS, str.get(R.string.hs_apps), R.drawable.ic_apps,
                str.get(items.isEmpty() ? R.string.hs_no_apps : R.string.hs_apps_about), items);
    }

    private SettingsPage app(String pkg) {
        if (!s.names.containsKey(pkg)) return null;
        boolean shown = !s.hidden.contains(pkg);
        List<SettingsItem> items = new ArrayList<>();
        items.add(SettingsItem.text(Config.LABELS, str.get(R.string.hs_name), s.label(pkg), NAME + pkg,
                str.get(R.string.hs_name_about)));
        items.add(SettingsItem.toggle(Config.HIDDEN_APPS, str.get(R.string.show_app), onOff(shown),
                str.get(R.string.hs_show_about), () -> host.setHidden(pkg, shown)));
        ShelfConnector c = Connectors.forPackage(s.cfg, pkg);
        items.add(SettingsItem.choice(Config.SHELF_CONNECTORS, str.get(R.string.hs_top_shelf),
                c != null ? c.label() : str.get(R.string.hs_shelf_picture), SHELF + pkg,
                str.get(R.string.hs_top_shelf_about)));
        return new SettingsPage(APP + pkg, s.label(pkg), 0, pkg, null, items, null);
    }

    /** What {@code pkg}'s Top Shelf shows: its picture, or each connector that has content for it. */
    private SettingsPage shelf(String pkg) {
        if (!s.names.containsKey(pkg)) return null;
        ShelfConnector current = Connectors.forPackage(s.cfg, pkg);
        List<SettingsItem> items = new ArrayList<>();
        items.add(SettingsItem.option(Config.SHELF_CONNECTORS, str.get(R.string.hs_shelf_picture), current == null,
                () -> {
                    host.setShelfConnector(pkg, null);
                    host.back();
                }));
        for (ShelfConnector c : Connectors.serving(Connectors.ALL, pkg)) {
            items.add(SettingsItem.option(Config.SHELF_CONNECTORS, c.label(), c == current, () -> {
                host.setShelfConnector(pkg, c.id());
                host.back();
            }));
        }
        return new SettingsPage(SHELF + pkg, str.get(R.string.hs_top_shelf), 0, pkg,
                str.get(R.string.hs_top_shelf_about), items, null);
    }

    private SettingsPage name(String pkg) {
        if (!s.names.containsKey(pkg)) return null;
        String own = s.names.get(pkg);
        String custom = s.cfg.labels.get(pkg);
        List<SettingsItem> items = new ArrayList<>();
        if (custom != null) {
            items.add(SettingsItem.action(str.get(R.string.hs_use_own_name, own), null, () -> {
                host.setLabel(pkg, null);
                host.back();
            }));
        }
        SettingsPage.TextField field = new SettingsPage.TextField(custom != null ? custom : own, own, text -> {
            host.setLabel(pkg, text == null || text.trim().equals(own) ? null : text);
            host.back();
        });
        return new SettingsPage(NAME + pkg, str.get(R.string.hs_name), 0, pkg, str.get(R.string.hs_name_about),
                items, field);
    }

    private SettingsPage reset() {
        List<SettingsItem> items = new ArrayList<>();
        items.add(SettingsItem.action(str.get(R.string.hs_reset_confirm), null, () -> {
            host.resetAll();
            host.back();
        }));
        items.add(SettingsItem.action(str.get(R.string.hs_cancel), null, host::back));
        return new SettingsPage(RESET, str.get(R.string.hs_reset), R.drawable.ic_sliders,
                str.get(R.string.hs_reset_warning), items);
    }

    private SettingsPage choices(String key) {
        Config c = s.cfg;
        List<SettingsItem> items = new ArrayList<>();
        switch (key) {
            case Config.GRID_DIM:
                for (int v : withCurrent(GRID_DIMS, c.gridDim)) items.add(option(key, percent(v), v, v == c.gridDim));
                return choicePage(key, R.string.hs_grid_dim, R.drawable.ic_home_settings, R.string.hs_grid_dim_about, items);
            case Config.SHELF_ROTATION_MINUTES:
                for (int v : withCurrent(SHELF_ROTATIONS, c.shelfRotationMinutes)) {
                    items.add(option(key, minutes(v, str), v, v == c.shelfRotationMinutes));
                }
                return choicePage(key, R.string.hs_shelf_rotation, R.drawable.ic_home_settings,
                        R.string.hs_shelf_rotation_about, items);
            case Config.IDLE_SCREENSAVER_MINUTES:
                for (int v : withCurrent(IDLE_TIMES, c.idleScreensaverMinutes)) {
                    items.add(option(key, minutes(v, str), v, v == c.idleScreensaverMinutes));
                }
                return choicePage(key, R.string.hs_idle, R.drawable.ic_screensaver, R.string.hs_idle_about, items);
            case Config.LIVE_TV_PACKAGE:
                String current = c.liveTvPackage;
                items.add(option(key, str.get(R.string.hs_none), "", current.isEmpty()));
                for (String pkg : s.names.keySet()) items.add(option(key, s.label(pkg), pkg, pkg.equals(current)));
                if (!current.isEmpty() && !s.names.containsKey(current)) items.add(option(key, current, current, true));
                return choicePage(key, R.string.hs_live_tv_app, R.drawable.ic_livetv, R.string.hs_live_tv_app_about, items);
            default:
                return null;
        }
    }

    private SettingsPage choicePage(String key, int title, int icon, int about, List<SettingsItem> items) {
        return new SettingsPage(CHOICE + key, str.get(title), icon, str.get(about), items);
    }

    private SettingsItem option(String key, String title, Object value, boolean checked) {
        return SettingsItem.option(key, title, checked, () -> {
            host.set(key, value);
            host.back();
        });
    }

    private SettingsItem toggle(String key, int title, boolean on, int about) {
        return SettingsItem.toggle(key, str.get(title), onOff(on), str.get(about), () -> host.set(key, !on));
    }

    private String onOff(boolean on) {
        return str.get(on ? R.string.hs_on : R.string.hs_off);
    }

    private String percent(int v) {
        return str.get(R.string.hs_percent, v);
    }

    // ---- formatting -----------------------------------------------------------------------------

    /** {@code choices} with {@code current} added in order when it is not one of them, as a hand-edited value is. */
    static int[] withCurrent(int[] choices, int current) {
        Set<Integer> all = new TreeSet<>();
        for (int c : choices) all.add(c);
        all.add(current);
        int[] out = new int[all.size()];
        int i = 0;
        for (int v : all) out[i++] = v;
        return out;
    }

    /** A time in minutes as Never, minutes, hours or days, whichever divides it. */
    static String minutes(int min, Strings str) {
        if (min <= 0) return str.get(R.string.hs_never);
        if (min % 1440 == 0) return str.plural(R.plurals.hs_days, min / 1440);
        if (min % 60 == 0) return str.plural(R.plurals.hs_hours, min / 60);
        return str.plural(R.plurals.hs_minutes, min);
    }
}

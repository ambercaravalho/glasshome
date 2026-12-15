package io.github.ambercaravalho.glasshome;

import io.github.ambercaravalho.glasshome.connectors.listenbrainz.ListenBrainzConnector;
import io.github.ambercaravalho.glasshome.connectors.livetv.Lineup;
import io.github.ambercaravalho.glasshome.connectors.livetv.LiveTvConnector;
import io.github.ambercaravalho.glasshome.connectors.youtube.YouTubeConnector;

import java.io.File;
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
 * app order (Edit Home Screen) and hidden_apps (Show on Home) has a row here, shelf_connectors on each app's page.
 * Plain Java: the activity supplies the strings and does the writing through {@link Host}.
 */
final class HomeSettings {
    /** Writes the settings, one change after another; Home reads them back on the same thread. */
    static final ExecutorService IO = Executors.newSingleThreadExecutor();

    static final String ROOT = "root", HOME_SCREEN = "home_screen", SCREENSAVER = "screensaver", INPUTS = "inputs",
            APPS = "apps", RESET = "reset", CATEGORIES = "categories", PERFORMANCE = "performance", ABOUT = "about",
            UPDATE = "update", LICENCES = "licences", LB_USER = "listenbrainz_user",
            LT_POSTAL = "livetv_postal", LT_PROVIDER = "livetv_provider";
    static final String APP = "app:", NAME = "name:", CHOICE = "choice:", SHELF = "shelf:", KEY = "key:",
            ACCOUNT = "account:", SIGN_IN = "signin:", YT_LIST = "ytlist:", YT_ADD = "ytadd:";

    static final int[] GRID_DIMS = {0, 15, 30, 45, 60, 75, 90};
    static final int[] IDLE_TIMES = {0, 1, 3, 5, 10, 15, 30, 60};

    /** The text the pages show, from the app's resources. */
    interface Strings {
        String get(int res, Object... args);

        String plural(int res, int count);
    }

    /** What the rows do. */
    interface Host {
        void set(String key, Object value);

        /** Sets the list at {@code key}, or removes it when {@code values} is empty. */
        void setList(String key, List<String> values);

        /** Sets a YouTube Top Shelf list, and Show Trending with it when the lists empty or stop being empty. */
        void setYouTubeList(String key, List<String> values);

        /** Sets whose listening the music apps' Top Shelf shows, or removes the username when it is blank. */
        void setListenBrainzUser(String user);

        /** Sets the Live TV Top Shelf's ZIP or postal code, or removes it when it is blank or not one. */
        void setLiveTvPostalCode(String code);

        /** Sets the Live TV Top Shelf's provider; the antenna removes the choice. */
        void setLiveTvLineup(Lineup lineup);

        /** Asks Android to let glasshome read the TV's listings, or opens its page in Settings once it won't ask. */
        void requestTvListings();

        /** Looks up the TV providers for the Live TV postal code again. */
        void findProviders();

        /** Asks Android to let glasshome see the Wi-Fi name, or opens its page in Settings once it won't ask. */
        void requestLocation();

        /** Opens the TV's page that lets Now Playing read what's playing, or says how to allow it over ADB. */
        void allowNowPlaying();

        /** Ends the first-run setup, which then doesn't open by itself again. */
        void finishSetup();

        /** Keeps the access key for photo source {@code sourceId}, or forgets it when null or blank. */
        void setKey(String sourceId, String key);

        void setLabel(String pkg, String name);

        void setHidden(String pkg, boolean hidden);

        /** {@code pkg}'s Top Shelf from connector {@code id}, or its picture when {@code id} is null. */
        void setShelfConnector(String pkg, String id);

        /** Chooses performance preset {@code preset} and drops the owner's switches over it. */
        void setPerformance(String preset);

        /** Gets a new sign-in code for connector {@code id}'s account, dropping the one shown. */
        void startSignIn(String id);

        void signOut(String id);

        void resetAll();

        /** Asks GitHub for the latest release now. */
        void checkUpdates();

        /** Downloads the available update, checks it and hands it to Android's installer. */
        void installUpdate();

        /** Opens the TV's switch that lets glasshome install apps. */
        void allowInstalls();

        /** Shows the latest release's notes over the page. */
        void showReleaseNotes();

        void startScreensaver();

        void back();
    }

    /** A connector's sign-in on its page, as the activity runs it. */
    static final class SignIn {
        enum Status { STARTING, WAITING, EXPIRED, FAILED }

        final String connector;
        final Status status;
        /** While waiting: the code, where to type it, and the QR code's picture (null when it didn't download). */
        final String code, link;
        final File qr;

        SignIn(String connector, Status status, String code, String link, File qr) {
            this.connector = connector;
            this.status = status;
            this.code = code;
            this.link = link;
            this.qr = qr;
        }
    }

    /** Software Update as the activity runs it. */
    static final class UpdateState {
        /** CHECKED is IDLE right after Check Now found nothing newer, to say so. */
        enum Status { IDLE, CHECKED, CHECKING, DOWNLOADING, VERIFYING, INSTALLING, FAILED }

        static final UpdateState NONE = new UpdateState("", 0, null, null, false, false, null, Status.IDLE, 0, 0);

        /** This glasshome's version name and code. */
        final String version;
        final long code;
        /** The latest release GitHub gave, or null. */
        final Updates.Release latest;
        /** When GitHub last answered, as the page says it, or null when it never has. */
        final String checked;
        /** Whether Android lets glasshome install apps, and else whether the TV has the switch for it. */
        final boolean canInstall, canAllow;
        /** The project page's QR code, or null. */
        final File qr;
        final Status status;
        /** While downloading, how far, 0 to 100. */
        final int percent;
        /** When failed, the string that says why. */
        final int error;

        UpdateState(String version, long code, Updates.Release latest, String checked, boolean canInstall,
                    boolean canAllow, File qr, Status status, int percent, int error) {
            this.version = version;
            this.code = code;
            this.latest = latest;
            this.checked = checked;
            this.canInstall = canInstall;
            this.canAllow = canAllow;
            this.qr = qr;
            this.status = status;
            this.percent = percent;
            this.error = error;
        }

        UpdateState with(Status status, int percent, int error) {
            return new UpdateState(version, code, latest, checked, canInstall, canAllow, qr, status, percent, error);
        }

        /** Whether the latest release is newer than this glasshome. */
        boolean available() {
            return latest != null && Updates.newer(latest.version, version);
        }

        /** Checking, downloading or installing: Check Now and Download and Install wait. */
        boolean busy() {
            return status != Status.IDLE && status != Status.CHECKED && status != Status.FAILED;
        }
    }

    /** The Live TV Top Shelf's permission and the provider lookup, as the activity has them. */
    static final class LiveTvState {
        /** Whether glasshome may read the TV's listings, may ask, or must be allowed in the TV's Settings. */
        enum Access { ALLOWED, ASK, BLOCKED }

        enum Lookup { NONE, LOOKING, FOUND, FAILED }

        static final LiveTvState NONE = new LiveTvState(Access.ASK, Lookup.NONE, "", Collections.emptyList());

        final Access access;
        final Lookup lookup;
        /** The postal code the lookup is for. */
        final String postalCode;
        /** What the lookup found, the antenna first. */
        final List<Lineup> providers;

        LiveTvState(Access access, Lookup lookup, String postalCode, List<Lineup> providers) {
            this.access = access;
            this.lookup = lookup;
            this.postalCode = postalCode;
            this.providers = Collections.unmodifiableList(providers);
        }

        LiveTvState withAccess(Access access) {
            return new LiveTvState(access, lookup, postalCode, providers);
        }

        LiveTvState withLookup(Lookup lookup, String postalCode, List<Lineup> providers) {
            return new LiveTvState(access, lookup, postalCode, providers);
        }
    }

    /** The settings and the TV's apps, as the pages show them. */
    static final class State {
        final Config cfg;
        /** Each leanback app's package and its own name, by name. */
        final Map<String, String> names;
        final Set<String> hidden;
        /** The photo sources that have an access key. */
        final Set<String> keyed;
        /** This TV, for what Automatic picks. */
        final Performance.Device device;
        /** The connectors signed in to their account, each with the account's name ("" when unknown). */
        final Map<String, String> accounts;
        /** The sign-in in progress, or null. */
        final SignIn signIn;
        final UpdateState update;
        final LiveTvState liveTv;
        /** Whether glasshome may see the Wi-Fi name, for Control Center. */
        final LiveTvState.Access location;
        /**
         * Whether Now Playing may read the TV's media sessions: allowed, allowed from the TV's notification access
         * page (ASK), or only over ADB, the TV having no such page (BLOCKED).
         */
        final LiveTvState.Access nowPlaying;

        State(Config cfg, Map<String, String> names, Set<String> hidden, Set<String> keyed) {
            this(cfg, names, hidden, keyed, Performance.Device.CAPABLE);
        }

        State(Config cfg, Map<String, String> names, Set<String> hidden, Set<String> keyed, Performance.Device device) {
            this(cfg, names, hidden, keyed, device, Collections.emptyMap(), null);
        }

        State(Config cfg, Map<String, String> names, Set<String> hidden, Set<String> keyed, Performance.Device device,
              Map<String, String> accounts, SignIn signIn) {
            this(cfg, names, hidden, keyed, device, accounts, signIn, UpdateState.NONE);
        }

        State(Config cfg, Map<String, String> names, Set<String> hidden, Set<String> keyed, Performance.Device device,
              Map<String, String> accounts, SignIn signIn, UpdateState update) {
            this(cfg, names, hidden, keyed, device, accounts, signIn, update, LiveTvState.NONE);
        }

        State(Config cfg, Map<String, String> names, Set<String> hidden, Set<String> keyed, Performance.Device device,
              Map<String, String> accounts, SignIn signIn, UpdateState update, LiveTvState liveTv) {
            this(cfg, names, hidden, keyed, device, accounts, signIn, update, liveTv, LiveTvState.Access.ASK);
        }

        State(Config cfg, Map<String, String> names, Set<String> hidden, Set<String> keyed, Performance.Device device,
              Map<String, String> accounts, SignIn signIn, UpdateState update, LiveTvState liveTv,
              LiveTvState.Access location) {
            this(cfg, names, hidden, keyed, device, accounts, signIn, update, liveTv, location,
                    LiveTvState.Access.ALLOWED);
        }

        State(Config cfg, Map<String, String> names, Set<String> hidden, Set<String> keyed, Performance.Device device,
              Map<String, String> accounts, SignIn signIn, UpdateState update, LiveTvState liveTv,
              LiveTvState.Access location, LiveTvState.Access nowPlaying) {
            this.cfg = cfg;
            this.names = names;
            this.hidden = hidden;
            this.keyed = keyed;
            this.device = device;
            this.accounts = accounts;
            this.signIn = signIn;
            this.update = update;
            this.liveTv = liveTv;
            this.location = location;
            this.nowPlaying = nowPlaying;
        }

        State withSignIn(SignIn signIn) {
            return new State(cfg, names, hidden, keyed, device, accounts, signIn, update, liveTv, location, nowPlaying);
        }

        State withUpdate(UpdateState update) {
            return new State(cfg, names, hidden, keyed, device, accounts, signIn, update, liveTv, location, nowPlaying);
        }

        State withLiveTv(LiveTvState liveTv) {
            return new State(cfg, names, hidden, keyed, device, accounts, signIn, update, liveTv, location, nowPlaying);
        }

        State withLocation(LiveTvState.Access location) {
            return new State(cfg, names, hidden, keyed, device, accounts, signIn, update, liveTv, location, nowPlaying);
        }

        State withNowPlaying(LiveTvState.Access nowPlaying) {
            return new State(cfg, names, hidden, keyed, device, accounts, signIn, update, liveTv, location, nowPlaying);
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
            case CATEGORIES: return categories();
            case PERFORMANCE: return performance();
            case ABOUT: return about();
            case UPDATE: return update();
            case LICENCES: return licences();
            case LB_USER: return listenBrainzUser();
            case LT_POSTAL: return liveTvPostalCode();
            case LT_PROVIDER: return liveTvProvider();
            default: break;
        }
        if (Setup.isSetup(id)) return new Setup(s, str, host, this).page(id);
        if (id.startsWith(CHOICE)) return choices(id.substring(CHOICE.length()));
        if (id.startsWith(KEY)) return key(id.substring(KEY.length()));
        if (id.startsWith(APP)) return app(id.substring(APP.length()));
        if (id.startsWith(NAME)) return name(id.substring(NAME.length()));
        if (id.startsWith(SHELF)) return shelf(id.substring(SHELF.length()));
        if (id.startsWith(ACCOUNT)) return account(id.substring(ACCOUNT.length()));
        if (id.startsWith(SIGN_IN)) return signIn(id.substring(SIGN_IN.length()));
        if (id.startsWith(YT_LIST)) return youTubeList(id.substring(YT_LIST.length()));
        if (id.startsWith(YT_ADD)) return youTubeAdd(id.substring(YT_ADD.length()));
        return null;
    }

    private SettingsPage root() {
        List<SettingsItem> items = new ArrayList<>();
        items.add(SettingsItem.link(str.get(R.string.hs_home_screen), null, HOME_SCREEN, str.get(R.string.hs_home_screen_about)));
        items.add(SettingsItem.link(str.get(R.string.screensaver), null, SCREENSAVER, str.get(R.string.hs_screensaver_about)));
        items.add(SettingsItem.link(str.get(R.string.hs_performance), null, PERFORMANCE,
                str.get(R.string.hs_performance_about)));
        items.add(SettingsItem.link(str.get(R.string.inputs), null, INPUTS, str.get(R.string.hs_inputs_about)));
        items.add(SettingsItem.link(str.get(R.string.hs_apps), null, APPS, str.get(R.string.hs_apps_about)));
        items.add(SettingsItem.link(str.get(R.string.hs_about),
                s.update.available() ? str.get(R.string.hs_update_available) : null, ABOUT,
                str.get(R.string.hs_about_about)));
        items.add(SettingsItem.link(str.get(R.string.st_set_up_again), null, Setup.WELCOME,
                str.get(R.string.st_set_up_again_about)));
        items.add(SettingsItem.link(str.get(R.string.hs_reset), null, RESET, str.get(R.string.hs_reset_about)));
        return new SettingsPage(ROOT, str.get(R.string.home_settings), R.drawable.ic_sliders,
                str.get(R.string.hs_root_about), items);
    }

    private SettingsPage homeScreen() {
        Config c = s.cfg;
        List<SettingsItem> items = new ArrayList<>();
        items.add(toggle(Config.INPUTS_PILL, R.string.hs_inputs_pill, c.inputsPill, R.string.hs_inputs_pill_about));
        items.add(nowPlayingRow());
        items.add(SettingsItem.choice(Config.GRID_DIM, str.get(R.string.hs_grid_dim), percent(c.gridDim),
                CHOICE + Config.GRID_DIM, str.get(R.string.hs_grid_dim_about)));
        return new SettingsPage(HOME_SCREEN, str.get(R.string.hs_home_screen), R.drawable.ic_home_settings, null, items);
    }

    private SettingsPage screensaver() {
        List<SettingsItem> items = new ArrayList<>();
        screensaverRows(items);
        items.add(toggle(Config.BACK_OPENS_SCREENSAVER, R.string.hs_back_screensaver, s.cfg.backOpensScreensaver,
                R.string.hs_back_screensaver_about));
        items.add(SettingsItem.action(str.get(R.string.hs_start_screensaver), str.get(R.string.hs_start_screensaver_about),
                host::startScreensaver));
        return new SettingsPage(SCREENSAVER, str.get(R.string.screensaver), R.drawable.ic_screensaver, null, items);
    }

    /** The screensaver's photo source, its categories, its access key when it needs one, and when it starts. */
    void screensaverRows(List<SettingsItem> items) {
        Config c = s.cfg;
        PhotoSource source = PhotoSources.of(c);
        items.add(SettingsItem.choice(Config.SCREENSAVER_SOURCE, str.get(R.string.hs_photo_source), source.label(),
                CHOICE + Config.SCREENSAVER_SOURCE, str.get(R.string.hs_photo_source_about)));
        items.add(SettingsItem.choice(Config.SCREENSAVER_CATEGORIES, str.get(R.string.hs_categories),
                categoriesValue(PhotoSources.chosen(c.screensaverCategories, source)), CATEGORIES,
                str.get(R.string.hs_categories_about)));
        if (source.needsKey()) {
            items.add(SettingsItem.text(null, str.get(R.string.hs_access_key, source.label()),
                    str.get(s.keyed.contains(source.id()) ? R.string.hs_key_set : R.string.hs_key_not_set),
                    KEY + source.id(), keyAbout(source)));
        }
        items.add(SettingsItem.choice(Config.IDLE_SCREENSAVER_MINUTES, str.get(R.string.hs_idle),
                minutes(c.idleScreensaverMinutes, str), CHOICE + Config.IDLE_SCREENSAVER_MINUTES,
                str.get(R.string.hs_idle_about)));
    }

    private SettingsPage performance() {
        Performance.Flags f = Performance.resolve(s.cfg, s.device);
        List<SettingsItem> items = new ArrayList<>();
        items.add(presetRow());
        items.add(toggle(Config.ANIMATIONS, R.string.hs_animations, f.animations, R.string.hs_animations_about));
        items.add(toggle(Config.GLASS_EFFECTS, R.string.hs_glass_effects, f.glass, R.string.hs_glass_effects_about));
        items.add(toggle(Config.SCREENSAVER_MOTION, R.string.hs_screensaver_motion, f.screensaverMotion,
                R.string.hs_screensaver_motion_about));
        return new SettingsPage(PERFORMANCE, str.get(R.string.hs_performance), R.drawable.ic_performance,
                str.get(R.string.hs_performance_page_about), items);
    }

    /** Whether Now Playing may read what's playing; OK opens the TV's page to allow it. */
    SettingsItem nowPlayingRow() {
        boolean allowed = s.nowPlaying == LiveTvState.Access.ALLOWED;
        int about = s.nowPlaying == LiveTvState.Access.BLOCKED ? R.string.hs_now_playing_access_adb
                : R.string.hs_now_playing_access_about;
        return SettingsItem.action(str.get(R.string.hs_now_playing_access),
                str.get(allowed ? R.string.hs_lt_allowed : R.string.hs_lt_not_allowed), str.get(about),
                host::allowNowPlaying);
    }

    /** The performance preset, which opens its choices. */
    SettingsItem presetRow() {
        return SettingsItem.choice(Config.PERFORMANCE, str.get(R.string.hs_preset),
                presetValue(Performance.resolve(s.cfg, s.device)), CHOICE + Config.PERFORMANCE,
                str.get(R.string.hs_preset_about));
    }

    /** The preset row's value: Custom once a switch differs, Automatic with what it picked, or the preset. */
    private String presetValue(Performance.Flags f) {
        if (f.custom) return str.get(R.string.hs_preset_custom);
        if (Performance.Preset.of(s.cfg.performance) == Performance.Preset.AUTO) {
            return str.get(R.string.hs_preset_auto_is, presetName(f.preset));
        }
        return presetName(f.preset);
    }

    private String presetName(Performance.Preset p) {
        switch (p) {
            case FULL: return str.get(R.string.hs_preset_full);
            case REDUCED: return str.get(R.string.hs_preset_reduced);
            case MINIMAL: return str.get(R.string.hs_preset_minimal);
            default: return str.get(R.string.hs_preset_auto);
        }
    }

    private SettingsPage presets() {
        Performance.Preset chosen = Performance.Preset.of(s.cfg.performance);
        List<SettingsItem> items = new ArrayList<>();
        for (Performance.Preset p : Performance.Preset.values()) {
            String title = p == Performance.Preset.AUTO
                    ? str.get(R.string.hs_preset_auto_is, presetName(Performance.auto(s.device))) : presetName(p);
            items.add(SettingsItem.option(Config.PERFORMANCE, title, p == chosen, () -> {
                host.setPerformance(p.id);
                host.back();
            }));
        }
        return choicePage(Config.PERFORMANCE, R.string.hs_preset, R.drawable.ic_performance, R.string.hs_preset_about,
                items);
    }

    /** The chosen categories as their names when there are one or two, else how many. */
    private String categoriesValue(List<PhotoCategory> chosen) {
        if (chosen.size() == 1) return chosen.get(0).label;
        if (chosen.size() == 2) return chosen.get(0).label + ", " + chosen.get(1).label;
        return str.plural(R.plurals.hs_category_count, chosen.size());
    }

    private String keyAbout(PhotoSource source) {
        String site = source.keySite();
        return site != null ? str.get(R.string.hs_access_key_about_site, source.label(), site)
                : str.get(R.string.hs_access_key_about, source.label());
    }

    /** A toggle for each category of the current source; the last one on stays on. */
    private SettingsPage categories() {
        Config c = s.cfg;
        PhotoSource source = PhotoSources.of(c);
        List<PhotoCategory> chosen = PhotoSources.chosen(c.screensaverCategories, source);
        List<SettingsItem> items = new ArrayList<>();
        for (PhotoCategory cat : source.categories()) {
            items.add(SettingsItem.toggle(Config.SCREENSAVER_CATEGORIES, cat.label, onOff(chosen.contains(cat)), null,
                    () -> {
                        List<String> next = PhotoSources.toggled(c.screensaverCategories, source, cat);
                        if (next != null) host.setList(Config.SCREENSAVER_CATEGORIES, next);
                    }));
        }
        return new SettingsPage(CATEGORIES, str.get(R.string.hs_categories), R.drawable.ic_screensaver,
                str.get(R.string.hs_categories_page_about, source.label()), items);
    }

    /** Types or removes the access key of the source {@code id}. */
    private SettingsPage key(String id) {
        PhotoSource source = PhotoSources.byId(id);
        if (!source.id().equals(id) || !source.needsKey()) return null;
        List<SettingsItem> items = new ArrayList<>();
        if (s.keyed.contains(id)) {
            items.add(SettingsItem.action(str.get(R.string.hs_remove_key), null, () -> {
                host.setKey(id, null);
                host.back();
            }));
        }
        SettingsPage.TextField field = new SettingsPage.TextField("", str.get(R.string.hs_key_hint), text -> {
            if (text != null && !text.trim().isEmpty()) host.setKey(id, text.trim());
            host.back();
        }, true);
        return new SettingsPage(KEY + id, str.get(R.string.hs_access_key, source.label()), R.drawable.ic_screensaver,
                null, keyAbout(source), items, field);
    }

    private SettingsPage inputs() {
        List<SettingsItem> items = new ArrayList<>();
        items.add(liveTvAppRow());
        return new SettingsPage(INPUTS, str.get(R.string.inputs), R.drawable.ic_input, null, items);
    }

    /** The TV's Live TV app, which opens the installed apps to choose from. */
    SettingsItem liveTvAppRow() {
        String pkg = s.cfg.liveTvPackage;
        String value = pkg.isEmpty() ? str.get(R.string.hs_none) : s.label(pkg);
        return SettingsItem.choice(Config.LIVE_TV_PACKAGE, str.get(R.string.hs_live_tv_app), value,
                CHOICE + Config.LIVE_TV_PACKAGE, str.get(R.string.hs_live_tv_app_about));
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
        if (c != null) connectorRows(c, items);
        if (c != null && LiveTvConnector.ID.equals(c.id())) liveTvRows(items);
        return new SettingsPage(APP + pkg, s.label(pkg), 0, pkg, null, items, null);
    }

    /** Connector {@code c}'s account and its own options: YouTube's channels and topics, the ListenBrainz username. */
    void connectorRows(ShelfConnector c, List<SettingsItem> items) {
        ShelfAccount a = c.account();
        if (a != null) {
            items.add(SettingsItem.link(str.get(R.string.hs_account, a.name()),
                    str.get(s.accounts.containsKey(c.id()) ? R.string.hs_signed_in : R.string.hs_not_signed_in),
                    ACCOUNT + c.id(), str.get(R.string.hs_account_about, a.name())));
        }
        if (YouTubeConnector.ID.equals(c.id())) {
            Config cfg = s.cfg;
            items.add(SettingsItem.choice(Config.YOUTUBE_CHANNELS, str.get(R.string.hs_yt_channels),
                    count(cfg.youtubeChannels, R.plurals.hs_yt_channel_count), YT_LIST + Config.YOUTUBE_CHANNELS,
                    str.get(R.string.hs_yt_channels_about)));
            items.add(SettingsItem.choice(Config.YOUTUBE_TOPICS, str.get(R.string.hs_yt_topics),
                    count(cfg.youtubeTopics, R.plurals.hs_yt_topic_count), YT_LIST + Config.YOUTUBE_TOPICS,
                    str.get(R.string.hs_yt_topics_about)));
            items.add(toggle(Config.YOUTUBE_TRENDING, R.string.hs_yt_trending, cfg.youtubeTrending,
                    R.string.hs_yt_trending_about));
        }
        if (ListenBrainzConnector.ID.equals(c.id())) {
            String user = s.cfg.listenBrainzUser;
            items.add(SettingsItem.text(Config.LISTENBRAINZ_USER, str.get(R.string.hs_lb_user),
                    user.isEmpty() ? str.get(R.string.hs_not_set) : user, LB_USER, str.get(R.string.hs_lb_user_about)));
        }
    }

    private String count(List<String> list, int plural) {
        return list.isEmpty() ? str.get(R.string.hs_none) : str.plural(plural, list.size());
    }

    /** The YouTube Top Shelf's channels or topics: Add, then each one, which removes it. */
    private SettingsPage youTubeList(String key) {
        boolean channels = Config.YOUTUBE_CHANNELS.equals(key);
        if (!channels && !Config.YOUTUBE_TOPICS.equals(key)) return null;
        List<String> list = channels ? s.cfg.youtubeChannels : s.cfg.youtubeTopics;
        List<SettingsItem> items = new ArrayList<>();
        if (list.size() < (channels ? Config.MAX_YOUTUBE_CHANNELS : Config.MAX_YOUTUBE_TOPICS)) {
            items.add(SettingsItem.text(null, str.get(channels ? R.string.hs_yt_add_channel : R.string.hs_yt_add_topic),
                    null, YT_ADD + key, str.get(channels ? R.string.hs_yt_add_channel_about
                            : R.string.hs_yt_add_topic_about)));
        }
        for (String entry : list) {
            items.add(SettingsItem.action(entry, str.get(R.string.hs_yt_remove),
                    str.get(R.string.hs_yt_remove_about, entry), () -> {
                        List<String> next = new ArrayList<>(list);
                        next.remove(entry);
                        host.setYouTubeList(key, next);
                    }));
        }
        return new SettingsPage(YT_LIST + key, str.get(channels ? R.string.hs_yt_channels : R.string.hs_yt_topics),
                R.drawable.ic_apps, str.get(channels ? R.string.hs_yt_channels_about : R.string.hs_yt_topics_about),
                items);
    }

    /** Types a channel or topic to add; one that isn't a channel, or is already listed, adds nothing. */
    private SettingsPage youTubeAdd(String key) {
        boolean channels = Config.YOUTUBE_CHANNELS.equals(key);
        if (!channels && !Config.YOUTUBE_TOPICS.equals(key)) return null;
        List<String> list = channels ? s.cfg.youtubeChannels : s.cfg.youtubeTopics;
        int max = channels ? Config.MAX_YOUTUBE_CHANNELS : Config.MAX_YOUTUBE_TOPICS;
        SettingsPage.TextField field = new SettingsPage.TextField("",
                str.get(channels ? R.string.hs_yt_channel_hint : R.string.hs_yt_topic_hint), text -> {
                    String v = channels ? YouTubeConnector.channel(text) : YouTubeConnector.topic(text);
                    if (v != null && list.size() < max && !containsIgnoreCase(list, v)) {
                        List<String> next = new ArrayList<>(list);
                        next.add(v);
                        host.setYouTubeList(key, next);
                    }
                    host.back();
                }, channels);
        return new SettingsPage(YT_ADD + key,
                str.get(channels ? R.string.hs_yt_add_channel : R.string.hs_yt_add_topic), R.drawable.ic_apps, null,
                str.get(channels ? R.string.hs_yt_add_channel_about : R.string.hs_yt_add_topic_about),
                new ArrayList<>(), field);
    }

    /**
     * Types the ListenBrainz username every music app's Top Shelf shares; Clear Username goes back to the site's top
     * albums. Nothing is looked up here: a name ListenBrainz doesn't know leaves the Top Shelf on the app's picture.
     */
    private SettingsPage listenBrainzUser() {
        String user = s.cfg.listenBrainzUser;
        List<SettingsItem> items = new ArrayList<>();
        if (!user.isEmpty()) {
            items.add(SettingsItem.action(str.get(R.string.hs_lb_clear), null, () -> {
                host.setListenBrainzUser(null);
                host.back();
            }));
        }
        SettingsPage.TextField field = new SettingsPage.TextField(user, str.get(R.string.hs_lb_user_hint), text -> {
            host.setListenBrainzUser(text);
            host.back();
        }, true);
        return new SettingsPage(LB_USER, str.get(R.string.hs_lb_user), R.drawable.ic_music, null,
                str.get(R.string.hs_lb_user_about), items, field);
    }

    /** The Live TV app's rows: Channel Access, then the ZIP or postal code and, once there is one, the provider. */
    void liveTvRows(List<SettingsItem> items) {
        LiveTvState.Access access = s.liveTv.access;
        String accessTitle = str.get(R.string.hs_lt_access);
        if (access == LiveTvState.Access.ALLOWED) {
            items.add(SettingsItem.info(accessTitle, str.get(R.string.hs_lt_allowed),
                    str.get(R.string.hs_lt_access_about)));
        } else {
            items.add(SettingsItem.action(accessTitle, str.get(R.string.hs_lt_not_allowed),
                    str.get(access == LiveTvState.Access.BLOCKED ? R.string.hs_lt_access_blocked
                            : R.string.hs_lt_access_about), host::requestTvListings));
        }
        String code = s.cfg.liveTvPostalCode;
        items.add(SettingsItem.text(Config.LIVE_TV_POSTAL_CODE, str.get(R.string.hs_lt_postal),
                code.isEmpty() ? str.get(R.string.hs_not_set) : code, LT_POSTAL, str.get(R.string.hs_lt_postal_about)));
        Lineup lineup = s.cfg.liveTvLineup();
        if (lineup != null) {
            items.add(SettingsItem.choice(Config.LIVE_TV_LINEUP, str.get(R.string.hs_lt_provider), lineupName(lineup),
                    LT_PROVIDER, str.get(R.string.hs_lt_provider_about, lineup.postalCode)));
        }
    }

    private String lineupName(Lineup l) {
        return l.isAntenna() || l.name.isEmpty() ? str.get(R.string.hs_lt_antenna) : l.name;
    }

    /**
     * Types the ZIP or postal code the Live TV Top Shelf's listings are for; Clear goes back to the TV's own guide.
     * Text that is neither a ZIP code nor a Canadian postal code leaves the page open, unchanged.
     */
    private SettingsPage liveTvPostalCode() {
        String code = s.cfg.liveTvPostalCode;
        List<SettingsItem> items = new ArrayList<>();
        if (!code.isEmpty()) {
            items.add(SettingsItem.action(str.get(R.string.hs_lt_clear), null, () -> {
                host.setLiveTvPostalCode(null);
                host.back();
            }));
        }
        SettingsPage.TextField field = new SettingsPage.TextField(code, str.get(R.string.hs_lt_postal_hint), text -> {
            if (Lineup.postalCode(text) == null) return;
            host.setLiveTvPostalCode(text);
            host.back();
        }, true);
        return new SettingsPage(LT_POSTAL, str.get(R.string.hs_lt_postal), R.drawable.ic_livetv, null,
                str.get(R.string.hs_lt_postal_about), items, field);
    }

    /**
     * The TV providers for the postal code, the antenna first, from one lookup the activity runs while this page
     * shows; until it answers, only the current choice.
     */
    private SettingsPage liveTvProvider() {
        Lineup current = s.cfg.liveTvLineup();
        if (current == null) return null;
        LiveTvState lt = s.liveTv;
        boolean forThis = current.postalCode.equals(lt.postalCode);
        List<SettingsItem> items = new ArrayList<>();
        String about;
        if (forThis && lt.lookup == LiveTvState.Lookup.FOUND && !lt.providers.isEmpty()) {
            about = str.get(R.string.hs_lt_provider_about, current.postalCode);
            boolean listed = false;
            for (Lineup l : lt.providers) listed |= l.sameAs(current);
            if (!listed) items.add(SettingsItem.option(Config.LIVE_TV_LINEUP, lineupName(current), true, host::back));
            for (Lineup l : lt.providers) {
                items.add(SettingsItem.option(Config.LIVE_TV_LINEUP, lineupName(l), l.sameAs(current), () -> {
                    host.setLiveTvLineup(l);
                    host.back();
                }));
            }
        } else {
            items.add(SettingsItem.option(Config.LIVE_TV_LINEUP, lineupName(current), true, host::back));
            boolean failed = forThis
                    && (lt.lookup == LiveTvState.Lookup.FAILED || lt.lookup == LiveTvState.Lookup.FOUND);
            about = str.get(failed ? R.string.hs_lt_provider_failed : R.string.hs_lt_provider_looking,
                    current.postalCode);
            if (failed) items.add(SettingsItem.action(str.get(R.string.hs_lt_try_again), null, host::findProviders));
        }
        return new SettingsPage(LT_PROVIDER, str.get(R.string.hs_lt_provider), R.drawable.ic_livetv, about, items);
    }

    private static boolean containsIgnoreCase(List<String> list, String v) {
        for (String s : list) if (s.equalsIgnoreCase(v)) return true;
        return false;
    }

    /** The account of connector {@code id}: who is signed in and Sign Out, or Sign In. */
    private SettingsPage account(String id) {
        ShelfConnector c = Connectors.byId(Connectors.ALL, id);
        ShelfAccount a = c != null ? c.account() : null;
        if (a == null) return null;
        String user = s.accounts.get(id);
        List<SettingsItem> items = new ArrayList<>();
        String about;
        if (user != null) {
            about = user.isEmpty() ? str.get(R.string.hs_signed_in_to, a.name()) : str.get(R.string.hs_signed_in_as, user);
            items.add(SettingsItem.action(str.get(R.string.hs_sign_out), str.get(R.string.hs_sign_out_about, a.name()),
                    () -> host.signOut(id)));
        } else {
            about = str.get(R.string.hs_account_about, a.name());
            items.add(SettingsItem.link(str.get(R.string.hs_sign_in), null, SIGN_IN + id, null));
        }
        return new SettingsPage(ACCOUNT + id, str.get(R.string.hs_account, a.name()), R.drawable.ic_account, about,
                items);
    }

    /**
     * Signing in to connector {@code id}'s account with a code: the QR code as the picture and what to do under it.
     * Gone once signed in, so the page closes itself.
     */
    private SettingsPage signIn(String id) {
        ShelfConnector c = Connectors.byId(Connectors.ALL, id);
        ShelfAccount a = c != null ? c.account() : null;
        if (a == null || s.accounts.containsKey(id)) return null;
        SignIn si = s.signIn != null && s.signIn.connector.equals(id) ? s.signIn : null;
        SignIn.Status status = si != null ? si.status : SignIn.Status.STARTING;
        String about;
        File qr = null;
        switch (status) {
            case WAITING:
                about = str.get(R.string.hs_sign_in_waiting, si.link.replaceFirst("^https://", ""), si.code);
                qr = si.qr;
                break;
            case EXPIRED:
                about = str.get(R.string.hs_sign_in_expired);
                break;
            case FAILED:
                about = str.get(R.string.hs_sign_in_failed, a.name());
                break;
            default:
                about = str.get(R.string.hs_sign_in_starting);
                break;
        }
        List<SettingsItem> items = new ArrayList<>();
        items.add(SettingsItem.action(str.get(R.string.hs_new_code), null, () -> host.startSignIn(id)));
        return new SettingsPage(SIGN_IN + id, str.get(R.string.hs_sign_in_to_title, a.name()), R.drawable.ic_account,
                null, about, items, null, qr);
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

    private SettingsPage about() {
        UpdateState u = s.update;
        List<SettingsItem> items = new ArrayList<>();
        items.add(SettingsItem.info(str.get(R.string.hs_version), str.get(R.string.hs_version_value, u.version, u.code),
                null));
        items.add(SettingsItem.link(str.get(R.string.su_title),
                u.available() ? str.get(R.string.hs_update_available) : null, UPDATE, str.get(R.string.su_about)));
        // The QR code shows while the row has focus; there is nothing to open.
        items.add(SettingsItem.info(str.get(R.string.su_github), null,
                str.get(R.string.su_github_page, Updates.PROJECT.replaceFirst("^https://", "")), u.qr));
        items.add(SettingsItem.link(str.get(R.string.su_licences), null, LICENCES,
                str.get(R.string.su_licences_about)));
        return new SettingsPage(ABOUT, str.get(R.string.hs_about), R.drawable.ic_about,
                str.get(R.string.hs_about_page_about), items);
    }

    /**
     * Software Update: what it is doing or found as the description, Download and Install when there is something
     * newer, Check Now, the daily check's switch, and the latest release's notes. Check Now has no description of
     * its own, so what it finds shows while it keeps focus; while it works, or after a check or a failure, the
     * other rows keep theirs to themselves too.
     */
    private SettingsPage update() {
        UpdateState u = s.update;
        Updates.Release r = u.available() ? u.latest : null;
        String about;
        switch (u.status) {
            case CHECKING:
                about = str.get(R.string.su_checking);
                break;
            case DOWNLOADING:
                about = str.get(R.string.su_downloading, u.latest != null ? u.latest.version : "", u.percent);
                break;
            case VERIFYING:
                about = str.get(R.string.su_verifying);
                break;
            case INSTALLING:
                about = str.get(R.string.su_installing, u.latest != null ? u.latest.version : "");
                break;
            case FAILED:
                about = str.get(u.error);
                break;
            default:
                if (r != null) about = str.get(R.string.su_available, r.version, u.version);
                else if (u.status == UpdateState.Status.CHECKED) about = str.get(R.string.su_up_to_date_now, u.version);
                else if (u.checked != null) about = str.get(R.string.su_up_to_date_checked, u.version, u.checked);
                else about = str.get(R.string.su_never_checked, u.version);
                break;
        }
        boolean idle = u.status == UpdateState.Status.IDLE;
        List<SettingsItem> items = new ArrayList<>();
        if (r != null && !u.busy()) {
            if (u.canInstall) {
                items.add(SettingsItem.action(str.get(R.string.su_download_install, r.version),
                        idle ? str.get(R.string.su_download_install_about, r.version) : null, host::installUpdate));
            } else if (u.canAllow) {
                items.add(SettingsItem.action(str.get(R.string.su_allow), str.get(R.string.su_allow_about),
                        host::allowInstalls));
            } else {
                items.add(SettingsItem.info(str.get(R.string.su_allow), null, str.get(R.string.su_allow_adb)));
            }
        }
        items.add(SettingsItem.action(str.get(R.string.su_check_now), null, host::checkUpdates));
        items.add(SettingsItem.toggle(Config.CHECK_UPDATES, str.get(R.string.su_automatic), onOff(s.cfg.checkUpdates),
                idle ? str.get(R.string.su_automatic_about) : null, () -> host.set(Config.CHECK_UPDATES,
                        !s.cfg.checkUpdates)));
        if (u.latest != null && !ReleaseNotes.parse(u.latest.notes).isEmpty()) {
            items.add(SettingsItem.action(str.get(R.string.su_release_notes), u.latest.version,
                    idle ? str.get(R.string.su_release_notes_about, u.latest.version) : null, host::showReleaseNotes));
        }
        return new SettingsPage(UPDATE, str.get(R.string.su_title), R.drawable.ic_about, about, items);
    }

    private SettingsPage licences() {
        List<SettingsItem> items = new ArrayList<>();
        items.add(SettingsItem.info("glasshome", str.get(R.string.lic_mit), str.get(R.string.lic_glasshome)));
        items.add(SettingsItem.info("Inter", str.get(R.string.lic_ofl), str.get(R.string.lic_inter)));
        items.add(SettingsItem.info("Material Icons", str.get(R.string.lic_apache), str.get(R.string.lic_material)));
        items.add(SettingsItem.info("AndroidX RecyclerView", str.get(R.string.lic_apache),
                str.get(R.string.lic_androidx)));
        items.add(SettingsItem.info("AndroidX DynamicAnimation", str.get(R.string.lic_apache),
                str.get(R.string.lic_androidx)));
        return new SettingsPage(LICENCES, str.get(R.string.su_licences), R.drawable.ic_about,
                str.get(R.string.su_licences_about), items);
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
            case Config.SCREENSAVER_SOURCE:
                PhotoSource current = PhotoSources.of(c);
                for (PhotoSource p : PhotoSources.ALL) items.add(option(key, p.label(), p.id(), p == current));
                return choicePage(key, R.string.hs_photo_source, R.drawable.ic_screensaver,
                        R.string.hs_photo_source_about, items);
            case Config.IDLE_SCREENSAVER_MINUTES:
                for (int v : withCurrent(IDLE_TIMES, c.idleScreensaverMinutes)) {
                    items.add(option(key, minutes(v, str), v, v == c.idleScreensaverMinutes));
                }
                return choicePage(key, R.string.hs_idle, R.drawable.ic_screensaver, R.string.hs_idle_about, items);
            case Config.LIVE_TV_PACKAGE:
                String tv = c.liveTvPackage;
                items.add(option(key, str.get(R.string.hs_none), "", tv.isEmpty()));
                for (String pkg : s.names.keySet()) items.add(option(key, s.label(pkg), pkg, pkg.equals(tv)));
                if (!tv.isEmpty() && !s.names.containsKey(tv)) items.add(option(key, tv, tv, true));
                return choicePage(key, R.string.hs_live_tv_app, R.drawable.ic_livetv, R.string.hs_live_tv_app_about, items);
            case Config.PERFORMANCE:
                return presets();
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

    SettingsItem toggle(String key, int title, boolean on, int about) {
        return SettingsItem.toggle(key, str.get(title), onOff(on), str.get(about), () -> host.set(key, !on));
    }

    String onOff(boolean on) {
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

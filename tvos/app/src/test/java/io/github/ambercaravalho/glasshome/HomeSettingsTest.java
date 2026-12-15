package io.github.ambercaravalho.glasshome;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import io.github.ambercaravalho.glasshome.connectors.StremioConnector;
import io.github.ambercaravalho.glasshome.connectors.listenbrainz.ListenBrainzConnector;
import io.github.ambercaravalho.glasshome.connectors.livetv.Lineup;
import io.github.ambercaravalho.glasshome.connectors.livetv.LiveTvConnector;
import io.github.ambercaravalho.glasshome.connectors.youtube.YouTubeConnector;

import org.junit.Test;

import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class HomeSettingsTest {
    static final HomeSettings.Strings STRINGS = new HomeSettings.Strings() {
        @Override
        public String get(int res, Object... args) {
            return res == R.string.hs_never ? "Never" : res + Arrays.toString(args);
        }

        @Override
        public String plural(int res, int count) {
            String unit = res == R.plurals.hs_days ? "d" : res == R.plurals.hs_hours ? "h" : "m";
            return count + unit;
        }
    };

    /** Records what the rows ask for. */
    static final class Recorder implements HomeSettings.Host {
        final List<String> calls = new ArrayList<>();

        @Override
        public void set(String key, Object value) {
            calls.add("set " + key + "=" + value);
        }

        @Override
        public void setList(String key, List<String> values) {
            calls.add("list " + key + "=" + values);
        }

        @Override
        public void setYouTubeList(String key, List<String> values) {
            calls.add("youtube " + key + "=" + values);
        }

        @Override
        public void setListenBrainzUser(String user) {
            calls.add("listenbrainz " + user);
        }

        @Override
        public void setLiveTvPostalCode(String code) {
            calls.add("postal " + code);
        }

        @Override
        public void setLiveTvLineup(Lineup lineup) {
            calls.add("lineup " + (lineup == null ? null : lineup.headend));
        }

        @Override
        public void requestTvListings() {
            calls.add("tv listings");
        }

        @Override
        public void findProviders() {
            calls.add("providers");
        }

        @Override
        public void requestLocation() {
            calls.add("location");
        }

        @Override
        public void allowNowPlaying() {
            calls.add("now playing");
        }

        @Override
        public void finishSetup() {
            calls.add("finish");
        }

        @Override
        public void setKey(String sourceId, String key) {
            calls.add("key " + sourceId + "=" + key);
        }

        @Override
        public void setLabel(String pkg, String name) {
            calls.add("label " + pkg + "=" + name);
        }

        @Override
        public void setHidden(String pkg, boolean hidden) {
            calls.add("hidden " + pkg + "=" + hidden);
        }

        @Override
        public void setShelfConnector(String pkg, String id) {
            calls.add("shelf " + pkg + "=" + id);
        }

        @Override
        public void setPerformance(String preset) {
            calls.add("performance " + preset);
        }

        @Override
        public void startSignIn(String id) {
            calls.add("signin " + id);
        }

        @Override
        public void signOut(String id) {
            calls.add("signout " + id);
        }

        @Override
        public void resetAll() {
            calls.add("reset");
        }

        @Override
        public void checkUpdates() {
            calls.add("check");
        }

        @Override
        public void installUpdate() {
            calls.add("install");
        }

        @Override
        public void allowInstalls() {
            calls.add("allow");
        }

        @Override
        public void showReleaseNotes() {
            calls.add("notes");
        }

        @Override
        public void startScreensaver() {
            calls.add("screensaver");
        }

        @Override
        public void back() {
            calls.add("back");
        }
    }

    private static HomeSettings settings(String json, Recorder host) {
        return settings(json, host, new HashSet<>());
    }

    private static HomeSettings settings(String json, Recorder host, Set<String> keyed) {
        return settings(json, host, keyed, Performance.Device.CAPABLE);
    }

    private static HomeSettings settings(String json, Recorder host, Set<String> keyed, Performance.Device device) {
        return settings(json, host, keyed, device, Collections.emptyMap(), null);
    }

    private static HomeSettings settings(String json, Recorder host, Set<String> keyed, Performance.Device device,
                                         Map<String, String> accounts, HomeSettings.SignIn signIn) {
        return settings(json, host, keyed, device, accounts, signIn, false);
    }

    /** With {@code media}, TizenTube and Spotify are installed too. */
    private static HomeSettings settings(String json, Recorder host, Set<String> keyed, Performance.Device device,
                                         Map<String, String> accounts, HomeSettings.SignIn signIn, boolean media) {
        Map<String, String> names = new LinkedHashMap<>();
        names.put("com.example.alpha", "Alpha");
        names.put("com.example.beta", "Beta");
        names.put(StremioConnector.ORIGIN, "Stremio");
        if (media) {
            names.put(YouTubeConnector.TIZENTUBE, "TizenTube");
            names.put(ListenBrainzConnector.SPOTIFY, "Spotify");
        }
        Set<String> hidden = new HashSet<>(Arrays.asList("com.example.beta"));
        return new HomeSettings(new HomeSettings.State(Config.parse(json, Config.defaults()), names, hidden, keyed,
                device, accounts, signIn), STRINGS, host);
    }

    private static final File QR = new File("github.png");

    private static Updates.Release release(String version, String notes) {
        String tag = "v" + version, apk = Updates.apkName(version);
        return new Updates.Release(tag, version, notes, Updates.assetUrl(tag, apk),
                Updates.assetUrl(tag, apk + ".sha256"), 1000);
    }

    /** glasshome 1.4.1 (8), with {@code latest} from GitHub. */
    private static HomeSettings.UpdateState update(Updates.Release latest, boolean canInstall, boolean canAllow,
                                                   HomeSettings.UpdateState.Status status) {
        return new HomeSettings.UpdateState("1.4.1", 8, latest, "Dec 7", canInstall, canAllow, QR, status, 42, 0);
    }

    private static HomeSettings updates(String json, HomeSettings.UpdateState u, Recorder host) {
        return new HomeSettings(new HomeSettings.State(Config.parse(json, Config.defaults()), Collections.emptyMap(),
                new HashSet<>(), new HashSet<>(), Performance.Device.CAPABLE, Collections.emptyMap(), null, u),
                STRINGS, host);
    }

    private static SettingsItem titled(SettingsPage page, String title) {
        for (SettingsItem i : page.items) if (title.equals(i.title)) return i;
        return null;
    }

    private static HomeSettings account(Map<String, String> accounts, HomeSettings.SignIn signIn, Recorder host) {
        return settings("{}", host, new HashSet<>(), Performance.Device.CAPABLE, accounts, signIn);
    }

    private static SettingsItem item(SettingsPage page, String key) {
        for (SettingsItem i : page.items) if (key.equals(i.key)) return i;
        return null;
    }

    @Test
    public void nowPlayingAccessSaysWhetherItIsAllowedAndHowToAllowIt() {
        for (HomeSettings.LiveTvState.Access a : HomeSettings.LiveTvState.Access.values()) {
            Recorder host = new Recorder();
            HomeSettings s = new HomeSettings(new HomeSettings.State(Config.parse("{}", Config.defaults()),
                    Collections.emptyMap(), new HashSet<>(), new HashSet<>(), Performance.Device.CAPABLE,
                    Collections.emptyMap(), null, HomeSettings.UpdateState.NONE, HomeSettings.LiveTvState.NONE,
                    HomeSettings.LiveTvState.Access.ALLOWED, a), STRINGS, host);
            SettingsItem row = titled(s.page(HomeSettings.HOME_SCREEN), R.string.hs_now_playing_access + "[]");
            assertNotNull(row);
            boolean allowed = a == HomeSettings.LiveTvState.Access.ALLOWED;
            assertEquals((allowed ? R.string.hs_lt_allowed : R.string.hs_lt_not_allowed) + "[]", row.value);
            int about = a == HomeSettings.LiveTvState.Access.BLOCKED ? R.string.hs_now_playing_access_adb
                    : R.string.hs_now_playing_access_about;
            assertEquals(about + "[]", row.description);
            row.action.run();
            assertEquals(Collections.singletonList("now playing"), host.calls);
        }
    }

    @Test
    public void formatsMinutes() {
        assertEquals("Never", HomeSettings.minutes(0, STRINGS));
        assertEquals("1m", HomeSettings.minutes(1, STRINGS));
        assertEquals("45m", HomeSettings.minutes(45, STRINGS));
        assertEquals("1h", HomeSettings.minutes(60, STRINGS));
        assertEquals("2h", HomeSettings.minutes(120, STRINGS));
        assertEquals("90m", HomeSettings.minutes(90, STRINGS));
        assertEquals("1d", HomeSettings.minutes(1440, STRINGS));
    }

    @Test
    public void addsAHandEditedValueInOrder() {
        assertArrayEquals(new int[] {0, 15, 30, 45}, HomeSettings.withCurrent(new int[] {0, 15, 30, 45}, 30));
        assertArrayEquals(new int[] {0, 15, 20, 30}, HomeSettings.withCurrent(new int[] {0, 15, 30}, 20));
        assertArrayEquals(new int[] {0, 15, 30, 120}, HomeSettings.withCurrent(new int[] {0, 15, 30}, 120));
    }

    private static HomeSettings youtube(String json, Recorder host) {
        return settings(json, host, new HashSet<>(), Performance.Device.CAPABLE, Collections.emptyMap(), null, true);
    }

    /** Every page reachable from Home Settings' first page, adding the keys of their rows to {@code keys}. */
    private static Set<String> walk(HomeSettings s, Set<String> keys) {
        Set<String> seen = new HashSet<>();
        Deque<String> todo = new ArrayDeque<>(Arrays.asList(HomeSettings.ROOT));
        while (!todo.isEmpty()) {
            String id = todo.pop();
            if (!seen.add(id)) continue;
            SettingsPage page = s.page(id);
            assertNotNull("no page " + id, page);
            for (SettingsItem i : page.items) {
                if (i.key != null) keys.add(i.key);
                if (i.target != null) todo.push(i.target);
            }
        }
        return seen;
    }

    @Test
    public void everySettingHasARow() {
        Set<String> keys = new HashSet<>();
        Set<String> seen = walk(youtube("{}", new Recorder()), keys);
        walk(liveTv(ZIP, new Recorder(), HomeSettings.LiveTvState.NONE), keys);
        for (String key : Config.KEYS) {
            if (key.equals(Config.APPS_ORDER) || key.equals(Config.HIDDEN_APPS)) continue;
            assertTrue("no row for " + key, keys.contains(key));
        }
        assertTrue(seen.contains(HomeSettings.APP + "com.example.alpha"));
        assertTrue(seen.contains(HomeSettings.NAME + "com.example.beta"));
        assertTrue(seen.contains(HomeSettings.SIGN_IN + StremioConnector.ID));
    }

    @Test
    public void checksTheCurrentChoiceIncludingAHandEditedOne() {
        SettingsPage page = settings("{\"grid_dim\":50}", new Recorder()).page(HomeSettings.CHOICE + Config.GRID_DIM);
        int checked = 0;
        String title = null;
        for (SettingsItem i : page.items) {
            if (i.checked) {
                checked++;
                title = i.title;
            }
        }
        assertEquals(1, checked);
        assertEquals(R.string.hs_percent + "[50]", title);
        assertEquals(HomeSettings.GRID_DIMS.length + 1, page.items.size());
    }

    @Test
    public void listsAnUnknownLiveTvApp() {
        SettingsPage page = settings("{\"live_tv_package\":\"com.example.tuner\"}", new Recorder())
                .page(HomeSettings.CHOICE + Config.LIVE_TV_PACKAGE);
        SettingsItem last = page.items.get(page.items.size() - 1);
        assertEquals("com.example.tuner", last.title);
        assertTrue(last.checked);
        assertEquals(5, page.items.size());
    }

    @Test
    public void rowsCallTheHost() {
        Recorder host = new Recorder();
        HomeSettings s = settings("{\"inputs_pill\":true}", host);
        item(s.page(HomeSettings.HOME_SCREEN), Config.INPUTS_PILL).action.run();
        s.page(HomeSettings.CHOICE + Config.IDLE_SCREENSAVER_MINUTES).items.get(2).action.run();
        item(s.page(HomeSettings.APP + "com.example.beta"), Config.HIDDEN_APPS).action.run();
        s.page(HomeSettings.NAME + "com.example.alpha").field.save.accept(" Alpha ");
        s.page(HomeSettings.NAME + "com.example.beta").field.save.accept("Bee");
        assertEquals(Arrays.asList("set inputs_pill=false", "set idle_screensaver_minutes=3", "back",
                "hidden com.example.beta=false", "label com.example.alpha=null", "back",
                "label com.example.beta=Bee", "back"), host.calls);
    }

    @Test
    public void aRemovedAppHasNoPage() {
        HomeSettings s = settings("{}", new Recorder());
        assertNull(s.page(HomeSettings.APP + "com.example.gone"));
        assertNull(s.page(HomeSettings.NAME + "com.example.gone"));
        assertNull(s.page(HomeSettings.SHELF + "com.example.gone"));
        assertNull(s.page(HomeSettings.ACCOUNT + "gone"));
        assertNull(s.page(HomeSettings.SIGN_IN + "gone"));
        assertNull(s.page("nonsense"));
    }

    @Test
    public void topShelfOffersThePictureAndEachConnector() {
        Recorder host = new Recorder();
        HomeSettings s = settings("{}", host);
        SettingsItem alpha = item(s.page(HomeSettings.APP + "com.example.alpha"), Config.SHELF_CONNECTORS);
        assertEquals(R.string.hs_shelf_picture + "[]", alpha.value);
        assertEquals(1, s.page(alpha.target).items.size());

        SettingsItem row = item(s.page(HomeSettings.APP + StremioConnector.ORIGIN), Config.SHELF_CONNECTORS);
        assertNotNull(row);
        assertEquals("Stremio", row.value);
        assertEquals(HomeSettings.SHELF + StremioConnector.ORIGIN, row.target);
        SettingsPage page = s.page(row.target);
        assertEquals(2, page.items.size());
        assertTrue(!page.items.get(0).checked && page.items.get(1).checked);
        page.items.get(0).action.run();
        page.items.get(1).action.run();
        assertEquals(Arrays.asList("shelf app.stremioorigin.tv=null", "back", "shelf app.stremioorigin.tv=stremio",
                "back"), host.calls);
    }

    @Test
    public void anAppWithAnAccountLinksToIt() {
        SettingsItem none = null;
        for (SettingsItem i : settings("{}", new Recorder()).page(HomeSettings.APP + "com.example.alpha").items) {
            if (i.target != null && i.target.startsWith(HomeSettings.ACCOUNT)) none = i;
        }
        assertNull(none);

        SettingsPage app = settings("{}", new Recorder()).page(HomeSettings.APP + StremioConnector.ORIGIN);
        SettingsItem row = app.items.get(app.items.size() - 1);
        assertEquals(HomeSettings.ACCOUNT + StremioConnector.ID, row.target);
        assertEquals(R.string.hs_not_signed_in + "[]", row.value);
        SettingsPage signedIn = account(Collections.singletonMap(StremioConnector.ID, "me@example.com"), null,
                new Recorder()).page(HomeSettings.APP + StremioConnector.ORIGIN);
        assertEquals(R.string.hs_signed_in + "[]", signedIn.items.get(signedIn.items.size() - 1).value);

        SettingsPage picture = settings("{\"shelf_connectors\":{}}", new Recorder())
                .page(HomeSettings.APP + StremioConnector.ORIGIN);
        for (SettingsItem i : picture.items) assertTrue(i.target == null || !i.target.startsWith(HomeSettings.ACCOUNT));
    }

    @Test
    public void signedOutOffersSignInWithACode() {
        Recorder host = new Recorder();
        HomeSettings s = account(Collections.emptyMap(), null, host);
        SettingsPage page = s.page(HomeSettings.ACCOUNT + StremioConnector.ID);
        assertEquals(1, page.items.size());
        assertEquals(HomeSettings.SIGN_IN + StremioConnector.ID, page.items.get(0).target);

        SettingsPage starting = s.page(HomeSettings.SIGN_IN + StremioConnector.ID);
        assertEquals(R.string.hs_sign_in_starting + "[]", starting.description);
        assertNull(starting.picture);
        starting.items.get(0).action.run();
        assertEquals(Arrays.asList("signin stremio"), host.calls);

        File qr = new File("qr-1.png");
        SettingsPage waiting = account(Collections.emptyMap(), new HomeSettings.SignIn(StremioConnector.ID,
                HomeSettings.SignIn.Status.WAITING, "S449", "https://link.stremio.com", qr), host)
                .page(HomeSettings.SIGN_IN + StremioConnector.ID);
        assertEquals(R.string.hs_sign_in_waiting + "[link.stremio.com, S449]", waiting.description);
        assertEquals(qr, waiting.picture);

        SettingsPage expired = account(Collections.emptyMap(), new HomeSettings.SignIn(StremioConnector.ID,
                HomeSettings.SignIn.Status.EXPIRED, null, null, null), host)
                .page(HomeSettings.SIGN_IN + StremioConnector.ID);
        assertEquals(R.string.hs_sign_in_expired + "[]", expired.description);
        assertNull(expired.picture);
    }

    @Test
    public void setUpAgainSitsAboveReset() {
        List<SettingsItem> root = settings("{}", new Recorder()).page(HomeSettings.ROOT).items;
        SettingsItem again = root.get(root.size() - 2);
        assertEquals(R.string.st_set_up_again + "[]", again.title);
        assertEquals(Setup.WELCOME, again.target);
        assertEquals(HomeSettings.RESET, root.get(root.size() - 1).target);
    }

    @Test
    public void resetConfirmsThenResetsEverything() {
        Recorder host = new Recorder();
        SettingsPage page = settings("{}", host).page(HomeSettings.RESET);
        assertEquals(2, page.items.size());
        page.items.get(1).action.run();
        page.items.get(0).action.run();
        assertEquals(Arrays.asList("back", "reset", "back"), host.calls);
    }

    @Test
    public void signedInShowsWhoAndSignsOut() {
        Recorder host = new Recorder();
        HomeSettings s = account(Collections.singletonMap(StremioConnector.ID, "me@example.com"), null, host);
        SettingsPage page = s.page(HomeSettings.ACCOUNT + StremioConnector.ID);
        assertEquals(R.string.hs_signed_in_as + "[me@example.com]", page.description);
        assertEquals(1, page.items.size());
        page.items.get(0).action.run();
        assertEquals(Arrays.asList("signout stremio"), host.calls);
        assertNull(s.page(HomeSettings.SIGN_IN + StremioConnector.ID));

        SettingsPage unnamed = account(Collections.singletonMap(StremioConnector.ID, ""), null, host)
                .page(HomeSettings.ACCOUNT + StremioConnector.ID);
        assertEquals(R.string.hs_signed_in_to + "[Stremio]", unnamed.description);
    }

    @Test
    public void photoSourceListsEverySourceAndSetsTheChosenOne() {
        Recorder host = new Recorder();
        HomeSettings s = settings("{}", host);
        SettingsItem row = item(s.page(HomeSettings.SCREENSAVER), Config.SCREENSAVER_SOURCE);
        assertEquals("Wikimedia Commons", row.value);
        SettingsPage page = s.page(row.target);
        assertEquals(PhotoSources.ALL.size(), page.items.size());
        assertTrue(page.items.get(0).checked);
        page.items.get(2).action.run();
        assertEquals(Arrays.asList("set screensaver_source=nasa", "back"), host.calls);
    }

    @Test
    public void categoriesToggleButKeepOneOn() {
        Recorder host = new Recorder();
        HomeSettings s = settings("{\"screensaver_source\":\"nasa\",\"screensaver_categories\":"
                + "[\"nasa/aurora\",\"wikimedia/coasts\"]}", host);
        SettingsItem row = item(s.page(HomeSettings.SCREENSAVER), Config.SCREENSAVER_CATEGORIES);
        assertEquals("Aurora", row.value);
        SettingsPage page = s.page(HomeSettings.CATEGORIES);
        PhotoSource nasa = PhotoSources.byId("nasa");
        assertEquals(nasa.categories().size(), page.items.size());
        int aurora = nasa.categories().indexOf(PhotoSources.chosen(Arrays.asList("nasa/aurora"), nasa).get(0));
        page.items.get(aurora).action.run();
        page.items.get(0).action.run();
        assertEquals(Arrays.asList("list screensaver_categories=[wikimedia/coasts, nasa/earth, nasa/aurora]"),
                host.calls);
    }

    @Test
    public void unsplashAsksForItsKey() {
        Recorder host = new Recorder();
        HomeSettings none = settings("{}", host);
        assertNull(none.page(HomeSettings.KEY + "wikimedia"));
        for (SettingsItem i : none.page(HomeSettings.SCREENSAVER).items) {
            assertTrue(i.target == null || !i.target.startsWith(HomeSettings.KEY));
        }

        HomeSettings s = settings("{\"screensaver_source\":\"unsplash\"}", host);
        SettingsItem row = null;
        for (SettingsItem i : s.page(HomeSettings.SCREENSAVER).items) {
            if ((HomeSettings.KEY + "unsplash").equals(i.target)) row = i;
        }
        assertNotNull(row);
        assertEquals(R.string.hs_key_not_set + "[]", row.value);
        SettingsPage page = s.page(row.target);
        assertTrue(page.field.code);
        assertEquals("", page.field.initial);
        assertTrue(page.items.isEmpty());
        page.field.save.accept("  abc123  ");
        page.field.save.accept(" ");

        SettingsPage keyed = settings("{\"screensaver_source\":\"unsplash\"}", host,
                new HashSet<>(Arrays.asList("unsplash"))).page(row.target);
        keyed.items.get(0).action.run();
        assertEquals(Arrays.asList("key unsplash=abc123", "back", "back", "key unsplash=null", "back"), host.calls);
    }

    @Test
    public void performanceShowsWhatAutomaticPickedAndSetsAPreset() {
        Recorder host = new Recorder();
        HomeSettings s = settings("{}", host, new HashSet<>(), new Performance.Device(1450, false, 192));
        SettingsPage page = s.page(HomeSettings.PERFORMANCE);
        String reduced = R.string.hs_preset_reduced + "[]";
        assertEquals(R.string.hs_preset_auto_is + "[" + reduced + "]", item(page, Config.PERFORMANCE).value);
        assertEquals(R.string.hs_on + "[]", item(page, Config.ANIMATIONS).value);
        assertEquals(R.string.hs_off + "[]", item(page, Config.GLASS_EFFECTS).value);
        assertEquals(R.string.hs_off + "[]", item(page, Config.SCREENSAVER_MOTION).value);
        item(page, Config.GLASS_EFFECTS).action.run();

        SettingsPage presets = s.page(HomeSettings.CHOICE + Config.PERFORMANCE);
        assertEquals(Performance.Preset.values().length, presets.items.size());
        assertTrue(presets.items.get(0).checked);
        assertEquals(R.string.hs_preset_auto_is + "[" + reduced + "]", presets.items.get(0).title);
        presets.items.get(3).action.run();
        assertEquals(Arrays.asList("set glass_effects=true", "performance minimal", "back"), host.calls);
    }

    @Test
    public void aSwitchThatDiffersFromThePresetIsCustom() {
        SettingsPage page = settings("{\"performance\":\"full\",\"animations\":false}", new Recorder())
                .page(HomeSettings.PERFORMANCE);
        assertEquals(R.string.hs_preset_custom + "[]", item(page, Config.PERFORMANCE).value);
        assertEquals(R.string.hs_off + "[]", item(page, Config.ANIMATIONS).value);
        SettingsPage plain = settings("{\"performance\":\"full\"}", new Recorder()).page(HomeSettings.PERFORMANCE);
        assertEquals(R.string.hs_preset_full + "[]", item(plain, Config.PERFORMANCE).value);
    }

    @Test
    public void aboutShowsTheVersionAndItsPages() {
        HomeSettings s = updates("{}", update(null, true, true, HomeSettings.UpdateState.Status.IDLE), new Recorder());
        SettingsItem about = titled(s.page(HomeSettings.ROOT), R.string.hs_about + "[]");
        assertNotNull(about);
        assertEquals(HomeSettings.ABOUT, about.target);
        assertNull(about.value);
        SettingsPage page = s.page(HomeSettings.ABOUT);
        assertEquals(SettingsItem.Kind.INFO, page.items.get(0).kind);
        assertEquals(R.string.hs_version_value + "[1.4.1, 8]", page.items.get(0).value);
        assertEquals(HomeSettings.UPDATE, page.items.get(1).target);
        assertNull(page.items.get(1).value);
        assertNull(page.items.get(1).picture);
        SettingsItem github = page.items.get(2);
        assertEquals(R.string.su_github + "[]", github.title);
        assertEquals(SettingsItem.Kind.INFO, github.kind);
        assertNull(github.target);
        assertNull(github.action);
        assertEquals(QR, github.picture);
        assertEquals(R.string.su_github_page + "[github.com/ambercaravalho/glasshome]", github.description);
        assertNull(s.page("github"));
        assertEquals(HomeSettings.LICENCES, page.items.get(3).target);

        SettingsPage licences = s.page(HomeSettings.LICENCES);
        assertEquals(5, licences.items.size());
        assertEquals("Material Icons", licences.items.get(2).title);
        for (SettingsItem i : licences.items) {
            assertEquals(SettingsItem.Kind.INFO, i.kind);
            assertNotNull(i.value);
            assertNotNull(i.description);
        }
    }

    @Test
    public void anUpdateShowsOnTheWayToItAndOffersToInstall() {
        Recorder host = new Recorder();
        HomeSettings s = updates("{}", update(release("1.4.2", ""), true, true, HomeSettings.UpdateState.Status.IDLE),
                host);
        String available = R.string.hs_update_available + "[]";
        assertEquals(available, titled(s.page(HomeSettings.ROOT), R.string.hs_about + "[]").value);
        assertEquals(available, s.page(HomeSettings.ABOUT).items.get(1).value);
        SettingsPage page = s.page(HomeSettings.UPDATE);
        assertEquals(R.string.su_available + "[1.4.2, 1.4.1]", page.description);
        SettingsItem install = page.items.get(0);
        assertEquals(R.string.su_download_install + "[1.4.2]", install.title);
        install.action.run();
        titled(page, R.string.su_check_now + "[]").action.run();
        item(page, Config.CHECK_UPDATES).action.run();
        assertEquals(Arrays.asList("install", "check", "set check_updates=false"), host.calls);
    }

    @Test
    public void downloadAndInstallOnlyWhenThereIsSomethingNewer() {
        for (String version : new String[] {"1.4.1", "1.4.0"}) {
            SettingsPage page = updates("{}", update(release(version, ""), true, true,
                    HomeSettings.UpdateState.Status.IDLE), new Recorder()).page(HomeSettings.UPDATE);
            assertEquals(R.string.su_check_now + "[]", page.items.get(0).title);
            assertNull(page.items.get(0).description);
            assertEquals(R.string.su_up_to_date_checked + "[1.4.1, Dec 7]", page.description);
        }
        SettingsPage never = updates("{}", update(null, true, true, HomeSettings.UpdateState.Status.IDLE),
                new Recorder()).page(HomeSettings.UPDATE);
        assertEquals(R.string.su_check_now + "[]", never.items.get(0).title);
        assertNull(titled(never, R.string.su_download_install + "[1.4.2]"));
    }

    @Test
    public void installsWaitForPermissionAndForWorkInProgress() {
        Recorder host = new Recorder();
        Updates.Release r = release("1.4.2", "");
        SettingsPage allow = updates("{}", update(r, false, true, HomeSettings.UpdateState.Status.IDLE), host)
                .page(HomeSettings.UPDATE);
        assertEquals(R.string.su_allow + "[]", allow.items.get(0).title);
        allow.items.get(0).action.run();
        assertEquals(Arrays.asList("allow"), host.calls);

        SettingsPage adb = updates("{}", update(r, false, false, HomeSettings.UpdateState.Status.IDLE), host)
                .page(HomeSettings.UPDATE);
        assertEquals(SettingsItem.Kind.INFO, adb.items.get(0).kind);
        assertEquals(R.string.su_allow_adb + "[]", adb.items.get(0).description);

        SettingsPage downloading = updates("{}", update(r, true, true, HomeSettings.UpdateState.Status.DOWNLOADING),
                host).page(HomeSettings.UPDATE);
        assertEquals(R.string.su_downloading + "[1.4.2, 42]", downloading.description);
        assertEquals(R.string.su_check_now + "[]", downloading.items.get(0).title);
        for (SettingsItem i : downloading.items) assertNull(i.description);

        HomeSettings.UpdateState failed = update(r, true, true, HomeSettings.UpdateState.Status.IDLE)
                .with(HomeSettings.UpdateState.Status.FAILED, 0, R.string.su_failed_other_key);
        SettingsPage refused = updates("{}", failed, host).page(HomeSettings.UPDATE);
        assertEquals(R.string.su_failed_other_key + "[]", refused.description);
        assertEquals(R.string.su_download_install + "[1.4.2]", refused.items.get(0).title);
    }

    @Test
    public void checkNowSaysWhenThereIsNothingNewer() {
        Recorder host = new Recorder();
        SettingsPage page = updates("{}", update(release("1.4.1", ""), true, true,
                HomeSettings.UpdateState.Status.CHECKED), host).page(HomeSettings.UPDATE);
        assertEquals(R.string.su_up_to_date_now + "[1.4.1]", page.description);
        for (SettingsItem i : page.items) assertNull(i.title, i.description);
        titled(page, R.string.su_check_now + "[]").action.run();
        assertEquals(Arrays.asList("check"), host.calls);
        HomeSettings.UpdateState checked = update(release("1.4.1", ""), true, true,
                HomeSettings.UpdateState.Status.CHECKED);
        assertFalse(checked.busy());

        SettingsPage newer = updates("{}", update(release("1.4.2", ""), true, true,
                HomeSettings.UpdateState.Status.CHECKED), host).page(HomeSettings.UPDATE);
        assertEquals(R.string.su_available + "[1.4.2, 1.4.1]", newer.description);
    }

    @Test
    public void releaseNotesOpenFromTheirRow() {
        Recorder host = new Recorder();
        SettingsPage page = updates("{\"check_updates\":false}", update(release("1.4.2",
                "Faster.\n\n### Added\n\n- **About.** A page.\n\n### Install\n\n- Use the script."), true, true,
                HomeSettings.UpdateState.Status.IDLE), host).page(HomeSettings.UPDATE);
        assertEquals(R.string.hs_off + "[]", item(page, Config.CHECK_UPDATES).value);
        SettingsItem notes = page.items.get(page.items.size() - 1);
        assertEquals(R.string.su_release_notes + "[]", notes.title);
        assertEquals("1.4.2", notes.value);
        assertEquals(SettingsItem.Kind.ACTION, notes.kind);
        notes.action.run();
        assertEquals(Arrays.asList("notes"), host.calls);
        for (SettingsItem i : page.items) assertFalse(i.title, i.title.contains("About."));

        SettingsPage none = updates("{}", update(release("1.4.2", "### Install\n\n- Use the script."), true, true,
                HomeSettings.UpdateState.Status.IDLE), host).page(HomeSettings.UPDATE);
        assertNull(titled(none, R.string.su_release_notes + "[]"));
        SettingsPage never = updates("{}", update(null, true, true, HomeSettings.UpdateState.Status.IDLE), host)
                .page(HomeSettings.UPDATE);
        assertNull(titled(never, R.string.su_release_notes + "[]"));
    }

    @Test
    public void topShelfChecksTheChosenConnector() {
        HomeSettings s = settings("{\"shelf_connectors\":{}}", new Recorder());
        assertEquals(R.string.hs_shelf_picture + "[]",
                item(s.page(HomeSettings.APP + StremioConnector.ORIGIN), Config.SHELF_CONNECTORS).value);
        SettingsPage page = s.page(HomeSettings.SHELF + StremioConnector.ORIGIN);
        assertTrue(page.items.get(0).checked && !page.items.get(1).checked);
    }

    @Test
    public void aYouTubeAppHasItsChannelsTopicsAndTrending() {
        SettingsPage app = youtube("{}", new Recorder()).page(HomeSettings.APP + YouTubeConnector.TIZENTUBE);
        assertEquals("YouTube", item(app, Config.SHELF_CONNECTORS).value);
        assertEquals(R.string.hs_none + "[]", item(app, Config.YOUTUBE_CHANNELS).value);
        assertEquals(HomeSettings.YT_LIST + Config.YOUTUBE_CHANNELS, item(app, Config.YOUTUBE_CHANNELS).target);
        assertEquals(HomeSettings.YT_LIST + Config.YOUTUBE_TOPICS, item(app, Config.YOUTUBE_TOPICS).target);
        assertEquals(R.string.hs_on + "[]", item(app, Config.YOUTUBE_TRENDING).value);
        assertNull(item(settings("{}", new Recorder()).page(HomeSettings.APP + StremioConnector.ORIGIN),
                Config.YOUTUBE_CHANNELS));

        SettingsPage set = youtube("{\"youtube_channels\":[\"@a1x\",\"@b2y\"],\"youtube_trending\":false}",
                new Recorder()).page(HomeSettings.APP + YouTubeConnector.TIZENTUBE);
        assertEquals("2m", item(set, Config.YOUTUBE_CHANNELS).value);
        assertEquals(R.string.hs_off + "[]", item(set, Config.YOUTUBE_TRENDING).value);
        assertNull(youtube("{}", new Recorder()).page(HomeSettings.YT_LIST + "nonsense"));
        assertNull(youtube("{}", new Recorder()).page(HomeSettings.YT_ADD + "nonsense"));
    }

    @Test
    public void addsAndRemovesYouTubeChannelsAndTopics() {
        Recorder host = new Recorder();
        HomeSettings s = youtube("{\"youtube_channels\":[\"@a1x\"],\"youtube_topics\":[\"Jazz\"]}", host);
        SettingsPage channels = s.page(HomeSettings.YT_LIST + Config.YOUTUBE_CHANNELS);
        assertEquals(HomeSettings.YT_ADD + Config.YOUTUBE_CHANNELS, channels.items.get(0).target);
        assertEquals("@a1x", channels.items.get(1).title);
        channels.items.get(1).action.run();

        SettingsPage add = s.page(HomeSettings.YT_ADD + Config.YOUTUBE_CHANNELS);
        assertTrue(add.field.code);
        add.field.save.accept("https://www.youtube.com/@b2y/videos");
        add.field.save.accept("@A1X");
        add.field.save.accept("not a channel");
        s.page(HomeSettings.YT_ADD + Config.YOUTUBE_TOPICS).field.save.accept("  F1   highlights ");
        s.page(HomeSettings.YT_LIST + Config.YOUTUBE_TOPICS).items.get(1).action.run();
        item(s.page(HomeSettings.APP + YouTubeConnector.TIZENTUBE), Config.YOUTUBE_TRENDING).action.run();
        assertEquals(Arrays.asList("youtube youtube_channels=[]", "youtube youtube_channels=[@a1x, @b2y]", "back",
                "back", "back", "youtube youtube_topics=[Jazz, F1 highlights]", "back", "youtube youtube_topics=[]",
                "set youtube_trending=false"), host.calls);

        StringBuilder full = new StringBuilder("{\"youtube_topics\":[");
        for (int i = 0; i < Config.MAX_YOUTUBE_TOPICS; i++) full.append(i == 0 ? "" : ",").append("\"t").append(i)
                .append('"');
        SettingsPage topics = youtube(full + "]}", new Recorder()).page(HomeSettings.YT_LIST + Config.YOUTUBE_TOPICS);
        assertEquals(Config.MAX_YOUTUBE_TOPICS, topics.items.size());
        for (SettingsItem i : topics.items) assertNull(i.target);
    }

    @Test
    public void aMusicAppHasTheListenBrainzUsernameOnly() {
        SettingsPage app = youtube("{}", new Recorder()).page(HomeSettings.APP + ListenBrainzConnector.SPOTIFY);
        assertEquals("ListenBrainz", item(app, Config.SHELF_CONNECTORS).value);
        assertEquals(R.string.hs_not_set + "[]", item(app, Config.LISTENBRAINZ_USER).value);
        assertEquals(HomeSettings.LB_USER, item(app, Config.LISTENBRAINZ_USER).target);
        assertNull(item(app, Config.YOUTUBE_CHANNELS));
        assertNull(item(youtube("{}", new Recorder()).page(HomeSettings.APP + YouTubeConnector.TIZENTUBE),
                Config.LISTENBRAINZ_USER));
        assertNull(item(settings("{}", new Recorder()).page(HomeSettings.APP + StremioConnector.ORIGIN),
                Config.LISTENBRAINZ_USER));
        SettingsPage named = youtube("{\"listenbrainz_user\":\"listener\"}", new Recorder())
                .page(HomeSettings.APP + ListenBrainzConnector.SPOTIFY);
        assertEquals("listener", item(named, Config.LISTENBRAINZ_USER).value);
        SettingsPage picture = youtube("{\"shelf_connectors\":{}}", new Recorder())
                .page(HomeSettings.APP + ListenBrainzConnector.SPOTIFY);
        assertNull(item(picture, Config.LISTENBRAINZ_USER));
    }

    @Test
    public void setsAndClearsTheListenBrainzUsername() {
        Recorder host = new Recorder();
        SettingsPage empty = youtube("{}", host).page(HomeSettings.LB_USER);
        assertTrue(empty.items.isEmpty());
        assertEquals("", empty.field.initial);
        assertTrue(empty.field.code);
        empty.field.save.accept(" listener ");

        SettingsPage set = youtube("{\"listenbrainz_user\":\"listener\"}", host).page(HomeSettings.LB_USER);
        assertEquals("listener", set.field.initial);
        assertEquals(1, set.items.size());
        set.items.get(0).action.run();
        assertEquals(Arrays.asList("listenbrainz  listener ", "back", "listenbrainz null", "back"), host.calls);
    }

    private static final String LIVE_TV = LiveTvConnector.PACKAGES.get(0);
    private static final String ZIP = "{\"live_tv_postal_code\":\"10001\"}";
    private static final Lineup CABLE = new Lineup("10001", "NY31519", "X", "Spectrum");

    /** The TV's Live TV app installed, with {@code liveTv} as the activity has it. */
    private static HomeSettings liveTv(String json, Recorder host, HomeSettings.LiveTvState liveTv) {
        Map<String, String> names = new LinkedHashMap<>();
        names.put(LIVE_TV, "Live TV");
        names.put(ListenBrainzConnector.SPOTIFY, "Spotify");
        return new HomeSettings(new HomeSettings.State(Config.parse(json, Config.defaults()), names, new HashSet<>(),
                new HashSet<>(), Performance.Device.CAPABLE, Collections.emptyMap(), null,
                HomeSettings.UpdateState.NONE, liveTv), STRINGS, host);
    }

    private static HomeSettings.LiveTvState found(String postal, Lineup... providers) {
        return HomeSettings.LiveTvState.NONE.withAccess(HomeSettings.LiveTvState.Access.ALLOWED)
                .withLookup(HomeSettings.LiveTvState.Lookup.FOUND, postal, Arrays.asList(providers));
    }

    @Test
    public void theLiveTvAppHasChannelAccessThePostalCodeAndTheProvider() {
        Recorder host = new Recorder();
        String access = R.string.hs_lt_access + "[]";
        SettingsPage ask = liveTv("{}", host, HomeSettings.LiveTvState.NONE).page(HomeSettings.APP + LIVE_TV);
        assertEquals("Live TV", item(ask, Config.SHELF_CONNECTORS).value);
        SettingsItem askRow = titled(ask, access);
        assertEquals(SettingsItem.Kind.ACTION, askRow.kind);
        assertEquals(R.string.hs_lt_not_allowed + "[]", askRow.value);
        assertEquals(R.string.hs_lt_access_about + "[]", askRow.description);
        askRow.action.run();
        assertEquals(Collections.singletonList("tv listings"), host.calls);
        assertEquals(R.string.hs_not_set + "[]", item(ask, Config.LIVE_TV_POSTAL_CODE).value);
        assertEquals(HomeSettings.LT_POSTAL, item(ask, Config.LIVE_TV_POSTAL_CODE).target);
        assertNull(item(ask, Config.LIVE_TV_LINEUP));

        SettingsItem blocked = titled(liveTv("{}", host, HomeSettings.LiveTvState.NONE.withAccess(
                HomeSettings.LiveTvState.Access.BLOCKED)).page(HomeSettings.APP + LIVE_TV), access);
        assertEquals(SettingsItem.Kind.ACTION, blocked.kind);
        assertEquals(R.string.hs_lt_access_blocked + "[]", blocked.description);
        SettingsItem allowed = titled(liveTv("{}", host, found("")).page(HomeSettings.APP + LIVE_TV), access);
        assertEquals(SettingsItem.Kind.INFO, allowed.kind);
        assertEquals(R.string.hs_lt_allowed + "[]", allowed.value);

        SettingsPage zip = liveTv(ZIP, host, HomeSettings.LiveTvState.NONE).page(HomeSettings.APP + LIVE_TV);
        assertEquals("10001", item(zip, Config.LIVE_TV_POSTAL_CODE).value);
        assertEquals(R.string.hs_lt_antenna + "[]", item(zip, Config.LIVE_TV_LINEUP).value);
        assertEquals(HomeSettings.LT_PROVIDER, item(zip, Config.LIVE_TV_LINEUP).target);
        String cable = Config.withLiveTvLineup(ZIP, CABLE);
        assertEquals("Spectrum", item(liveTv(cable, host, HomeSettings.LiveTvState.NONE)
                .page(HomeSettings.APP + LIVE_TV), Config.LIVE_TV_LINEUP).value);
        assertNull(titled(liveTv(ZIP, host, HomeSettings.LiveTvState.NONE)
                .page(HomeSettings.APP + ListenBrainzConnector.SPOTIFY), access));
    }

    @Test
    public void setsAndClearsTheLiveTvPostalCode() {
        Recorder host = new Recorder();
        SettingsPage empty = liveTv("{}", host, HomeSettings.LiveTvState.NONE).page(HomeSettings.LT_POSTAL);
        assertTrue(empty.items.isEmpty());
        assertEquals("", empty.field.initial);
        assertTrue(empty.field.code);
        empty.field.save.accept("SW1A 1AA");
        assertTrue(host.calls.isEmpty());
        empty.field.save.accept(" m5v 3l9 ");

        SettingsPage set = liveTv(ZIP, host, HomeSettings.LiveTvState.NONE).page(HomeSettings.LT_POSTAL);
        assertEquals("10001", set.field.initial);
        assertEquals(1, set.items.size());
        set.items.get(0).action.run();
        assertEquals(Arrays.asList("postal  m5v 3l9 ", "back", "postal null", "back"), host.calls);
    }

    @Test
    public void theProviderPageListsWhatTheLookupFound() {
        Recorder host = new Recorder();
        assertNull(liveTv("{}", host, HomeSettings.LiveTvState.NONE).page(HomeSettings.LT_PROVIDER));

        SettingsPage looking = liveTv(ZIP, host, HomeSettings.LiveTvState.NONE).page(HomeSettings.LT_PROVIDER);
        assertEquals(R.string.hs_lt_provider_looking + "[10001]", looking.description);
        assertEquals(1, looking.items.size());
        assertTrue(looking.items.get(0).checked);
        SettingsPage elsewhere = liveTv(ZIP, host, found("10002", CABLE)).page(HomeSettings.LT_PROVIDER);
        assertEquals(R.string.hs_lt_provider_looking + "[10001]", elsewhere.description);

        SettingsPage list = liveTv(ZIP, host, found("10001", Lineup.antenna("10001"), CABLE))
                .page(HomeSettings.LT_PROVIDER);
        assertEquals(R.string.hs_lt_provider_about + "[10001]", list.description);
        assertEquals(2, list.items.size());
        assertEquals(R.string.hs_lt_antenna + "[]", list.items.get(0).title);
        assertTrue(list.items.get(0).checked);
        assertEquals("Spectrum", list.items.get(1).title);
        assertFalse(list.items.get(1).checked);
        list.items.get(1).action.run();
        assertEquals(Arrays.asList("lineup NY31519", "back"), host.calls);

        String chosen = Config.withLiveTvLineup(ZIP, new Lineup("10001", "NY99", "X", "Gone"));
        SettingsPage missing = liveTv(chosen, host, found("10001", Lineup.antenna("10001"), CABLE))
                .page(HomeSettings.LT_PROVIDER);
        assertEquals(3, missing.items.size());
        assertEquals("Gone", missing.items.get(0).title);
        assertTrue(missing.items.get(0).checked);

        host.calls.clear();
        HomeSettings.LiveTvState failed = HomeSettings.LiveTvState.NONE.withLookup(
                HomeSettings.LiveTvState.Lookup.FAILED, "10001", Collections.emptyList());
        SettingsPage retry = liveTv(ZIP, host, failed).page(HomeSettings.LT_PROVIDER);
        assertEquals(R.string.hs_lt_provider_failed + "[10001]", retry.description);
        assertEquals(2, retry.items.size());
        retry.items.get(1).action.run();
        assertEquals(Collections.singletonList("providers"), host.calls);
    }
}

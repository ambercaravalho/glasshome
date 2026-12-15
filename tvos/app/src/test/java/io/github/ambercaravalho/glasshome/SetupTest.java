package io.github.ambercaravalho.glasshome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import io.github.ambercaravalho.glasshome.connectors.StremioConnector;
import io.github.ambercaravalho.glasshome.connectors.listenbrainz.ListenBrainzConnector;
import io.github.ambercaravalho.glasshome.connectors.livetv.LiveTvConnector;

import org.junit.Test;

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

public class SetupTest {
    private static final String LIVE_TV = LiveTvConnector.PACKAGES.get(0);
    private static final HomeSettings.LiveTvState.Access ALLOWED = HomeSettings.LiveTvState.Access.ALLOWED,
            ASK = HomeSettings.LiveTvState.Access.ASK, BLOCKED = HomeSettings.LiveTvState.Access.BLOCKED;

    /** Whether installs are allowed, and whether the TV has the switch for them. */
    private static HomeSettings.UpdateState installs(boolean can, boolean canAllow) {
        return new HomeSettings.UpdateState("1.9.0", 19, null, null, can, canAllow, null,
                HomeSettings.UpdateState.Status.IDLE, 0, 0);
    }

    private static HomeSettings.State state(String json, Map<String, String> names, Set<String> hidden,
                                            HomeSettings.LiveTvState.Access location, HomeSettings.UpdateState u) {
        return new HomeSettings.State(Config.parse(json, Config.defaults()), names, hidden, new HashSet<>(),
                Performance.Device.CAPABLE, Collections.emptyMap(), null, u, HomeSettings.LiveTvState.NONE, location);
    }

    private static Map<String, String> apps(String... pkgs) {
        Map<String, String> names = new LinkedHashMap<>();
        for (String p : pkgs) names.put(p, p.equals(LIVE_TV) ? "Live TV" : p);
        return names;
    }

    /** Alpha, Stremio, Spotify and the Live TV app, with Location to ask for and installs allowed. */
    private static HomeSettings.State everything(String json) {
        return state(json, apps("com.example.alpha", StremioConnector.ORIGIN, ListenBrainzConnector.SPOTIFY, LIVE_TV),
                new HashSet<>(), ASK, installs(true, true));
    }

    private static SettingsPage page(HomeSettings.State s, HomeSettingsTest.Recorder host, String id) {
        return new HomeSettings(s, HomeSettingsTest.STRINGS, host).page(id);
    }

    private static SettingsItem titled(SettingsPage page, int title) {
        for (SettingsItem i : page.items) if ((title + "[]").equals(i.title)) return i;
        return null;
    }

    private static SettingsItem keyed(SettingsPage page, String key) {
        for (SettingsItem i : page.items) if (key.equals(i.key)) return i;
        return null;
    }

    private static SettingsItem last(SettingsPage page) {
        return page.items.get(page.items.size() - 1);
    }

    @Test
    public void everyStepAppliesOnATvThatNeedsThemAll() {
        assertEquals(Setup.ORDER, Setup.steps(everything("{}")));
    }

    @Test
    public void stepsThatDontApplyAreLeftOut() {
        HomeSettings.State plain = state("{}", apps("com.example.alpha"), new HashSet<>(), ALLOWED,
                installs(true, true));
        assertEquals(Arrays.asList(Setup.WELCOME, Setup.SCREENSAVER, Setup.PERFORMANCE, Setup.UPDATES, Setup.DONE),
                Setup.steps(plain));

        HomeSettings.State hidden = state("{}", apps(StremioConnector.ORIGIN), new HashSet<>(
                Collections.singletonList(StremioConnector.ORIGIN)), ALLOWED, installs(true, true));
        assertFalse(Setup.steps(hidden).contains(Setup.SHELF));

        HomeSettings.State noSwitch = state("{}", apps(), new HashSet<>(), ALLOWED, installs(false, false));
        assertFalse(Setup.steps(noSwitch).contains(Setup.ACCESS));
        HomeSettings.State installs = state("{}", apps(), new HashSet<>(), ALLOWED, installs(false, true));
        assertTrue(Setup.steps(installs).contains(Setup.ACCESS));
        assertEquals(Setup.SCREENSAVER, Setup.next(plain, Setup.WELCOME));
        assertEquals(Setup.SCREENSAVER, Setup.next(plain, Setup.ACCESS));
        assertNull(Setup.next(plain, Setup.DONE));
    }

    @Test
    public void continueGoesThroughTheStepsThatApplyToAllSet() {
        for (HomeSettings.State s : Arrays.asList(everything("{}"), state("{}", apps("com.example.alpha"),
                new HashSet<>(), ALLOWED, installs(true, true)))) {
            List<String> seen = new ArrayList<>();
            String id = Setup.WELCOME;
            while (id != null) {
                seen.add(id);
                SettingsPage p = page(s, new HomeSettingsTest.Recorder(), id);
                assertNotNull("no page " + id, p);
                String next = id.equals(Setup.WELCOME) ? p.items.get(0).target : null;
                if (!id.equals(Setup.WELCOME) && !id.equals(Setup.DONE)) {
                    SettingsItem cont = last(p);
                    assertEquals(R.string.st_continue + "[]", cont.title);
                    assertEquals(SettingsItem.Kind.LINK, cont.kind);
                    next = cont.target;
                }
                id = next;
            }
            assertEquals(Setup.steps(s), seen);
        }
    }

    @Test
    public void notNowAndDoneFinishTheSetup() {
        HomeSettingsTest.Recorder host = new HomeSettingsTest.Recorder();
        HomeSettings.State s = everything("{}");
        titled(page(s, host, Setup.WELCOME), R.string.st_not_now).action.run();
        SettingsPage done = page(s, host, Setup.DONE);
        assertEquals(1, done.items.size());
        done.items.get(0).action.run();
        assertEquals(Arrays.asList("finish", "finish"), host.calls);
    }

    @Test
    public void findsTheTvsLiveTvApp() {
        String other = LiveTvConnector.PACKAGES.get(2);
        Set<String> installed = new HashSet<>(Arrays.asList("com.example.alpha", other));
        assertEquals(other, Setup.liveTvApp(installed, LIVE_TV));
        assertEquals(other, Setup.liveTvApp(installed, ""));
        assertEquals("com.example.alpha", Setup.liveTvApp(installed, "com.example.alpha"));
        assertEquals(LIVE_TV, Setup.liveTvApp(Collections.singleton("com.example.alpha"), LIVE_TV));
        assertEquals("", Setup.liveTvApp(Collections.emptySet(), ""));
        Set<String> both = new HashSet<>(Arrays.asList(other, LiveTvConnector.PACKAGES.get(1)));
        assertEquals(LiveTvConnector.PACKAGES.get(1), Setup.liveTvApp(both, ""));
    }

    @Test
    public void topShelfSwitchesEachAppAndShowsTheOptionsOfTheOnesOn() {
        HomeSettingsTest.Recorder host = new HomeSettingsTest.Recorder();
        SettingsPage on = page(everything("{}"), host, Setup.SHELF);
        List<SettingsItem> toggles = new ArrayList<>();
        for (SettingsItem i : on.items) if (Config.SHELF_CONNECTORS.equals(i.key)) toggles.add(i);
        assertEquals(2, toggles.size());
        SettingsItem stremio = toggles.get(0);
        assertEquals(StremioConnector.ORIGIN, stremio.title);
        assertEquals(R.string.hs_on + "[]", stremio.value);
        assertEquals(R.string.st_shelf_app_about + "[Stremio, " + StremioConnector.ORIGIN + "]", stremio.description);
        stremio.action.run();
        boolean account = false;
        for (SettingsItem i : on.items) account |= (HomeSettings.ACCOUNT + StremioConnector.ID).equals(i.target);
        assertTrue(account);
        assertEquals(HomeSettings.LB_USER, keyed(on, Config.LISTENBRAINZ_USER).target);

        SettingsPage off = page(everything("{\"shelf_connectors\":{}}"), host, Setup.SHELF);
        SettingsItem first = off.items.get(0);
        assertEquals(R.string.hs_off + "[]", first.value);
        first.action.run();
        assertNull(keyed(off, Config.LISTENBRAINZ_USER));
        assertEquals(3, off.items.size());
        assertEquals(Arrays.asList("shelf " + StremioConnector.ORIGIN + "=null",
                "shelf " + StremioConnector.ORIGIN + "=" + StremioConnector.ID), host.calls);
    }

    @Test
    public void liveTvHasItsAppItsTopShelfAndOnceOnItsListings() {
        HomeSettingsTest.Recorder host = new HomeSettingsTest.Recorder();
        SettingsPage on = page(everything("{}"), host, Setup.LIVE_TV);
        assertEquals(HomeSettings.CHOICE + Config.LIVE_TV_PACKAGE, on.items.get(0).target);
        assertEquals("Live TV", on.items.get(0).value);
        assertEquals(R.string.hs_on + "[]", on.items.get(1).value);
        assertNotNull(titled(on, R.string.hs_lt_access));
        assertEquals(HomeSettings.LT_POSTAL, keyed(on, Config.LIVE_TV_POSTAL_CODE).target);

        SettingsPage off = page(everything("{\"shelf_connectors\":{}}"), host, Setup.LIVE_TV);
        assertEquals(3, off.items.size());
        off.items.get(1).action.run();
        assertEquals(Collections.singletonList("shelf " + LIVE_TV + "=" + LiveTvConnector.ID), host.calls);

        SettingsPage elsewhere = page(everything("{\"live_tv_package\":\"com.example.alpha\"}"), host, Setup.LIVE_TV);
        assertEquals(2, elsewhere.items.size());
    }

    @Test
    public void permissionsAskOnlyForWhatIsMissing() {
        HomeSettingsTest.Recorder host = new HomeSettingsTest.Recorder();
        Map<String, String> none = apps();
        SettingsPage both = page(state("{}", none, new HashSet<>(), ASK, installs(false, true)), host, Setup.ACCESS);
        assertEquals(3, both.items.size());
        SettingsItem location = titled(both, R.string.st_location);
        assertEquals(R.string.hs_lt_not_allowed + "[]", location.value);
        assertEquals(R.string.st_location_about + "[]", location.description);
        location.action.run();
        titled(both, R.string.st_installs).action.run();
        assertEquals(Arrays.asList("location", "allow"), host.calls);

        SettingsPage blocked = page(state("{}", none, new HashSet<>(), BLOCKED, installs(true, true)), host,
                Setup.ACCESS);
        assertEquals(R.string.st_location_blocked + "[]", titled(blocked, R.string.st_location).description);
        assertNull(titled(blocked, R.string.st_installs));
        SettingsPage granted = page(state("{}", none, new HashSet<>(), ALLOWED, installs(true, true)), host,
                Setup.ACCESS);
        assertEquals(1, granted.items.size());
    }

    @Test
    public void nowPlayingAccessAloneBringsThePermissionsStep() {
        HomeSettingsTest.Recorder host = new HomeSettingsTest.Recorder();
        HomeSettings.State missing = new HomeSettings.State(Config.parse("{}", Config.defaults()), apps(),
                new HashSet<>(), new HashSet<>(), Performance.Device.CAPABLE, Collections.emptyMap(), null,
                installs(true, true), HomeSettings.LiveTvState.NONE, ALLOWED, ASK);
        assertTrue(Setup.steps(missing).contains(Setup.ACCESS));
        SettingsPage access = page(missing, host, Setup.ACCESS);
        assertEquals(2, access.items.size());
        SettingsItem row = titled(access, R.string.hs_now_playing_access);
        assertEquals(R.string.hs_lt_not_allowed + "[]", row.value);
        row.action.run();
        assertEquals(Collections.singletonList("now playing"), host.calls);
        assertNull(titled(access, R.string.st_location));

        HomeSettings.State allowed = missing.withNowPlaying(ALLOWED);
        assertFalse(Setup.steps(allowed).contains(Setup.ACCESS));
    }

    @Test
    public void theLaterStepsUseHomeSettingsRows() {
        HomeSettingsTest.Recorder host = new HomeSettingsTest.Recorder();
        HomeSettings.State s = everything("{}");
        SettingsPage saver = page(s, host, Setup.SCREENSAVER);
        assertNotNull(keyed(saver, Config.SCREENSAVER_SOURCE));
        assertNotNull(keyed(saver, Config.IDLE_SCREENSAVER_MINUTES));
        assertNull(keyed(saver, Config.BACK_OPENS_SCREENSAVER));
        assertEquals(HomeSettings.CHOICE + Config.PERFORMANCE,
                keyed(page(s, host, Setup.PERFORMANCE), Config.PERFORMANCE).target);
        keyed(page(s, host, Setup.UPDATES), Config.CHECK_UPDATES).action.run();
        assertEquals(Collections.singletonList("set check_updates=false"), host.calls);
    }

    @Test
    public void everyLinkInTheSetupOpensAPage() {
        HomeSettings settings = new HomeSettings(everything("{}"), HomeSettingsTest.STRINGS,
                new HomeSettingsTest.Recorder());
        Set<String> seen = new HashSet<>();
        Deque<String> todo = new ArrayDeque<>(Collections.singletonList(Setup.WELCOME));
        while (!todo.isEmpty()) {
            String id = todo.pop();
            if (!seen.add(id)) continue;
            SettingsPage p = settings.page(id);
            assertNotNull("no page " + id, p);
            for (SettingsItem i : p.items) if (i.target != null) todo.push(i.target);
        }
        assertTrue(seen.containsAll(Setup.ORDER));
        assertTrue(seen.contains(HomeSettings.SIGN_IN + StremioConnector.ID));
        assertTrue(seen.contains(HomeSettings.LT_POSTAL));
    }
}

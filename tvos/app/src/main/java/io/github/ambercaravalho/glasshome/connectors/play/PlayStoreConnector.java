package io.github.ambercaravalho.glasshome.connectors.play;

import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;

import io.github.ambercaravalho.glasshome.Http;
import io.github.ambercaravalho.glasshome.ShelfConnector;
import io.github.ambercaravalho.glasshome.ShelfContent;
import io.github.ambercaravalho.glasshome.ShelfImage;
import io.github.ambercaravalho.glasshome.ShelfImages;
import io.github.ambercaravalho.glasshome.ShelfItem;
import io.github.ambercaravalho.glasshome.ShelfSection;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The Play Store's Top Shelf, signed out: the first two rows of apps from Google Play's TV store, then its first row
 * of games, without the apps already on the TV. OK on a card opens the app's page in the Play Store.
 */
public final class PlayStoreConnector implements ShelfConnector {
    public static final String ID = "play", PACKAGE = "com.android.vending";
    static final int APP_ROWS = 2, GAME_ROWS = 1;
    private static final String STORE = "https://play.google.com/store/";

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String label() {
        return "Google Play";
    }

    @Override
    public boolean serves(String pkg) {
        return PACKAGE.equals(pkg);
    }

    @Override
    public long maxAgeMs() {
        return 6 * 60 * 60_000L;
    }

    @Override
    public ShelfContent load(Context ctx, String pkg) throws IOException {
        Http http = new Http(ctx);
        String country = country();
        IOException failure = null;
        List<PlayParser.Row> apps = Collections.emptyList(), games = Collections.emptyList();
        try {
            apps = PlayParser.rows(http.page(page("apps", country)));
        } catch (IOException e) {
            failure = e;
        }
        try {
            games = PlayParser.rows(http.page(page("games", country)));
        } catch (IOException e) {
            failure = e;
        }
        List<PlayParser.Row> rows = pick(apps, games, installed(ctx));
        if (rows.isEmpty() && failure != null) throw failure;
        return ShelfContent.of(sections(ctx, http, rows));
    }

    /** The packages Home could show: what is already on the TV. */
    private static Set<String> installed(Context ctx) {
        Set<String> out = new HashSet<>();
        for (ResolveInfo ri : ctx.getPackageManager().queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER), 0)) {
            if (ri.activityInfo != null) out.add(ri.activityInfo.packageName);
        }
        return out;
    }

    /** The cards: each app's feature graphic, or its icon, and a TV screenshot of it behind them. */
    private static List<ShelfSection> sections(Context ctx, Http http, List<PlayParser.Row> rows) {
        List<String> cards = new ArrayList<>();
        for (PlayParser.Row r : rows) for (PlayParser.App a : r.apps) {
            String card = card(a);
            if (card != null) cards.add(card);
        }
        Map<String, ShelfImage> got = new HashMap<>(ShelfImages.fetch(ctx, http, cards));
        List<String> backdrops = new ArrayList<>();
        for (PlayParser.Row r : rows) for (PlayParser.App a : r.apps) {
            if (a.screenshot != null && got.containsKey(card(a))) backdrops.add(backdrop(a));
        }
        if (!backdrops.isEmpty()) got.putAll(ShelfImages.fetch(ctx, http, backdrops));
        List<ShelfSection> out = new ArrayList<>();
        for (int s = 0; s < rows.size(); s++) {
            List<ShelfItem> items = new ArrayList<>();
            for (PlayParser.App a : rows.get(s).apps) {
                ShelfImage image = got.get(card(a));
                if (image == null) continue;
                ShelfItem.Shape shape = a.feature != null ? ShelfItem.Shape.WIDE : ShelfItem.Shape.SQUARE;
                items.add(new ShelfItem("play:" + s + ":" + a.pkg, a.name, PlayParser.subtitle(a), shape, image,
                        link(a.pkg), a.screenshot == null ? null : got.get(backdrop(a))));
            }
            out.add(new ShelfSection(rows.get(s).title, items));
        }
        return out;
    }

    // ---- Plain Java, for the tests ----------------------------------------------------------------

    /**
     * The first {@link #APP_ROWS} rows of apps and the first {@link #GAME_ROWS} of games that still have something
     * once the apps in {@code installed} are left out, each capped at {@link ShelfContent#MAX_ITEMS}.
     */
    static List<PlayParser.Row> pick(List<PlayParser.Row> apps, List<PlayParser.Row> games, Set<String> installed) {
        List<PlayParser.Row> out = new ArrayList<>();
        Set<String> shown = new HashSet<>(installed);
        take(apps, APP_ROWS, shown, out);
        take(games, GAME_ROWS, shown, out);
        return out;
    }

    private static void take(List<PlayParser.Row> rows, int count, Set<String> shown, List<PlayParser.Row> out) {
        int taken = 0;
        for (PlayParser.Row r : rows) {
            if (taken >= count) return;
            List<PlayParser.App> left = new ArrayList<>();
            for (PlayParser.App a : r.apps) {
                if (left.size() < ShelfContent.MAX_ITEMS && !shown.contains(a.pkg)) left.add(a);
            }
            if (left.isEmpty()) continue;
            for (PlayParser.App a : left) shown.add(a.pkg);
            out.add(new PlayParser.Row(r.title, left));
            taken++;
        }
    }

    static String page(String kind, String country) {
        return STORE + kind + "?device=tv&hl=en&gl=" + country;
    }

    /** The card's picture: the feature graphic 720 wide, or the icon when there is none. */
    static String card(PlayParser.App a) {
        if (a.feature != null) return a.feature + "=w720-rw";
        return a.icon == null ? null : a.icon + "=w512-rw";
    }

    /** The TV screenshot behind the card, 1280 wide: Home softens it at a third of the screen anyway. */
    static String backdrop(PlayParser.App a) {
        return a.screenshot + "=w1280-rw";
    }

    static String link(String pkg) {
        return "market://details?id=" + pkg;
    }

    static String country() {
        String c = Locale.getDefault().getCountry();
        return c != null && c.matches("[A-Za-z]{2}") ? c.toUpperCase(Locale.ROOT) : "US";
    }
}

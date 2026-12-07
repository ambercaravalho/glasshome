package io.github.ambercaravalho.glasshome.connectors;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

import io.github.ambercaravalho.glasshome.R;
import io.github.ambercaravalho.glasshome.ShelfConnector;
import io.github.ambercaravalho.glasshome.ShelfContent;
import io.github.ambercaravalho.glasshome.ShelfImage;
import io.github.ambercaravalho.glasshome.ShelfItem;
import io.github.ambercaravalho.glasshome.ShelfSection;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

/**
 * TV Settings' Top Shelf: its everyday screens, such as Network, Display and Storage, as cards that open them. It
 * shows only the screens this TV's Settings app has, so it suits any Android TV, and needs no network: the cards are
 * drawn on the TV.
 */
public final class SettingsConnector implements ShelfConnector {
    public static final String ID = "settings", PACKAGE = "com.android.tv.settings";
    /** Bump when the tiles are drawn differently, so Home doesn't keep the old ones. */
    static final int LOOK = 1;
    private static final int TILE_W = 640, TILE_H = 360;

    /** One screen: the actions that open it, the first this TV has wins. */
    static final class Entry {
        final String id;
        final int label, icon, color;
        final List<String> actions;

        Entry(String id, int label, int icon, int color, String... actions) {
            this.id = id;
            this.label = label;
            this.icon = icon;
            this.color = color;
            this.actions = Collections.unmodifiableList(Arrays.asList(actions));
        }
    }

    static final class Group {
        final int title;
        final List<Entry> entries;

        Group(int title, Entry... entries) {
            this.title = title;
            this.entries = Collections.unmodifiableList(Arrays.asList(entries));
        }
    }

    /** An entry this TV has, with the action that opens it. */
    static final class Shown {
        final Entry entry;
        final String action;

        Shown(Entry entry, String action) {
            this.entry = entry;
            this.action = action;
        }
    }

    /**
     * Everyday screens only. Never developer options, a reset or a system update: a card is one press from the
     * Home screen, so nothing here should be able to change the TV by accident.
     */
    static final List<Group> CATALOG = Collections.unmodifiableList(Arrays.asList(
            new Group(R.string.ts_section_connections,
                    new Entry("network", R.string.ts_network, R.drawable.ic_wifi, 0xFF0A84FF,
                            "android.settings.WIFI_SETTINGS", "android.settings.WIRELESS_SETTINGS"),
                    new Entry("bluetooth", R.string.ts_bluetooth, R.drawable.ic_bluetooth, 0xFF3D5AFE,
                            "android.settings.BLUETOOTH_SETTINGS"),
                    new Entry("accounts", R.string.ts_accounts, R.drawable.ic_account, 0xFF7D7AFF,
                            "android.settings.SYNC_SETTINGS")),
            new Group(R.string.ts_section_display,
                    new Entry("display", R.string.ts_display, R.drawable.ic_picture, 0xFF5E5CE6,
                            "android.settings.DISPLAY_SETTINGS"),
                    new Entry("sound", R.string.ts_sound, R.drawable.ic_sound, 0xFFFF375F,
                            "android.settings.SOUND_SETTINGS"),
                    new Entry("screensaver", R.string.ts_screensaver, R.drawable.ic_screensaver, 0xFF30B0C7,
                            "android.settings.DREAM_SETTINGS"),
                    new Entry("captions", R.string.ts_captions, R.drawable.ic_captions, 0xFF8E8E93,
                            "android.settings.CAPTIONING_SETTINGS")),
            new Group(R.string.ts_section_system,
                    new Entry("apps", R.string.ts_apps, R.drawable.ic_apps, 0xFF34C759,
                            "android.settings.APPLICATION_SETTINGS",
                            "android.settings.MANAGE_APPLICATIONS_SETTINGS"),
                    new Entry("storage", R.string.ts_storage, R.drawable.ic_storage, 0xFFAC8E68,
                            "android.settings.INTERNAL_STORAGE_SETTINGS", "android.settings.MEMORY_CARD_SETTINGS"),
                    new Entry("date", R.string.ts_date, R.drawable.ic_date, 0xFFFF9F0A,
                            "android.settings.DATE_SETTINGS"),
                    new Entry("language", R.string.ts_language, R.drawable.ic_language, 0xFF64D2FF,
                            "android.settings.LOCALE_SETTINGS"),
                    new Entry("keyboard", R.string.ts_keyboard, R.drawable.ic_keyboard, 0xFF98989D,
                            "android.settings.INPUT_METHOD_SETTINGS"),
                    new Entry("accessibility", R.string.ts_accessibility, R.drawable.ic_accessibility, 0xFF0071E3,
                            "android.settings.ACCESSIBILITY_SETTINGS"),
                    new Entry("location", R.string.ts_location, R.drawable.ic_location, 0xFF30D158,
                            "android.settings.LOCATION_SOURCE_SETTINGS"),
                    new Entry("privacy", R.string.ts_privacy, R.drawable.ic_privacy, 0xFF5856D6,
                            "android.settings.PRIVACY_SETTINGS"),
                    new Entry("about", R.string.ts_about, R.drawable.ic_about, 0xFF636366,
                            "android.settings.DEVICE_INFO_SETTINGS"))));

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String label() {
        return "TV Settings";
    }

    @Override
    public boolean serves(String pkg) {
        return PACKAGE.equals(pkg);
    }

    @Override
    public long maxAgeMs() {
        return 24 * 60 * 60_000L;
    }

    @Override
    public ShelfContent load(Context ctx, String pkg) {
        PackageManager pm = ctx.getPackageManager();
        Predicate<String> has = action -> pm.resolveActivity(new Intent(action).setPackage(pkg),
                PackageManager.MATCH_DEFAULT_ONLY) != null;
        List<ShelfSection> sections = new ArrayList<>();
        for (List<Shown> group : shown(has)) {
            List<ShelfItem> items = new ArrayList<>();
            for (Shown s : group) {
                Entry e = s.entry;
                ShelfImage tile = ShelfImage.drawn("settings:" + e.id + ":" + LOOK, c -> tile(c, e));
                items.add(new ShelfItem("settings:" + e.id, ctx.getString(e.label), null, ShelfItem.Shape.WIDE,
                        tile, null, null, s.action));
            }
            sections.add(new ShelfSection(ctx.getString(group(group.get(0).entry).title), items));
        }
        return ShelfContent.of(sections);
    }

    /** A tile in the entry's color, lighter at the top, with its glyph in white. */
    private static Bitmap tile(Context ctx, Entry e) {
        Bitmap b = Bitmap.createBitmap(TILE_W, TILE_H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        p.setShader(new LinearGradient(0, 0, 0, TILE_H, mix(e.color, Color.WHITE, 0.18f),
                mix(e.color, Color.BLACK, 0.28f), Shader.TileMode.CLAMP));
        c.drawRect(0, 0, TILE_W, TILE_H, p);
        Drawable glyph = ctx.getDrawable(e.icon);
        if (glyph != null) {
            glyph = glyph.mutate();
            glyph.setTint(Color.WHITE);
            int s = Math.round(TILE_H * 0.42f), x = (TILE_W - s) / 2, y = (TILE_H - s) / 2;
            glyph.setBounds(x, y, x + s, y + s);
            glyph.draw(c);
        }
        return b;
    }

    // ---- Plain Java, for the tests ----------------------------------------------------------------

    /** The catalog's groups as this TV has them: each entry with its first action {@code has}, empty groups gone. */
    static List<List<Shown>> shown(Predicate<String> has) {
        List<List<Shown>> out = new ArrayList<>();
        for (Group g : CATALOG) {
            List<Shown> group = new ArrayList<>();
            for (Entry e : g.entries) {
                for (String a : e.actions) {
                    if (has.test(a)) {
                        group.add(new Shown(e, a));
                        break;
                    }
                }
            }
            if (!group.isEmpty()) out.add(group);
        }
        return out;
    }

    static Group group(Entry e) {
        for (Group g : CATALOG) if (g.entries.contains(e)) return g;
        throw new IllegalArgumentException(e.id);
    }

    /** {@code a} moved {@code t} of the way to {@code b}, keeping {@code a}'s alpha. */
    static int mix(int a, int b, float t) {
        int out = a & 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int from = (a >> shift) & 0xFF, to = (b >> shift) & 0xFF;
            out |= Math.round(from + (to - from) * t) << shift;
        }
        return out;
    }
}

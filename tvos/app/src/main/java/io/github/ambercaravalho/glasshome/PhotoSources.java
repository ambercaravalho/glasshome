package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.content.SharedPreferences;

import io.github.ambercaravalho.glasshome.screensaver.ArticSource;
import io.github.ambercaravalho.glasshome.screensaver.NasaSource;
import io.github.ambercaravalho.glasshome.screensaver.UnsplashSource;
import io.github.ambercaravalho.glasshome.screensaver.WikimediaSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** The built-in photo sources, which one the settings pick, its chosen categories, and the access keys. */
final class PhotoSources {
    /** The first is the default. */
    static final List<PhotoSource> ALL = Collections.unmodifiableList(Arrays.asList(new WikimediaSource(),
            new UnsplashSource(), new NasaSource(), new ArticSource()));
    /** Access keys live here, in app-private storage: never in config.json, never in a log. */
    private static final String PREFS = "screensaver";

    private PhotoSources() {
    }

    /** The source with {@code id}, or the default one. */
    static PhotoSource byId(String id) {
        for (PhotoSource s : ALL) if (s.id().equals(id)) return s;
        return ALL.get(0);
    }

    static PhotoSource of(Config c) {
        return byId(c.screensaverSource);
    }

    /** How settings name {@code category} of {@code source}. */
    static String settingId(PhotoSource source, PhotoCategory category) {
        return source.id() + "/" + category.id;
    }

    /** The categories of {@code source} chosen in {@code chosen}, or its defaults when none of them are. */
    static List<PhotoCategory> chosen(List<String> chosen, PhotoSource source) {
        List<PhotoCategory> out = new ArrayList<>(), defaults = new ArrayList<>();
        for (PhotoCategory c : source.categories()) {
            if (chosen.contains(settingId(source, c))) out.add(c);
            if (c.byDefault) defaults.add(c);
        }
        return out.isEmpty() ? defaults : out;
    }

    /**
     * {@code chosen} with {@code category} of {@code source} switched over, other sources' choices kept; null when
     * that would leave the source with no category at all.
     */
    static List<String> toggled(List<String> chosen, PhotoSource source, PhotoCategory category) {
        List<PhotoCategory> now = new ArrayList<>(chosen(chosen, source));
        if (now.contains(category)) now.remove(category);
        else now.add(category);
        if (now.isEmpty()) return null;
        List<String> out = new ArrayList<>();
        String prefix = source.id() + "/";
        for (String s : chosen) if (!s.startsWith(prefix)) out.add(s);
        for (PhotoCategory c : source.categories()) if (now.contains(c)) out.add(settingId(source, c));
        return out;
    }

    /** The access key the owner typed for {@code source}, or null. */
    static String key(Context ctx, PhotoSource source) {
        String k = prefs(ctx).getString(source.id(), null);
        return k == null || k.trim().isEmpty() ? null : k.trim();
    }

    /** Keeps {@code key} for {@code source}, or forgets it when blank. Off the main thread. */
    static boolean setKey(Context ctx, PhotoSource source, String key) {
        String k = key == null ? "" : key.trim();
        SharedPreferences.Editor e = prefs(ctx).edit();
        if (k.isEmpty()) e.remove(source.id());
        else e.putString(source.id(), k);
        return e.commit();
    }

    /** Off the main thread. */
    static boolean clearKeys(Context ctx) {
        return prefs(ctx).edit().clear().commit();
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}

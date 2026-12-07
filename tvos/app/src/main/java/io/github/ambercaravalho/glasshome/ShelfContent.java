package io.github.ambercaravalho.glasshome;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * What a connector gave for one app, as Home will show it. {@link #of} treats the connector's output as untrusted,
 * since it may come from a web service: it drops what can't be shown and caps the rest.
 */
public final class ShelfContent {
    public static final int MAX_SECTIONS = 3, MAX_ITEMS = 20;
    static final int MAX_TITLE = 60, MAX_LINK = 2048, MAX_ACTION = 100, MAX_PLAY = 100;
    public static final ShelfContent EMPTY = new ShelfContent(Collections.emptyList());

    private static final Pattern SCHEME = Pattern.compile("[a-z][a-z0-9+.-]*:.+", Pattern.DOTALL),
            ACTION = Pattern.compile("[a-z][a-z0-9_]*(\\.[a-z0-9_]+)+\\.[A-Z][A-Z0-9_]*");
    /** Links that would open something other than a page in the app: a file, another app's data, an intent. */
    private static final Set<String> REFUSED = new HashSet<>(Arrays.asList("file", "content", "intent",
            "javascript", "data", "android.resource"));
    /** The one content link allowed: a TV channel in Android's TV provider, which the Live TV app tunes to. */
    private static final Pattern TV_CHANNEL = Pattern.compile("content://android\\.media\\.tv/channel/\\d{1,18}");

    public final List<ShelfSection> sections;

    private ShelfContent(List<ShelfSection> sections) {
        this.sections = Collections.unmodifiableList(sections);
    }

    /**
     * The sections, without items that have no title or picture and without sections left empty; at most
     * {@link #MAX_SECTIONS} of {@link #MAX_ITEMS} items. Titles are trimmed and cut, and a link the app couldn't
     * open as a page is dropped, so the card opens the app instead.
     */
    public static ShelfContent of(List<ShelfSection> sections) {
        if (sections == null) return EMPTY;
        List<ShelfSection> out = new ArrayList<>();
        for (ShelfSection s : sections) {
            if (s == null || out.size() >= MAX_SECTIONS) continue;
            List<ShelfItem> items = new ArrayList<>();
            for (ShelfItem i : s.items) {
                if (items.size() >= MAX_ITEMS) break;
                String title = text(i == null ? null : i.title);
                if (title == null || i.image == null || i.image.key() == null) continue;
                ShelfImage backdrop = i.backdrop != null && i.backdrop.key() != null ? i.backdrop : null;
                items.add(new ShelfItem(i.id == null ? i.image.key() : i.id, title, text(i.subtitle), i.shape,
                        i.image, link(i.link), backdrop, action(i.action), play(i.play)));
            }
            if (!items.isEmpty()) out.add(new ShelfSection(text(s.title), items));
        }
        return out.isEmpty() ? EMPTY : new ShelfContent(out);
    }

    public boolean isEmpty() {
        return sections.isEmpty();
    }

    /** Every item, section after section, in the order the row shows them. */
    List<ShelfItem> items() {
        List<ShelfItem> all = new ArrayList<>();
        for (ShelfSection s : sections) all.addAll(s.items);
        return all;
    }

    /** {@code s} on one line, trimmed and cut to {@link #MAX_TITLE} characters, or null when that leaves nothing. */
    static String text(String s) {
        if (s == null) return null;
        String t = s.replaceAll("\\s+", " ").trim();
        if (t.isEmpty()) return null;
        if (t.length() > MAX_TITLE) t = t.substring(0, MAX_TITLE - 1).trim() + "\u2026";
        return t;
    }

    /** {@code link} when it is a URI with a scheme the app may open as a page, or a TV channel; else null. */
    static String link(String link) {
        if (link == null) return null;
        String l = link.trim();
        if (isTvChannel(l)) return l;
        if (l.length() > MAX_LINK || !SCHEME.matcher(l.toLowerCase(Locale.ROOT)).matches()) return null;
        String scheme = l.substring(0, l.indexOf(':')).toLowerCase(Locale.ROOT);
        return REFUSED.contains(scheme) ? null : l;
    }

    /** Whether {@code link} is a channel in the TV provider, such as {@code content://android.media.tv/channel/5}. */
    static boolean isTvChannel(String link) {
        return link != null && TV_CHANNEL.matcher(link).matches();
    }

    /** {@code action} when it is shaped like an intent action, such as {@code android.settings.WIFI_SETTINGS}. */
    static String action(String action) {
        if (action == null) return null;
        String a = action.trim();
        return a.length() <= MAX_ACTION && ACTION.matcher(a).matches() ? a : null;
    }

    /** {@code play} with each field on one line and cut to {@link #MAX_PLAY} characters; null without a title. */
    static ShelfItem.Play play(ShelfItem.Play play) {
        if (play == null) return null;
        String title = cut(play.title, MAX_PLAY);
        return title == null ? null
                : new ShelfItem.Play(play.kind, title, cut(play.artist, MAX_PLAY), cut(play.album, MAX_PLAY));
    }

    private static String cut(String s, int max) {
        if (s == null) return null;
        String t = s.replaceAll("\\s+", " ").trim();
        if (t.isEmpty()) return null;
        return t.length() > max ? t.substring(0, max).trim() : t;
    }
}

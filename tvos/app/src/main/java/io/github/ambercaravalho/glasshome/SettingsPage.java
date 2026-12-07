package io.github.ambercaravalho.glasshome;

import java.io.File;
import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/** One Home Settings screen: a title, the big picture on the left, and its rows. Plain Java, like its rows. */
final class SettingsPage {
    final String id;
    final String title;
    /** A drawable for the picture on the left, or 0 for {@link #appIcon}. */
    final int icon;
    /** The package whose icon is the picture, or null. */
    final String appIcon;
    /** Shown under the picture when no row with a description has focus; may be null. */
    final String description;
    final List<SettingsItem> items;
    /** The text box a text page edits above its rows, or null. */
    final TextField field;
    /** A picture file shown as it is instead of {@link #icon}, such as a sign-in's QR code; may be null. */
    final File picture;

    /** A text page's box: what it starts with, the hint when empty, and what to do with the text on Done. */
    static final class TextField {
        final String initial, hint;
        final Consumer<String> save;
        /** A code such as an access key: typed as it is, with no capitals or suggestions added. */
        final boolean code;

        TextField(String initial, String hint, Consumer<String> save, boolean code) {
            this.initial = initial;
            this.hint = hint;
            this.save = save;
            this.code = code;
        }

        TextField(String initial, String hint, Consumer<String> save) {
            this(initial, hint, save, false);
        }
    }

    SettingsPage(String id, String title, int icon, String appIcon, String description, List<SettingsItem> items,
                 TextField field, File picture) {
        this.id = id;
        this.title = title;
        this.icon = icon;
        this.appIcon = appIcon;
        this.description = description;
        this.items = Collections.unmodifiableList(items);
        this.field = field;
        this.picture = picture;
    }

    SettingsPage(String id, String title, int icon, String appIcon, String description, List<SettingsItem> items,
                 TextField field) {
        this(id, title, icon, appIcon, description, items, field, null);
    }

    SettingsPage(String id, String title, int icon, String description, List<SettingsItem> items) {
        this(id, title, icon, null, description, items, null, null);
    }
}

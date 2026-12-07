package io.github.ambercaravalho.glasshome;

import java.io.File;

/**
 * One row of a Home Settings page. A link, choice or text row opens the page {@link #target}; a toggle or action
 * row runs {@link #action} where it is; an info row does nothing. Plain Java, so the page tree can be checked in a
 * unit test.
 */
final class SettingsItem {
    enum Kind { LINK, CHOICE, TOGGLE, TEXT, ACTION, INFO }

    final Kind kind;
    final String title;
    /** Shown at the right of the row (a choice's current value, On or Off); may be null. */
    final String value;
    /** Shown under the page icon while the row has focus; may be null. */
    final String description;
    /** The config.json key the row changes, or null. */
    final String key;
    /** The page id a link, choice or text row opens. */
    final String target;
    /** A row in a list of choices that is the current one: it shows a check mark. */
    final boolean checked;
    final Runnable action;
    /** A picture file shown on the left instead of the page's while the row has focus, such as a QR code; or null. */
    final File picture;

    private SettingsItem(Kind kind, String title, String value, String description, String key, String target,
                         boolean checked, Runnable action, File picture) {
        this.kind = kind;
        this.title = title;
        this.value = value;
        this.description = description;
        this.key = key;
        this.target = target;
        this.checked = checked;
        this.action = action;
        this.picture = picture;
    }

    static SettingsItem link(String title, String value, String target, String description) {
        return new SettingsItem(Kind.LINK, title, value, description, null, target, false, null, null);
    }

    static SettingsItem choice(String key, String title, String value, String target, String description) {
        return new SettingsItem(Kind.CHOICE, title, value, description, key, target, false, null, null);
    }

    static SettingsItem toggle(String key, String title, String value, String description, Runnable flip) {
        return new SettingsItem(Kind.TOGGLE, title, value, description, key, null, false, flip, null);
    }

    static SettingsItem text(String key, String title, String value, String target, String description) {
        return new SettingsItem(Kind.TEXT, title, value, description, key, target, false, null, null);
    }

    static SettingsItem action(String title, String description, Runnable run) {
        return action(title, null, description, run);
    }

    static SettingsItem action(String title, String value, String description, Runnable run) {
        return new SettingsItem(Kind.ACTION, title, value, description, null, null, false, run, null);
    }

    /** A row that only shows something, such as the version; it still takes focus. */
    static SettingsItem info(String title, String value, String description) {
        return info(title, value, description, null);
    }

    static SettingsItem info(String title, String value, String description, File picture) {
        return new SettingsItem(Kind.INFO, title, value, description, null, null, false, null, picture);
    }

    /** One of a choice page's options; picking it runs {@code pick}. */
    static SettingsItem option(String key, String title, boolean checked, Runnable pick) {
        return new SettingsItem(Kind.ACTION, title, null, null, key, null, checked, pick, null);
    }
}

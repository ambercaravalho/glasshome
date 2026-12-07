package io.github.ambercaravalho.glasshome;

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

    private SettingsItem(Kind kind, String title, String value, String description, String key, String target,
                         boolean checked, Runnable action) {
        this.kind = kind;
        this.title = title;
        this.value = value;
        this.description = description;
        this.key = key;
        this.target = target;
        this.checked = checked;
        this.action = action;
    }

    static SettingsItem link(String title, String value, String target, String description) {
        return new SettingsItem(Kind.LINK, title, value, description, null, target, false, null);
    }

    static SettingsItem choice(String key, String title, String value, String target, String description) {
        return new SettingsItem(Kind.CHOICE, title, value, description, key, target, false, null);
    }

    static SettingsItem toggle(String key, String title, String value, String description, Runnable flip) {
        return new SettingsItem(Kind.TOGGLE, title, value, description, key, null, false, flip);
    }

    static SettingsItem text(String key, String title, String value, String target, String description) {
        return new SettingsItem(Kind.TEXT, title, value, description, key, target, false, null);
    }

    static SettingsItem action(String title, String description, Runnable run) {
        return new SettingsItem(Kind.ACTION, title, null, description, null, null, false, run);
    }

    /** A row that only shows something, such as the version or a line of release notes; it still takes focus. */
    static SettingsItem info(String title, String value, String description) {
        return new SettingsItem(Kind.INFO, title, value, description, null, null, false, null);
    }

    /** One of a choice page's options; picking it runs {@code pick}. */
    static SettingsItem option(String key, String title, boolean checked, Runnable pick) {
        return new SettingsItem(Kind.ACTION, title, null, null, key, null, checked, pick);
    }
}

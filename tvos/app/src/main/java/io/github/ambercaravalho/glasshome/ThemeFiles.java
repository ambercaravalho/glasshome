package io.github.ambercaravalho.glasshome;

import java.util.List;
import java.util.regex.Pattern;

/** The files ThemeProvider may write or delete under Config.dir, by the URI's path segments. */
final class ThemeFiles {
    static final String WALLPAPERS = "wallpapers";
    /** A Top Shelf image for one app: wallpapers/shelf-&lt;package&gt;.jpg. Not part of the landscape collection. */
    static final String SHELF_PREFIX = "shelf-";
    /** An app's title art, a transparent wordmark drawn instead of its name: wallpapers/title-&lt;package&gt;.png. */
    static final String TITLE_PREFIX = "title-";
    private static final Pattern IMAGE = Pattern.compile("[A-Za-z0-9_.-]+\\.(jpg|jpeg|png|webp)",
            Pattern.CASE_INSENSITIVE);

    private ThemeFiles() {}

    /** The path relative to the theme directory, e.g. "config.json" or "wallpapers/dusk.jpg", or null if refused. */
    static String path(List<String> segments) {
        if (segments == null) return null;
        if (segments.size() == 1) {
            String name = segments.get(0);
            return Config.FILE_NAME.equals(name) || "wallpaper.jpg".equals(name) || "theme_revision".equals(name)
                    ? name : null;
        }
        if (segments.size() == 2 && WALLPAPERS.equals(segments.get(0))
                && (image(segments.get(1)) || Captions.FILE_NAME.equals(segments.get(1)))) {
            return WALLPAPERS + "/" + segments.get(1);
        }
        return null;
    }

    /** True for "wallpapers" alone: a delete of it clears every image there. */
    static boolean isCollection(List<String> segments) {
        return segments != null && segments.size() == 1 && WALLPAPERS.equals(segments.get(0));
    }

    static boolean image(String name) {
        return name != null && !name.startsWith(".") && IMAGE.matcher(name).matches();
    }

    /** A landscape photo of the collection: an image that is not an app's Top Shelf image or title art. */
    static boolean landscape(String name) {
        return image(name) && !name.startsWith(SHELF_PREFIX) && !name.startsWith(TITLE_PREFIX);
    }

    /** The package a Top Shelf image belongs to, or null when the name is not one. */
    static String shelfPackage(String name) {
        return packageAfter(SHELF_PREFIX, name);
    }

    /** The package a title art image belongs to, or null when the name is not one. */
    static String titlePackage(String name) {
        return packageAfter(TITLE_PREFIX, name);
    }

    private static String packageAfter(String prefix, String name) {
        if (!image(name) || !name.startsWith(prefix)) return null;
        String rest = name.substring(prefix.length());
        int dot = rest.lastIndexOf('.');
        return dot > 0 ? rest.substring(0, dot) : null;
    }
}

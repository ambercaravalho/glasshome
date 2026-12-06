package io.github.ambercaravalho.glasshome;

import android.content.Context;

import java.io.File;
import java.util.List;
import java.util.Map;

/** What a connector may read of the theme on the TV: its landscape photos and their place names. */
public final class ShelfTheme {
    private ShelfTheme() { }

    /** The landscape photos in name order, or the single wallpaper.jpg. Off the main thread. */
    public static List<File> landscapes(Context ctx) {
        return TopShelf.landscapes(ctx);
    }

    /** The place in {@code photo}'s caption, without the credit after it, or null when it has none. */
    public static String place(Map<String, String> captions, File photo) {
        return TopShelf.place(captions.get(photo.getName()));
    }

    /** The captions from wallpapers/captions.txt by file name. Off the main thread. */
    public static Map<String, String> captions(Context ctx) {
        return Captions.read(Config.wallpapers(ctx));
    }
}

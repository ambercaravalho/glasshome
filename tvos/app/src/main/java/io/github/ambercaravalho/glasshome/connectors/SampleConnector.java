package io.github.ambercaravalho.glasshome.connectors;

import android.content.Context;

import io.github.ambercaravalho.glasshome.ShelfConnector;
import io.github.ambercaravalho.glasshome.ShelfContent;
import io.github.ambercaravalho.glasshome.ShelfImage;
import io.github.ambercaravalho.glasshome.ShelfItem;
import io.github.ambercaravalho.glasshome.ShelfSection;
import io.github.ambercaravalho.glasshome.ShelfTheme;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Demo content for any app, made from the theme's landscape photos: an Up Next row of wide cards and a Featured
 * row of posters. Every card opens the app. It shows the Top Shelf working end to end without an account or the
 * network, and is the smallest example of a connector.
 */
public final class SampleConnector implements ShelfConnector {
    static final int UP_NEXT = 6, FEATURED = 8;

    @Override
    public String id() {
        return "sample";
    }

    @Override
    public String label() {
        return "Sample";
    }

    @Override
    public boolean serves(String pkg) {
        return true;
    }

    @Override
    public ShelfContent load(Context ctx, String pkg) {
        List<File> photos = ShelfTheme.landscapes(ctx);
        if (photos.isEmpty()) return ShelfContent.EMPTY;
        Map<String, String> captions = ShelfTheme.captions(ctx);
        List<ShelfItem> upNext = new ArrayList<>(), featured = new ArrayList<>();
        for (int i = 0; i < Math.min(UP_NEXT, photos.size()); i++) {
            upNext.add(item(photos.get(i), captions, ShelfItem.Shape.WIDE, "Episode " + (i + 1)));
        }
        for (int i = 0; i < Math.min(FEATURED, photos.size()); i++) {
            featured.add(item(photos.get(photos.size() - 1 - i), captions, ShelfItem.Shape.POSTER, null));
        }
        return ShelfContent.of(Arrays.asList(new ShelfSection("Up Next", upNext),
                new ShelfSection("Featured", featured)));
    }

    @Override
    public long maxAgeMs() {
        return 5 * 60_000L;
    }

    private static ShelfItem item(File photo, Map<String, String> captions, ShelfItem.Shape shape, String subtitle) {
        String place = ShelfTheme.place(captions, photo);
        if (place == null) {
            String name = photo.getName();
            int dot = name.lastIndexOf('.');
            place = (dot > 0 ? name.substring(0, dot) : name).replace('-', ' ').replace('_', ' ');
        }
        return new ShelfItem(shape + ":" + photo.getName(), place, subtitle, shape, ShelfImage.file(photo), null);
    }
}

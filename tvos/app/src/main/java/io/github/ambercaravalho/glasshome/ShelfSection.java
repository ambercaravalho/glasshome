package io.github.ambercaravalho.glasshome;

import java.util.Collections;
import java.util.List;

/** A titled group of cards on the Top Shelf, such as Up Next or Recently Played. */
public final class ShelfSection {
    /** Shown above the section's first card; may be null. */
    public final String title;
    public final List<ShelfItem> items;

    public ShelfSection(String title, List<ShelfItem> items) {
        this.title = title;
        this.items = items == null ? Collections.emptyList() : Collections.unmodifiableList(items);
    }
}

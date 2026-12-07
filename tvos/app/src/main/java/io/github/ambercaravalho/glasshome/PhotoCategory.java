package io.github.ambercaravalho.glasshome;

/** One kind of picture a {@link PhotoSource} offers, chosen in Home Settings. */
public final class PhotoCategory {
    /** Stable within its source; settings store it as "source/id". */
    public final String id;
    public final String label;
    /** What the source asks its service for: a category name, a topic or search words. */
    public final String query;
    /** On until the owner picks the categories themselves. */
    public final boolean byDefault;

    public PhotoCategory(String id, String label, String query, boolean byDefault) {
        this.id = id;
        this.label = label;
        this.query = query;
        this.byDefault = byDefault;
    }
}

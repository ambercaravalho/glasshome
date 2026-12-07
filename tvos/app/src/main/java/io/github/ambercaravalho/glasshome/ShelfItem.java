package io.github.ambercaravalho.glasshome;

/** One card on the Top Shelf: a video, a show, a playlist. Pressing OK opens {@link #link} in the app. */
public final class ShelfItem {
    /** The card's shape; every card in the row is the same height. */
    public enum Shape {
        WIDE(16f / 9f), POSTER(2f / 3f), SQUARE(1f);

        /** Width over height. */
        public final float aspect;

        Shape(float aspect) {
            this.aspect = aspect;
        }
    }

    public final String id;
    public final String title;
    /** A second line, such as the channel or the artist; may be null. */
    public final String subtitle;
    public final Shape shape;
    public final ShelfImage image;
    /** A URI the app opens with ACTION_VIEW, such as a video's page; null opens the app itself. */
    public final String link;
    /**
     * A full-screen picture behind Home while the card is focused, sharper than the card's own; may be null, and
     * then Home paints a backdrop from the card picture's colors.
     */
    public final ShelfImage backdrop;
    /**
     * An intent action the app opens in its own package, such as a settings screen, tried before {@link #link};
     * may be null.
     */
    public final String action;

    public ShelfItem(String id, String title, String subtitle, Shape shape, ShelfImage image, String link) {
        this(id, title, subtitle, shape, image, link, null);
    }

    public ShelfItem(String id, String title, String subtitle, Shape shape, ShelfImage image, String link,
                     ShelfImage backdrop) {
        this(id, title, subtitle, shape, image, link, backdrop, null);
    }

    public ShelfItem(String id, String title, String subtitle, Shape shape, ShelfImage image, String link,
                     ShelfImage backdrop, String action) {
        this.id = id;
        this.title = title;
        this.subtitle = subtitle;
        this.shape = shape == null ? Shape.WIDE : shape;
        this.image = image;
        this.link = link;
        this.backdrop = backdrop;
        this.action = action;
    }
}

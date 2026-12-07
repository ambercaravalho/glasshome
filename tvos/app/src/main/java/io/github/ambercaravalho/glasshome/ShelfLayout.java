package io.github.ambercaravalho.glasshome;

import java.util.List;

/**
 * The Top Shelf row's card geometry, in pixels: each shape's size at the row's height, how a focused card grows and
 * how far its neighbours slide apart for it, and how far the row scrolls to keep it on screen.
 */
final class ShelfLayout {
    /** Each shape's height as a share of the row's: a poster is the row's height, a wide card a little over half. */
    static final float POSTER = 1f, SQUARE = 0.85f, WIDE = 0.6f;
    /** A card's corner radius as a share of its shorter side. */
    static final float RADIUS = 0.12f;

    private ShelfLayout() {
    }

    static float factor(ShelfItem.Shape shape) {
        switch (shape) {
            case WIDE: return WIDE;
            case SQUARE: return SQUARE;
            default: return POSTER;
        }
    }

    /** How tall a {@code shape} card is in a row {@code rowH} tall. */
    static int cardH(ShelfItem.Shape shape, int rowH) {
        return Math.round(rowH * factor(shape));
    }

    static int cardW(ShelfItem.Shape shape, int rowH) {
        return Math.round(cardH(shape, rowH) * shape.aspect);
    }

    /** The share of the row's height its tallest card takes; a whole row for none. */
    static float tallest(List<ShelfItem> items) {
        if (items.isEmpty()) return POSTER;
        float max = 0f;
        for (ShelfItem i : items) max = Math.max(max, factor(i.shape));
        return max;
    }

    /**
     * How much lower a row sits whose tallest card is {@code tallest} of {@code rowH}, so its cards end where a
     * poster's would.
     */
    static int drop(float tallest, int rowH) {
        return rowH - Math.round(rowH * tallest);
    }

    /**
     * How far below the row's top a {@code shape} card sits in a row {@code rowH} tall whose tallest card is
     * {@code tallest} of it, so it ends where the tallest card does.
     */
    static int inset(ShelfItem.Shape shape, float tallest, int rowH) {
        return Math.max(0, Math.round(rowH * tallest) - cardH(shape, rowH));
    }

    /**
     * How far below the row's top a section title may rest, from the cards under its text: above the highest of
     * them, each at its {@code insets} entry and raised by its {@code lifts} entry (a focused card's growth, else 0).
     */
    static int titleClearance(int[] insets, int[] lifts) {
        if (insets.length == 0) return 0;
        int min = Integer.MAX_VALUE;
        for (int i = 0; i < insets.length; i++) min = Math.min(min, insets[i] - lifts[i]);
        return min;
    }

    /** How far a focused card grows past each edge along a side {@code size} long. */
    static int growth(int size) {
        return HomeMetrics.focusGrowth(size);
    }

    /** How far the cards on each side of a focused card {@code cardW} wide slide away: by as much as it grows. */
    static int part(int cardW) {
        return growth(cardW);
    }

    static int radius(int cardW, int cardH) {
        return Math.round(Math.min(cardW, cardH) * RADIUS);
    }

    /**
     * How far to scroll the row (positive moves its cards left) so a focused card's grown bounds, {@code left} to
     * {@code right}, and {@code peekLeft} and {@code peekRight} beyond them sit between {@code safeL} and
     * {@code safeR}: the least that does it, and 0 when they already do. Without room for the peeks, the card alone
     * is kept in; without room for the card, its left edge.
     */
    static int scrollBy(int left, int right, int peekLeft, int peekRight, int safeL, int safeR) {
        int lo = left - peekLeft, hi = right + peekRight;
        if (hi - lo > safeR - safeL) {
            lo = left;
            hi = right;
            if (hi - lo > safeR - safeL) return lo - safeL;
        }
        if (lo < safeL) return lo - safeL;
        if (hi > safeR) return hi - safeR;
        return 0;
    }
}

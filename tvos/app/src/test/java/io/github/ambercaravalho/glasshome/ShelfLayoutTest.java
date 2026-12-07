package io.github.ambercaravalho.glasshome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Collections;

/** The Top Shelf's card geometry, at the 960x540 reference where a dp is a pixel. */
public class ShelfLayoutTest {
    private static final int CLOSED = 150, OPEN = 200, GAP = 28, SIDE = 28, PAD = 24, SCREEN = 960, PEEK = 48;

    private static ShelfItem item(ShelfItem.Shape shape) {
        ShelfImage image = new ShelfImage() {
            @Override
            public String key() {
                return "img";
            }

            @Override
            public InputStream open(Context ctx) {
                return new ByteArrayInputStream(new byte[0]);
            }
        };
        return new ShelfItem("id", "Title", null, shape, image, null);
    }

    @Test
    public void eachShapeHasItsOwnHeight() {
        assertEquals(200, ShelfLayout.cardH(ShelfItem.Shape.POSTER, OPEN));
        assertEquals(133, ShelfLayout.cardW(ShelfItem.Shape.POSTER, OPEN));
        assertEquals(170, ShelfLayout.cardH(ShelfItem.Shape.SQUARE, OPEN));
        assertEquals(170, ShelfLayout.cardW(ShelfItem.Shape.SQUARE, OPEN));
        assertEquals(120, ShelfLayout.cardH(ShelfItem.Shape.WIDE, OPEN));
        assertEquals(213, ShelfLayout.cardW(ShelfItem.Shape.WIDE, OPEN));
        assertEquals(90, ShelfLayout.cardH(ShelfItem.Shape.WIDE, CLOSED));
        assertEquals(160, ShelfLayout.cardW(ShelfItem.Shape.WIDE, CLOSED));
    }

    @Test
    public void aboutFourWideCardsFitAcrossTheOpenRow() {
        int room = SCREEN - 2 * (SIDE + PAD);
        float across = (room + GAP) / (float) (ShelfLayout.cardW(ShelfItem.Shape.WIDE, OPEN) + GAP);
        assertTrue("wide cards across: " + across, across > 3.5f && across < 4.5f);
    }

    @Test
    public void theRowIsLoweredForItsTallestCard() {
        assertEquals(ShelfLayout.POSTER, ShelfLayout.tallest(Collections.emptyList()), 0f);
        assertEquals(ShelfLayout.WIDE, ShelfLayout.tallest(Arrays.asList(
                item(ShelfItem.Shape.WIDE), item(ShelfItem.Shape.WIDE))), 0f);
        assertEquals(ShelfLayout.SQUARE, ShelfLayout.tallest(Arrays.asList(
                item(ShelfItem.Shape.WIDE), item(ShelfItem.Shape.SQUARE))), 0f);
        assertEquals(ShelfLayout.POSTER, ShelfLayout.tallest(Arrays.asList(
                item(ShelfItem.Shape.POSTER), item(ShelfItem.Shape.WIDE))), 0f);

        assertEquals(0, ShelfLayout.drop(ShelfLayout.POSTER, OPEN));
        assertEquals(80, ShelfLayout.drop(ShelfLayout.WIDE, OPEN));
        assertEquals(60, ShelfLayout.drop(ShelfLayout.WIDE, CLOSED));
        for (ShelfItem.Shape s : ShelfItem.Shape.values()) {
            int bottom = ShelfLayout.drop(ShelfLayout.factor(s), OPEN) + ShelfLayout.cardH(s, OPEN);
            assertEquals("an all-" + s + " row ends where a poster does", OPEN, bottom);
        }
    }

    @Test
    public void cardsInAMixedRowEndAlongTheBottom() {
        assertEquals(0, ShelfLayout.inset(ShelfItem.Shape.POSTER, ShelfLayout.POSTER, OPEN));
        assertEquals(80, ShelfLayout.inset(ShelfItem.Shape.WIDE, ShelfLayout.POSTER, OPEN));
        assertEquals(60, ShelfLayout.inset(ShelfItem.Shape.WIDE, ShelfLayout.POSTER, CLOSED));
        assertEquals(50, ShelfLayout.inset(ShelfItem.Shape.WIDE, ShelfLayout.SQUARE, OPEN));
        assertEquals(0, ShelfLayout.inset(ShelfItem.Shape.WIDE, ShelfLayout.WIDE, OPEN));
        for (ShelfItem.Shape tallest : ShelfItem.Shape.values()) {
            for (ShelfItem.Shape s : ShelfItem.Shape.values()) {
                if (ShelfLayout.factor(s) > ShelfLayout.factor(tallest)) continue;
                for (int rowH : new int[] {CLOSED, 175, OPEN}) {
                    float t = ShelfLayout.factor(tallest);
                    int bottom = ShelfLayout.drop(t, rowH) + ShelfLayout.inset(s, t, rowH)
                            + ShelfLayout.cardH(s, rowH);
                    assertEquals("a " + s + " card in a " + tallest + " row at " + rowH, rowH, bottom);
                }
            }
        }
    }

    @Test
    public void aTitleRestsAboveTheHighestCardUnderIt() {
        assertEquals(80, ShelfLayout.titleClearance(new int[] {80}, new int[] {0}));
        assertEquals(0, ShelfLayout.titleClearance(new int[] {80, 0}, new int[] {0, 0}));
        assertEquals(68, ShelfLayout.titleClearance(new int[] {80}, new int[] {12}));
        assertEquals(-20, ShelfLayout.titleClearance(new int[] {80, 0}, new int[] {0, 20}));
        assertEquals(0, ShelfLayout.titleClearance(new int[0], new int[0]));
    }

    @Test
    public void neighboursSlideAsFarAsTheFocusedCardGrows() {
        assertEquals(12, ShelfLayout.growth(120));
        assertEquals(21, ShelfLayout.part(213));
        for (ShelfItem.Shape s : ShelfItem.Shape.values()) {
            for (int rowH : new int[] {CLOSED, OPEN}) {
                int w = ShelfLayout.cardW(s, rowH);
                int grownRight = w + ShelfLayout.growth(w), neighbourLeft = w + GAP + ShelfLayout.part(w);
                assertEquals(s + " at " + rowH + " keeps its gap", GAP, neighbourLeft - grownRight);
            }
        }
    }

    @Test
    public void cornersFollowTheShorterSide() {
        assertEquals(14, ShelfLayout.radius(213, 120));
        assertEquals(16, ShelfLayout.radius(133, 200));
        assertEquals(20, ShelfLayout.radius(170, 170));
    }

    @Test
    public void scrollsOnlyAsFarAsItNeedsTo() {
        int safeL = SIDE, safeR = SCREEN - SIDE, peek = GAP + PEEK;
        int w = ShelfLayout.cardW(ShelfItem.Shape.WIDE, OPEN), grow = ShelfLayout.growth(w);

        int first = SIDE + PAD;
        assertEquals("the first card stays put", 0,
                ShelfLayout.scrollBy(first - grow, first + w + grow, 0, peek, safeL, safeR));

        int middle = 400;
        assertEquals(0, ShelfLayout.scrollBy(middle - grow, middle + w + grow, peek, peek, safeL, safeR));

        int right = 700;
        int dx = ShelfLayout.scrollBy(right - grow, right + w + grow, peek, peek, safeL, safeR);
        assertEquals("keeps the next card peeking", right + w + grow + peek - safeR, dx);
        assertEquals("the last card only needs its own room", right + w + grow - safeR,
                ShelfLayout.scrollBy(right - grow, right + w + grow, peek, 0, safeL, safeR));

        int left = 60;
        assertEquals("keeps the previous card peeking", left - grow - peek - safeL,
                ShelfLayout.scrollBy(left - grow, left + w + grow, peek, peek, safeL, safeR));
    }

    @Test
    public void aCardWiderThanItsPeeksIsKeptInAlone() {
        assertEquals(0, ShelfLayout.scrollBy(100, 800, 200, 200, 0, 900));
        assertEquals(-50, ShelfLayout.scrollBy(50, 1050, 0, 0, 100, 900));
    }
}

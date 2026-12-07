package io.github.ambercaravalho.glasshome;

import android.content.res.Resources;
import android.util.DisplayMetrics;

/**
 * The tvOS 27 home screen's geometry, measured on a 960 x 540 dp screen and scaled to this one. All values are pixels.
 *
 * <pre>
 *   title       x 45, baseline box at y 36, 44 bold ({@link HomeText.Role#DISPLAY})
 *   status pill 28 tall, 32 from the top, 30 from the right; Inputs, when shown, is a segment of it
 *   platter     28 from each side, top at y 394, 20 above and below the icons; its corners are concentric with the
 *               focused icon's (about 30), which is what the screenshot shows
 *   icons       6 a row, 24 apart and 24 in from the platter's ends, corners 12% of the width; 16:9 rather than
 *               tvOS's 5:3, the shape of an Android TV banner, so a banner shows whole
 *   next row    peeks 20 below the platter; rows are an icon plus 40 apart
 *   shelf row   an app's Top Shelf content: a row 150 tall ending 54 above the platter, from the platter's first
 *               icon, cards 28 apart; a poster is the row's height, a square 0.85 of it, a wide card 0.6 (see
 *               {@link ShelfLayout}), their tops in line, and a row without posters lowered so its cards still end
 *               there; each section's title 12 sp, resting 26 above its first card and rising by the focused card's
 *               growth (20 when open) while that card is under it; 46 is kept free above the cards for that. A
 *               focused card's neighbours slide apart by its growth, and the row keeps it, and 48 of the next card,
 *               inside the platter's edges
 *   shelf open  focus in the shelf row: the room above its cards moves up to y 98, just under the title, and the
 *               row grows to 200 tall; the focused card's name ends near y 383, so the platter stays where it is
 * </pre>
 */
final class HomeMetrics {
    static final int COLUMNS = 6;
    static final float FOCUS_SCALE = 1.2f;

    final float dp;
    final int screenW, screenH;
    final int sideMargin, platterPad, gap, iconW, iconH, iconRadius;
    final int platterTop, platterRadius, platterInsetV;
    final int rowPitch, cellW, gridPadH, firstRowTop;
    /** Where a lower row's icons sit once the grid scrolls: below the pills, with the row above off screen. */
    final int scrolledRowTop;
    final int titleX, titleY;
    final int pillTop, pillRight, pillH;
    /**
     * The Top Shelf's row of content: cards shelfCardH tall at shelfRowTop, shelfLabelGap reserved above them from
     * shelfLabelTop, and each section title shelfLabelRest above its card while no focused card is under it.
     */
    final int shelfLabelTop, shelfRowTop, shelfCardH, shelfGap, shelfLabelGap, shelfLabelRest;
    /** The same once focus is in the row. */
    final int shelfLabelTopOpen, shelfCardHOpen;
    /** How much of the card after (or before) the focused one the row keeps on screen. */
    final int shelfPeek;

    HomeMetrics(Resources res) {
        DisplayMetrics m = res.getDisplayMetrics();
        screenW = m.widthPixels;
        screenH = m.heightPixels;
        float canvasDp = screenW / m.density;
        dp = m.density * (canvasDp / 960f);
        sideMargin = px(28);
        platterPad = px(24);
        gap = px(24);
        iconW = (screenW - 2 * sideMargin - 2 * platterPad - (COLUMNS - 1) * gap) / COLUMNS;
        iconH = Math.round(iconW * 9f / 16f);
        iconRadius = Math.round(iconW * 0.12f);
        platterTop = Math.round(screenH * (394f / 540f));
        platterInsetV = px(20);
        platterRadius = Math.round(iconRadius * FOCUS_SCALE + platterInsetV - iconH * (FOCUS_SCALE - 1f) / 2f);
        rowPitch = iconH + 2 * platterInsetV;
        cellW = iconW + gap;
        gridPadH = sideMargin + platterPad - gap / 2;
        firstRowTop = platterTop + platterInsetV;
        scrolledRowTop = px(96);
        titleX = px(45);
        titleY = px(36);
        pillTop = px(32);
        pillRight = px(30);
        pillH = px(28);
        shelfCardH = px(150);
        shelfCardHOpen = px(200);
        // The title's line and some air, then room for it to rise by as much as a focused open card grows upward.
        shelfLabelRest = px(16) + px(10);
        shelfLabelGap = shelfLabelRest + focusGrowth(shelfCardHOpen);
        shelfRowTop = platterTop - px(54) - shelfCardH;
        shelfLabelTop = shelfRowTop - shelfLabelGap;
        shelfGap = px(28);
        shelfLabelTopOpen = px(98);
        shelfPeek = px(48);
    }

    int px(float dps) {
        return Math.round(dps * dp);
    }

    /** How far a focused card {@code cardH} tall grows past each edge. */
    static int focusGrowth(int cardH) {
        return Math.round(cardH * (FOCUS_SCALE - 1f) / 2f);
    }

    /** Where the name under a {@code cardH} tall card starts: just below the card at its focused size. */
    int labelTop(int cardH) {
        return cardH + focusGrowth(cardH) + px(6);
    }

    /** The grid's scroll offset that puts row {@code row} where it belongs: row 0 on the platter, others up top. */
    int scrollFor(int row) {
        return row <= 0 ? 0 : firstRowTop + row * rowPitch - scrolledRowTop;
    }
}

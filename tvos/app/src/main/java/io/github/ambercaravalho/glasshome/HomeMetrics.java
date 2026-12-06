package io.github.ambercaravalho.glasshome;

import android.content.res.Resources;
import android.util.DisplayMetrics;

/**
 * The tvOS 27 home screen's geometry, measured on a 960 x 540 dp screen and scaled to this one. All values are pixels.
 *
 * <pre>
 *   title       x 45, baseline box at y 36, 44 sp bold
 *   status pill 28 tall, 32 from the top, 30 from the right; Inputs, when shown, is a segment of it
 *   platter     28 from each side, top at y 394, 20 above and below the icons; its corners are concentric with the
 *               focused icon's (about 30), which is what the screenshot shows
 *   icons       6 a row, 24 apart and 24 in from the platter's ends, 5:3, corners 12% of the width
 *   next row    peeks 20 below the platter; rows are an icon plus 40 apart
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
    final int titleX, titleY, titleSp;
    final int pillTop, pillRight, pillH;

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
        iconH = Math.round(iconW * 0.6f);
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
        titleSp = 44;
        pillTop = px(32);
        pillRight = px(30);
        pillH = px(28);
    }

    int px(float dps) {
        return Math.round(dps * dp);
    }

    /** The grid's scroll offset that puts row {@code row} where it belongs: row 0 on the platter, others up top. */
    int scrollFor(int row) {
        return row <= 0 ? 0 : firstRowTop + row * rowPitch - scrolledRowTop;
    }
}

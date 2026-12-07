package io.github.ambercaravalho.glasshome;

/**
 * Home's colors, shared by every screen. Text and icons on glass take {@code R.color.glass_ink} instead, which turns
 * dark on a focused fill.
 */
final class HomeStyle {
    /** Text on a picture or a scrim: titles, then secondary text, then the names under focused cards. */
    static final int TEXT = 0xFFFFFFFF, TEXT_SECONDARY = 0xB3FFFFFF, TEXT_LABEL = 0xF2FFFFFF;
    /** Secondary text on glass is the ink at this alpha, so it still turns dark with the fill. */
    static final float INK_SECONDARY_ALPHA = 0.7f;
    /** Text shadows: soft on Home's own pictures, stronger on the screensaver's photos and the edit hint. */
    static final int SHADOW_SOFT = 0x80000000, SHADOW_STRONG = 0x99000000;
    /** A text field's hint. */
    static final int HINT = 0xFF8E8E93;
    /** Controls on glass are fills, not glass of their own: faint at rest, bright when focused. */
    static final int FILL = 0x1FFFFFFF, FILL_FOCUSED = 0xF2FFFFFF;
    /** The dimming between Home and an overlay's panel; Home's snapshot for the panel's glass is darkened to match. */
    static final int OVERLAY_SCRIM = 0x66000000;
    /** Over the blurred wallpaper behind full-screen Home Settings. */
    static final int PAGE_SCRIM = 0x99000000;
    /** An input with something plugged in. */
    static final int CONNECTED = 0xFF30D158;
    /** Something waiting for the owner, such as a software update: tvOS's red badge. */
    static final int BADGE = 0xFFFF453A;

    private HomeStyle() {
    }
}

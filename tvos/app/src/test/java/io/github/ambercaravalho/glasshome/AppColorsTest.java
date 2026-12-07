package io.github.ambercaravalho.glasshome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;

/** The Top Shelf backdrop's colors, from art like the apps' own. */
public class AppColorsTest {
    private static final int BLACK = 0xFF000000, WHITE = 0xFFFFFFFF, SPOTIFY = 0xFF1DB954, CLEAR = 0x00000000;

    /** A banner: {@code background} with {@code n} pixels of each of {@code marks}. */
    private static int[] art(int background, int n, int... marks) {
        int[] px = new int[48 * 27];
        Arrays.fill(px, background);
        int at = 0;
        for (int m : marks) for (int i = 0; i < n; i++) px[at++] = m;
        return px;
    }

    private static float hue(int c) {
        float[] hsv = new float[3];
        AppColors.toHsv(c, hsv);
        return hsv[0];
    }

    @Test
    public void spotifyIsGreenOnDark() {
        AppColors c = AppColors.from(art(BLACK, 120, SPOTIFY, WHITE));
        assertFalse(c.neutral);
        assertTrue(c.dark);
        assertEquals(hue(SPOTIFY), hue(c.primary), 8f);
        assertTrue("a second color beside it", Math.abs(hue(c.secondary) - hue(c.primary)) > 10f);
    }

    @Test
    public void aBrandColorBeatsALargeWhiteField() {
        AppColors c = AppColors.from(art(WHITE, 80, 0xFFE50914));
        assertFalse(c.neutral);
        assertFalse(c.dark);
        float h = hue(c.primary);
        assertTrue("red, not " + h, h < 10f || h > 350f);
    }

    @Test
    public void twoBrandColorsAreBothUsed() {
        AppColors c = AppColors.from(art(BLACK, 200, 0xFF1A73E8, 0xFFFBBC04));
        float blue = hue(0xFF1A73E8), yellow = hue(0xFFFBBC04);
        float a = hue(c.primary), b = hue(c.secondary);
        assertEquals("the more vivid yellow leads", yellow, a, 8f);
        assertEquals(blue, b, 8f);
    }

    @Test
    public void whiteOnBlackIsTheNeutralSlate() {
        AppColors c = AppColors.from(art(BLACK, 200, WHITE));
        assertTrue(c.neutral);
        assertTrue(c.dark);
        assertEquals(AppColors.NEUTRAL.primary, c.primary);
    }

    @Test
    public void transparentPixelsDontCount() {
        AppColors c = AppColors.from(art(CLEAR, 40, SPOTIFY));
        assertFalse(c.neutral);
        assertEquals(hue(SPOTIFY), hue(c.primary), 8f);
        assertTrue(AppColors.from(art(CLEAR, 0)).neutral);
        assertTrue(AppColors.from(new int[0]).neutral);
    }

    @Test
    public void aSingleColorGetsANeighbouringSecond() {
        AppColors c = AppColors.from(art(0xFF6A1B9A, 0));
        assertFalse(c.neutral);
        float d = Math.abs(hue(c.secondary) - hue(c.primary));
        assertTrue(d > 20f && d < 45f);
    }

    @Test
    public void toneKeepsTheHue() {
        int t = AppColors.tone(SPOTIFY, 0.5f, 0.2f);
        float[] hsv = new float[3];
        AppColors.toHsv(t, hsv);
        assertEquals(hue(SPOTIFY), hsv[0], 3f);
        assertEquals(0.5f, hsv[1], 0.02f);
        assertEquals(0.2f, hsv[2], 0.01f);
    }

    @Test
    public void hsvRoundTrips() {
        for (int c : new int[] {SPOTIFY, 0xFFE50914, 0xFF1A73E8, 0xFFFBBC04, 0xFF808080}) {
            float[] hsv = new float[3];
            AppColors.toHsv(c, hsv);
            int back = AppColors.fromHsv(hsv[0], hsv[1], hsv[2]);
            for (int shift = 0; shift <= 16; shift += 8) {
                assertEquals(Integer.toHexString(c), (c >> shift) & 0xFF, (back >> shift) & 0xFF, 1);
            }
        }
    }
}

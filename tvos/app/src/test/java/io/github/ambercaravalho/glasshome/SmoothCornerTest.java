package io.github.ambercaravalho.glasshome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** The continuous-corner geometry: where corners start and end, symmetry, smoothness, and when they fit. */
public class SmoothCornerTest {
    private static final float E = SmoothCorner.EXTENT;

    @Test
    public void cornersStartAndEndOnTheEdges() {
        float[] p = new float[2];
        float l = 10, t = 20, r = 210, b = 120, rad = 16;
        SmoothCorner.map(SmoothCorner.TOP_RIGHT, l, t, r, b, rad, E, 0f, p);
        assertEquals(r - E * rad, p[0], 1e-3f);
        assertEquals(t, p[1], 1e-3f);
        SmoothCorner.map(SmoothCorner.TOP_RIGHT, l, t, r, b, rad, 0f, E, p);
        assertEquals(r, p[0], 1e-3f);
        assertEquals(t + E * rad, p[1], 1e-3f);
        SmoothCorner.map(SmoothCorner.BOTTOM_RIGHT, l, t, r, b, rad, 0f, E, p);
        assertEquals(r - E * rad, p[0], 1e-3f);
        assertEquals(b, p[1], 1e-3f);
        SmoothCorner.map(SmoothCorner.BOTTOM_LEFT, l, t, r, b, rad, 0f, E, p);
        assertEquals(l, p[0], 1e-3f);
        assertEquals(b - E * rad, p[1], 1e-3f);
        SmoothCorner.map(SmoothCorner.TOP_LEFT, l, t, r, b, rad, 0f, E, p);
        assertEquals(l + E * rad, p[0], 1e-3f);
        assertEquals(t, p[1], 1e-3f);
    }

    @Test
    public void cornerIsSymmetricAboutItsDiagonal() {
        float[][] s = SmoothCorner.SEGMENTS;
        // Segment 0 mirrored (u and v swapped, traversed backwards) is segment 2, and segment 1 mirrors itself.
        assertEquals(s[0][0], s[2][3], 1e-6f);
        assertEquals(s[0][2], s[2][1], 1e-6f);
        assertEquals(s[0][4], s[1][5], 1e-6f);
        assertEquals(s[0][5], s[1][4], 1e-6f);
        assertEquals(s[1][0], s[1][3], 1e-6f);
        assertEquals(s[1][1], s[1][2], 1e-6f);
    }

    @Test
    public void cornerLeavesAndJoinsTheEdgesTangentially() {
        float[][] s = SmoothCorner.SEGMENTS;
        assertEquals(0f, s[0][1], 0f);
        assertEquals(0f, s[2][2], 0f);
        // At the joins between segments the direction turns by only a few degrees (the published constants are a
        // measurement, not a closed form).
        assertTrue(turn(s[0][2], s[0][3], s[0][4], s[0][5], s[1][0], s[1][1]) < 4.0);
        assertTrue(turn(s[1][2], s[1][3], s[1][4], s[1][5], s[2][0], s[2][1]) < 4.0);
    }

    @Test
    public void middleOfTheCornerSitsOnTheDiagonalNearACircle() {
        float[] start = SmoothCorner.SEGMENTS[0], m = SmoothCorner.SEGMENTS[1];
        float u = SmoothCorner.cubic(start[4], m[0], m[2], m[4], 0.5f);
        float v = SmoothCorner.cubic(start[5], m[1], m[3], m[5], 0.5f);
        assertEquals(u, v, 1e-5f);
        float circle = (float) (1 - Math.sqrt(0.5));
        assertEquals(circle, u, 0.01f);
    }

    @Test
    public void fitsOnlyWithRoomForTheLongerCurve() {
        assertTrue(SmoothCorner.fits(760, 113, 30));
        assertFalse(SmoothCorner.fits(80, 28, 14));
        assertFalse(SmoothCorner.fits(100, 100, 0));
    }

    /** The angle in degrees between the incoming direction (a to b) and the outgoing one (b to c). */
    private static double turn(float ax, float ay, float bx, float by, float cx, float cy) {
        double in = Math.atan2(by - ay, bx - ax), out = Math.atan2(cy - by, cx - bx);
        double d = Math.toDegrees(Math.abs(out - in));
        return d > 180 ? 360 - d : d;
    }
}

package io.github.ambercaravalho.glasshome;

/**
 * The geometry of Apple's continuous ("squircle") corners, in plain arithmetic so the JVM tests can check it.
 *
 * <p>A corner of radius r starts {@link #EXTENT} r before the corner along one edge and ends as far along the next,
 * as three cubic Béziers whose curvature ramps up instead of jumping as a circular arc's does. The control points
 * are the widely used reverse-engineering of UIKit's rounded-rect path. They are written in corner units:
 * {@code u} is the distance back along the edge the path arrives on, {@code v} the distance along the edge it leaves
 * on, both divided by r.
 */
final class SmoothCorner {
    static final float EXTENT = 1.52866483f;

    /** Each row: control 1 (u, v), control 2 (u, v), end (u, v). The corner starts at (EXTENT, 0). */
    static final float[][] SEGMENTS = {
            {1.08849323f, 0f, 0.86840689f, 0f, 0.63149399f, 0.07491100f},
            {0.37282392f, 0.16905899f, 0.16905899f, 0.37282392f, 0.07491100f, 0.63149399f},
            {0f, 0.86840689f, 0f, 1.08849323f, 0f, EXTENT},
    };

    static final int TOP_RIGHT = 0, BOTTOM_RIGHT = 1, BOTTOM_LEFT = 2, TOP_LEFT = 3;

    private SmoothCorner() {
    }

    /** Whether a w x h rectangle has room for continuous corners of radius r; otherwise they are drawn circular. */
    static boolean fits(float w, float h, float r) {
        return r > 0f && EXTENT * r <= Math.min(w, h) / 2f + 1e-3f;
    }

    /**
     * Corner units to canvas coordinates for one corner of the rectangle, going clockwise: the top-right corner
     * arrives along the top edge and leaves down the right one, and so on round.
     */
    static void map(int corner, float left, float top, float right, float bottom, float r, float u, float v,
                    float[] out) {
        switch (corner) {
            case TOP_RIGHT:
                out[0] = right - u * r;
                out[1] = top + v * r;
                break;
            case BOTTOM_RIGHT:
                out[0] = right - v * r;
                out[1] = bottom - u * r;
                break;
            case BOTTOM_LEFT:
                out[0] = left + u * r;
                out[1] = bottom - v * r;
                break;
            default:
                out[0] = left + v * r;
                out[1] = top + u * r;
                break;
        }
    }

    /** A point on a cubic Bézier, one coordinate at a time. */
    static float cubic(float p0, float p1, float p2, float p3, float t) {
        float s = 1f - t;
        return s * s * s * p0 + 3f * s * s * t * p1 + 3f * s * t * t * p2 + t * t * t * p3;
    }

    /** The derivative of a cubic Bézier, one coordinate at a time. */
    static float cubicSlope(float p0, float p1, float p2, float p3, float t) {
        float s = 1f - t;
        return 3f * s * s * (p1 - p0) + 6f * s * t * (p2 - p1) + 3f * t * t * (p3 - p2);
    }
}

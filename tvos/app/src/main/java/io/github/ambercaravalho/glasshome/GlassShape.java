package io.github.ambercaravalho.glasshome;

import android.graphics.Outline;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Build;

/**
 * The outline of glass, cards and fills: a rectangle with Apple's continuous corners ({@link SmoothCorner}) when it
 * has room for them, and with circular corners (a capsule, at half the height) when it does not.
 */
final class GlassShape {
    /** Scratch points for build(), which only ever runs on the main thread. */
    private static final float[] P = new float[2], C1 = new float[2], C2 = new float[2];

    private GlassShape() {
    }

    /** Replaces {@code out} with the shape of {@code r} at corner radius {@code radius}, clockwise. */
    static Path build(Path out, RectF r, float radius) {
        out.reset();
        float w = r.width(), h = r.height();
        if (w <= 0f || h <= 0f) return out;
        float rad = Math.max(0f, Math.min(radius, Math.min(w, h) / 2f));
        if (rad <= 0f) {
            out.addRect(r, Path.Direction.CW);
            return out;
        }
        if (!SmoothCorner.fits(w, h, rad)) {
            out.addRoundRect(r, rad, rad, Path.Direction.CW);
            return out;
        }
        float[] p = P, c1 = C1, c2 = C2;
        SmoothCorner.map(SmoothCorner.TOP_LEFT, r.left, r.top, r.right, r.bottom, rad, 0f, SmoothCorner.EXTENT, p);
        out.moveTo(p[0], p[1]);
        for (int corner = SmoothCorner.TOP_RIGHT; corner <= SmoothCorner.TOP_LEFT; corner++) {
            SmoothCorner.map(corner, r.left, r.top, r.right, r.bottom, rad, SmoothCorner.EXTENT, 0f, p);
            out.lineTo(p[0], p[1]);
            for (float[] s : SmoothCorner.SEGMENTS) {
                SmoothCorner.map(corner, r.left, r.top, r.right, r.bottom, rad, s[0], s[1], c1);
                SmoothCorner.map(corner, r.left, r.top, r.right, r.bottom, rad, s[2], s[3], c2);
                SmoothCorner.map(corner, r.left, r.top, r.right, r.bottom, rad, s[4], s[5], p);
                out.cubicTo(c1[0], c1[1], c2[0], c2[1], p[0], p[1]);
            }
        }
        out.close();
        return out;
    }

    /** Sets a view's outline (for its shadow) to the shape, where the platform can take a path. */
    static void outline(Outline outline, Path path, RectF r, float radius) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            outline.setPath(path);
        } else if (path.isConvex()) {
            setConvex(outline, path);
        } else {
            outline.setRoundRect(Math.round(r.left), Math.round(r.top), Math.round(r.right), Math.round(r.bottom), radius);
        }
    }

    @SuppressWarnings("deprecation")
    private static void setConvex(Outline outline, Path path) {
        outline.setConvexPath(path);
    }
}

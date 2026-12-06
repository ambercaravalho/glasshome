package io.github.ambercaravalho.glasshome;

/**
 * The triangle mesh that bends the backdrop along a glass shape's edge, for {@code Canvas.drawVertices}. Rings of
 * vertices follow the outline ({@link GlassShape}'s, at the origin) inward across the lens band; each vertex
 * samples the backdrop from {@link LensProfile#sampleDepth} inside the edge. Plain arithmetic, so the JVM tests can
 * check it; rebuilt only when the size, radius or strength changes.
 */
final class LensMesh {
    /** drawVertices takes 16-bit indices. */
    private static final int MAX_VERTICES = 32000;

    float[] verts = new float[0], texs = new float[0];
    short[] indices = new short[0];
    /** Outline points and inward normals, {@code count} of each. */
    float[] px = new float[0], py = new float[0], nx = new float[0], ny = new float[0];
    int count, indexCount;
    float band;

    private float w = -1f, h, radius, amount = -1f, step;
    private final float[] p = new float[2], c1 = new float[2], c2 = new float[2], e = new float[2];

    /** Builds the mesh for a w x h shape at the origin. Returns false when there is no band to draw. */
    boolean update(float w, float h, float radius, float amount, float step) {
        if (w == this.w && h == this.h && radius == this.radius && amount == this.amount && step == this.step) {
            return indexCount > 0;
        }
        this.w = w;
        this.h = h;
        this.radius = radius;
        this.amount = amount;
        this.step = step;
        indexCount = 0;
        float rad = Math.max(0f, Math.min(radius, Math.min(w, h) / 2f));
        band = LensProfile.band(rad, w, h);
        if (w <= 0f || h <= 0f || rad <= 0f || band < 1f || amount <= 0f) return false;

        float perimeter = 2f * (w + h);
        float s = Math.max(Math.max(1f, step), perimeter * (LensProfile.RINGS + 1) / MAX_VERTICES);
        outline(w, h, rad, s);

        int rings = LensProfile.RINGS + 1, n = count;
        if (verts.length != 2 * n * rings) {
            verts = new float[2 * n * rings];
            texs = new float[2 * n * rings];
            indices = new short[6 * n * LensProfile.RINGS];
        }
        for (int k = 0; k < rings; k++) {
            float d = LensProfile.ringDepth(k, band), sd = LensProfile.sampleDepth(d, band, amount);
            for (int i = 0; i < n; i++) {
                int o = 2 * (k * n + i);
                verts[o] = px[i] + nx[i] * d;
                verts[o + 1] = py[i] + ny[i] * d;
                texs[o] = px[i] + nx[i] * sd;
                texs[o + 1] = py[i] + ny[i] * sd;
            }
        }
        int q = 0;
        for (int k = 0; k < LensProfile.RINGS; k++) {
            for (int i = 0; i < n; i++) {
                int a = k * n + i, b = k * n + (i + 1) % n;
                indices[q++] = (short) a;
                indices[q++] = (short) b;
                indices[q++] = (short) (a + n);
                indices[q++] = (short) b;
                indices[q++] = (short) (b + n);
                indices[q++] = (short) (a + n);
            }
        }
        indexCount = q;
        return true;
    }

    /** Samples the outline clockwise from the top edge, about {@code step} apart, with inward unit normals. */
    private void outline(float w, float h, float rad, float step) {
        boolean smooth = SmoothCorner.fits(w, h, rad);
        float ext = smooth ? SmoothCorner.EXTENT * rad : rad;
        int perCorner = Math.max(6, (int) Math.ceil(1.6f * ext / step));
        if (smooth) perCorner = (perCorner + 2) / 3 * 3;
        int edges = (int) Math.ceil(2f * Math.max(0f, w - 2f * ext) / step) + (int) Math.ceil(2f * Math.max(0f, h - 2f * ext) / step) + 4;
        int max = 4 * perCorner + edges;
        if (px.length < max) {
            px = new float[max];
            py = new float[max];
            nx = new float[max];
            ny = new float[max];
        }
        count = 0;
        for (int corner = SmoothCorner.TOP_RIGHT; corner <= SmoothCorner.TOP_LEFT; corner++) {
            int previous = (corner + 3) % 4;
            cornerEnd(previous, w, h, rad, smooth, e);
            cornerPoint(corner, w, h, rad, smooth, 0f, p, c1);
            float dx = p[0] - e[0], dy = p[1] - e[1], len = (float) Math.hypot(dx, dy);
            int m = (int) Math.ceil(len / step);
            for (int j = 0; j < m && len > 1e-3f; j++) {
                float t = j / (float) m;
                add(e[0] + dx * t, e[1] + dy * t, -dy / len, dx / len);
            }
            for (int j = 0; j < perCorner; j++) {
                cornerPoint(corner, w, h, rad, smooth, j / (float) perCorner, p, c1);
                add(p[0], p[1], c1[0], c1[1]);
            }
        }
    }

    private void add(float x, float y, float nX, float nY) {
        px[count] = x;
        py[count] = y;
        nx[count] = nX;
        ny[count] = nY;
        count++;
    }

    /** Where a corner ends, on the edge it leaves along. */
    private void cornerEnd(int corner, float w, float h, float rad, boolean smooth, float[] out) {
        if (smooth) {
            SmoothCorner.map(corner, 0f, 0f, w, h, rad, 0f, SmoothCorner.EXTENT, out);
        } else {
            double a = (corner * 90.0) * Math.PI / 180.0;
            out[0] = centreX(corner, w, rad) + rad * (float) Math.cos(a);
            out[1] = centreY(corner, h, rad) + rad * (float) Math.sin(a);
        }
    }

    /** A point a share {@code t} of the way round a corner, and the inward unit normal there. */
    private void cornerPoint(int corner, float w, float h, float rad, boolean smooth, float t, float[] out,
                             float[] normal) {
        if (!smooth) {
            double a = (corner * 90.0 - 90.0 + 90.0 * t) * Math.PI / 180.0;
            float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
            out[0] = centreX(corner, w, rad) + rad * cos;
            out[1] = centreY(corner, h, rad) + rad * sin;
            normal[0] = -cos;
            normal[1] = -sin;
            return;
        }
        float[][] seg = SmoothCorner.SEGMENTS;
        int i = Math.min(2, (int) (t * 3f));
        float tt = t * 3f - i;
        float u0 = i == 0 ? SmoothCorner.EXTENT : seg[i - 1][4], v0 = i == 0 ? 0f : seg[i - 1][5];
        float[] s = seg[i];
        float u = SmoothCorner.cubic(u0, s[0], s[2], s[4], tt), v = SmoothCorner.cubic(v0, s[1], s[3], s[5], tt);
        float du = SmoothCorner.cubicSlope(u0, s[0], s[2], s[4], tt);
        float dv = SmoothCorner.cubicSlope(v0, s[1], s[3], s[5], tt);
        SmoothCorner.map(corner, 0f, 0f, w, h, rad, u, v, out);
        float dx, dy;
        switch (corner) {
            case SmoothCorner.TOP_RIGHT:
                dx = -du;
                dy = dv;
                break;
            case SmoothCorner.BOTTOM_RIGHT:
                dx = -dv;
                dy = -du;
                break;
            case SmoothCorner.BOTTOM_LEFT:
                dx = du;
                dy = -dv;
                break;
            default:
                dx = dv;
                dy = du;
                break;
        }
        float len = (float) Math.hypot(dx, dy);
        normal[0] = len > 0f ? -dy / len : 0f;
        normal[1] = len > 0f ? dx / len : 0f;
    }

    private static float centreX(int corner, float w, float rad) {
        return corner == SmoothCorner.TOP_RIGHT || corner == SmoothCorner.BOTTOM_RIGHT ? w - rad : rad;
    }

    private static float centreY(int corner, float h, float rad) {
        return corner == SmoothCorner.BOTTOM_RIGHT || corner == SmoothCorner.BOTTOM_LEFT ? h - rad : rad;
    }
}

package io.github.ambercaravalho.glasshome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** The lens profile and the mesh built from it. */
public class LensTest {
    @Test
    public void profileJoinsTheInteriorWithoutAStepOrKink() {
        float b = 20f;
        assertEquals(b, LensProfile.sampleDepth(b, b, 1f), 1e-4f);
        assertEquals(30f, LensProfile.sampleDepth(30f, b, 1f), 0f);
        float slope = (LensProfile.sampleDepth(b, b, 1f) - LensProfile.sampleDepth(b - 0.01f, b, 1f)) / 0.01f;
        assertEquals(1f, slope, 0.01f);
    }

    @Test
    public void profilePullsInwardAndFoldsNearTheEdge() {
        float b = 20f;
        assertEquals(LensProfile.PULL * b, LensProfile.sampleDepth(0f, b, 1f), 1e-4f);
        for (float d = 0f; d <= b; d += 0.5f) {
            assertTrue(LensProfile.sampleDepth(d, b, 1f) >= d);
        }
        assertTrue(LensProfile.sampleDepth(2f, b, 1f) < LensProfile.sampleDepth(0f, b, 1f));
    }

    @Test
    public void profileIsFlatAtZeroStrength() {
        for (float d = 0f; d <= 30f; d += 1f) assertEquals(d, LensProfile.sampleDepth(d, 20f, 0f), 0f);
    }

    @Test
    public void bandFollowsTheRadiusAndFitsTheShape() {
        assertEquals(0.47f * 60f, LensProfile.band(60f, 1800f, 220f), 1e-4f);
        assertEquals(0.3f * 56f, LensProfile.band(28f * 2f, 200f, 56f), 1e-4f);
        assertEquals(0f, LensProfile.ringDepth(0, 10f), 0f);
        assertEquals(10f, LensProfile.ringDepth(LensProfile.RINGS, 10f), 1e-5f);
        assertTrue(LensProfile.ringDepth(1, 10f) < 10f / LensProfile.RINGS);
    }

    @Test
    public void meshStaysInsideTheShapeForPlatterAndPill() {
        check(1800f, 226f, 60f);
        check(240f, 56f, 28f);
        check(560f, 700f, 56f);
    }

    @Test
    public void meshIsEmptyWithoutABand() {
        LensMesh mesh = new LensMesh();
        assertFalse(mesh.update(200f, 100f, 0f, 1f, 8f));
        assertFalse(mesh.update(200f, 100f, 30f, 0f, 8f));
    }

    private static void check(float w, float h, float radius) {
        LensMesh mesh = new LensMesh();
        assertTrue(mesh.update(w, h, radius, 1f, 8f));
        int n = mesh.count;
        assertEquals(2 * n * (LensProfile.RINGS + 1), mesh.verts.length);
        assertEquals(6 * n * LensProfile.RINGS, mesh.indexCount);
        assertTrue(mesh.verts.length / 2 < 32768);
        for (int i = 0; i < n; i++) {
            assertEquals(1f, (float) Math.hypot(mesh.nx[i], mesh.ny[i]), 1e-3f);
            // Normals point inward: a step along one lands closer to the centre.
            float before = (float) Math.hypot(mesh.px[i] - w / 2, mesh.py[i] - h / 2);
            float after = (float) Math.hypot(mesh.px[i] + mesh.nx[i] - w / 2, mesh.py[i] + mesh.ny[i] - h / 2);
            assertTrue(after < before);
            if (i > 0) {
                float gap = (float) Math.hypot(mesh.px[i] - mesh.px[i - 1], mesh.py[i] - mesh.py[i - 1]);
                assertTrue(gap < 12f);
            }
        }
        for (int i = 0; i < mesh.verts.length; i += 2) {
            inside(mesh.verts[i], mesh.verts[i + 1], w, h);
            inside(mesh.texs[i], mesh.texs[i + 1], w, h);
        }
        // The innermost ring samples where it sits, so the lens meets the flat interior seamlessly.
        int inner = 2 * n * LensProfile.RINGS;
        for (int i = inner; i < mesh.verts.length; i++) assertEquals(mesh.verts[i], mesh.texs[i], 1e-3f);
    }

    private static void inside(float x, float y, float w, float h) {
        assertTrue(x >= -1e-3f && x <= w + 1e-3f);
        assertTrue(y >= -1e-3f && y <= h + 1e-3f);
    }
}

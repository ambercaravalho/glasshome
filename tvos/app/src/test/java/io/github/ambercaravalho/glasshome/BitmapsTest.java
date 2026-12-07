package io.github.ambercaravalho.glasshome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** The downsampling step: a power of two that never leaves the picture smaller than where it is shown. */
public class BitmapsTest {
    @Test
    public void smallPicturesAreNotSampled() {
        assertEquals(1, Bitmaps.sampleSize(1920, 1080, 1920, 1080));
        assertEquals(1, Bitmaps.sampleSize(800, 600, 1920, 1080));
        assertEquals(1, Bitmaps.sampleSize(3839, 2159, 1920, 1080));
    }

    @Test
    public void largePicturesHalveWhileTheyStillCover() {
        assertEquals(2, Bitmaps.sampleSize(3840, 2160, 1920, 1080));
        assertEquals(4, Bitmaps.sampleSize(8000, 6000, 1920, 1080));
        assertEquals(8, Bitmaps.sampleSize(16000, 9000, 1920, 1080));
    }

    @Test
    public void theShorterSideDecides() {
        assertEquals(1, Bitmaps.sampleSize(8000, 1500, 1920, 1080));
        assertEquals(2, Bitmaps.sampleSize(1500 * 4, 2200, 1280, 1080));
    }

    @Test
    public void resultStillCoversTheTarget() {
        int[][] cases = {{4032, 3024, 1920, 1080}, {6000, 4000, 1280, 720}, {12000, 800, 640, 360}};
        for (int[] c : cases) {
            int s = Bitmaps.sampleSize(c[0], c[1], c[2], c[3]);
            assertEquals(0, s & (s - 1));
            assertTrue(c[0] / s >= c[2] || s == 1);
            assertTrue(c[1] / s >= c[3] || s == 1);
        }
    }

    @Test
    public void unmeasuredTargetDoesNotLoopForever() {
        assertEquals(1024, Bitmaps.sampleSize(1024, 1024, 0, 0));
        assertEquals(1, Bitmaps.sampleSize(1, 1, -5, 0));
    }
}

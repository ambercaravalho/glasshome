package io.github.ambercaravalho.glasshome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * The glass mix: shares that add up, the layer alphas that reproduce them, materialisation, adaptation and the blend
 * between dark and light.
 */
public class GlassRecipeTest {
    private static final GlassRecipe[] ALL = {GlassRecipe.DARK, GlassRecipe.LIGHT, GlassRecipe.CLEAR,
            GlassRecipe.FOCUSED, GlassRecipe.FROSTED};

    @Test
    public void sharesAddUpToOne() {
        for (GlassRecipe r : ALL) assertEquals(1f, r.sharp + r.blurred + r.tint, 1e-4f);
    }

    @Test
    public void layerAlphasReproduceTheShares() {
        for (GlassRecipe r : ALL) {
            // Blurred drawn opaque, sharp over it, tint over both.
            float a = r.sharpAlpha(1f), t = r.tintAlpha(1f);
            assertEquals(r.sharp, (1f - t) * a, 1e-4f);
            assertEquals(r.blurred, (1f - t) * (1f - a), 1e-4f);
            assertEquals(r.tint, t, 1e-4f);
        }
    }

    @Test
    public void materialisingStartsAsThePlainBackdrop() {
        for (GlassRecipe r : ALL) {
            assertEquals(1f, r.sharpAlpha(0f), 1e-6f);
            assertEquals(0f, r.tintAlpha(0f), 1e-6f);
        }
        float half = GlassRecipe.DARK.sharpAlpha(0.5f);
        assertTrue(half < 1f && half > GlassRecipe.DARK.sharpAlpha(1f));
    }

    @Test
    public void clearGlassDimsOnlyBrightContent() {
        assertEquals(0f, GlassRecipe.clearDim(0.2f), 1e-6f);
        assertEquals(GlassRecipe.CLEAR_DIM, GlassRecipe.clearDim(0.9f), 1e-6f);
        float mid = GlassRecipe.clearDim(0.6f);
        assertTrue(mid > 0f && mid < GlassRecipe.CLEAR_DIM);
    }

    @Test
    public void smallGlassFlipsWithoutFlickering() {
        assertFalse(GlassRecipe.lightFor(0.5f, false));
        assertTrue(GlassRecipe.lightFor(0.5f, true));
        assertTrue(GlassRecipe.lightFor(0.7f, false));
        assertFalse(GlassRecipe.lightFor(0.3f, true));
    }

    @Test
    public void flippingGlassMixesBetweenItsKinds() {
        assertSame(GlassRecipe.DARK, GlassRecipe.mix(GlassRecipe.DARK, GlassRecipe.LIGHT, 0f));
        assertSame(GlassRecipe.LIGHT, GlassRecipe.mix(GlassRecipe.DARK, GlassRecipe.LIGHT, 1f));
        GlassRecipe half = GlassRecipe.mix(GlassRecipe.DARK, GlassRecipe.LIGHT, 0.5f);
        assertEquals(1f, half.sharp + half.blurred + half.tint, 1e-4f);
        assertEquals((GlassRecipe.DARK.tint + GlassRecipe.LIGHT.tint) / 2f, half.tint, 1e-4f);
        assertEquals(0xFF000000, half.tintColor & 0xFF000000);
        int red = (half.tintColor >> 16) & 0xFF;
        assertTrue(red > 0x4D && red < 0xF5);
        assertEquals(0xFF808080, GlassRecipe.lerpColor(0xFF000000, 0xFFFFFFFF, 0.5f));
    }

    @Test
    public void largeGlassAndShadowsFollowLuminance() {
        assertTrue(GlassRecipe.largeTint(0.9f) > GlassRecipe.largeTint(0.1f));
        assertTrue(GlassRecipe.shadowAlpha(0.9f) > GlassRecipe.shadowAlpha(0.1f));
    }
}

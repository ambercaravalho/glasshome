package io.github.ambercaravalho.glasshome;

/**
 * What one kind of Liquid Glass shows: a share of the backdrop as it is (sharp), a share through a wide blur, and a
 * share of flat tint, adding up to 1. The Regular weights are the ones measured on iOS 27 glass; Apple publishes
 * none, so they are a starting point for the TV rather than a spec.
 *
 * <p>The surface draws the blurred layer opaque, the sharp layer over it at {@link #sharpAlpha}, then the tint at
 * {@link #tintAlpha}. While glass materialises ({@code p} from 0 to 1) it starts as the plain backdrop and the blur
 * and tint come in, rather than the whole surface fading in.
 */
final class GlassRecipe {
    /** Regular glass over dark content: 41% of a mid-grey that pulls light and dark toward each other. */
    static final GlassRecipe DARK = new GlassRecipe(0.167f, 0.423f, 0.41f, 0xFF4D4D4D);
    /** Regular glass over light content. */
    static final GlassRecipe LIGHT = new GlassRecipe(0.13f, 0.33f, 0.54f, 0xFFF5F5F5);
    /** Clear glass: more of the picture, little tint. Only over media, with {@link #clearDim} under bright parts. */
    static final GlassRecipe CLEAR = new GlassRecipe(0.30f, 0.55f, 0.15f, 0xFFFFFFFF);
    /** Focused glass: bright, but still glass, so a little of the backdrop shows through. */
    static final GlassRecipe FOCUSED = new GlassRecipe(0.04f, 0.14f, 0.82f, 0xFFFFFFFF);
    /** High-contrast text on: frosted and mostly opaque, so text on it stays readable. */
    static final GlassRecipe FROSTED = new GlassRecipe(0f, 0.22f, 0.78f, 0xFF1C1C1E);

    /** Apple's dimming layer for Clear glass over bright content. */
    static final float CLEAR_DIM = 0.35f;

    final float sharp, blurred, tint;
    final int tintColor;

    GlassRecipe(float sharp, float blurred, float tint, int tintColor) {
        this.sharp = sharp;
        this.blurred = blurred;
        this.tint = tint;
        this.tintColor = tintColor;
    }

    /** The sharp layer's alpha over the opaque blurred one, so the two end up in the recipe's proportion. */
    float sharpAlpha(float p) {
        float ws = lerp(1f, sharp, p), wb = blurred * p;
        return ws + wb <= 0f ? 0f : ws / (ws + wb);
    }

    float tintAlpha(float p) {
        return tint * clamp01(p);
    }

    /** Between {@code a} ({@code t} 0) and {@code b} (1): the shares and the tint's colour, for glass changing kind. */
    static GlassRecipe mix(GlassRecipe a, GlassRecipe b, float t) {
        if (t <= 0f) return a;
        if (t >= 1f) return b;
        return new GlassRecipe(lerp(a.sharp, b.sharp, t), lerp(a.blurred, b.blurred, t), lerp(a.tint, b.tint, t),
                lerpColor(a.tintColor, b.tintColor, t));
    }

    /** Each ARGB channel of {@code a} moved toward {@code b} by {@code t}. */
    static int lerpColor(int a, int b, float t) {
        int out = 0;
        for (int shift = 0; shift < 32; shift += 8) {
            int ca = (a >>> shift) & 0xFF, cb = (b >>> shift) & 0xFF;
            out |= Math.round(lerp(ca, cb, t)) << shift;
        }
        return out;
    }

    /** Clear glass's dimming over content of this luminance (0 to 1): none over dark content, 35% over bright. */
    static float clearDim(float luminance) {
        return CLEAR_DIM * smoothstep(0.45f, 0.75f, luminance);
    }

    /**
     * Whether a small surface (a pill) should be light glass over content of this luminance. The thresholds differ
     * by direction, so content near the middle does not make it flicker between the two.
     */
    static boolean lightFor(float luminance, boolean wasLight) {
        return wasLight ? luminance > 0.42f : luminance > 0.62f;
    }

    /** A large surface (Control Center, a menu) does not flip; its dark tint thickens over brighter content. */
    static float largeTint(float luminance) {
        return lerp(0.32f, 0.52f, smoothstep(0.2f, 0.8f, luminance));
    }

    /** The shadow under glass: stronger over bright, busy content, faint over dark. Alpha, 0 to 1. */
    static float shadowAlpha(float luminance) {
        return lerp(0.22f, 0.42f, smoothstep(0.15f, 0.7f, luminance));
    }

    static float lerp(float a, float b, float t) {
        return a + (b - a) * clamp01(t);
    }

    static float clamp01(float v) {
        return v < 0f ? 0f : v > 1f ? 1f : v;
    }

    static float smoothstep(float edge0, float edge1, float x) {
        float t = clamp01((x - edge0) / (edge1 - edge0));
        return t * t * (3f - 2f * t);
    }
}

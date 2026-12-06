package io.github.ambercaravalho.glasshome;

/**
 * How Liquid Glass bends what is behind it near its edge, in plain arithmetic so the JVM tests can check it.
 *
 * <p>Measured on iOS 27: the bending happens in a band about 0.47 of the corner radius deep, pulls content inward
 * (nothing from outside the shape shows inside it), peaks at the edge at a little more than the band's depth, folds
 * over part of the way in, and leaves the interior alone. A point {@code d} inside the edge shows the backdrop from
 * {@link #sampleDepth} inside it: {@code d + pull * band * (1 - d / band)^2} within the band, {@code d} beyond, so
 * the band joins the interior with no step and no kink.
 */
final class LensProfile {
    /** Band depth as a share of the corner radius. */
    static final float BAND = 0.47f;
    /** Peak inward pull, at the edge, as a share of the band's depth. Over 0.5, the mapping folds near the edge. */
    static final float PULL = 1.2f;
    /** Rings of the mesh across the band. */
    static final int RINGS = 6;

    private LensProfile() {
    }

    /** The band's depth for a shape: 0.47 of its corner radius, and never more than 0.3 of its shorter side. */
    static float band(float radius, float w, float h) {
        return Math.max(0f, Math.min(BAND * radius, 0.3f * Math.min(w, h)));
    }

    /** How far inside the edge the backdrop is sampled for a point {@code d} inside it, at lens strength 0 to 1. */
    static float sampleDepth(float d, float band, float amount) {
        if (band <= 0f || d >= band) return d;
        float f = 1f - Math.max(0f, d) / band;
        return Math.max(0f, d) + GlassRecipe.clamp01(amount) * PULL * band * f * f;
    }

    /** The depth of ring {@code k} of {@link #RINGS}: 0 at the edge to the band's depth, closer together near the edge. */
    static float ringDepth(int k, float band) {
        float t = k / (float) RINGS;
        return band * (float) Math.pow(t, 1.5);
    }
}

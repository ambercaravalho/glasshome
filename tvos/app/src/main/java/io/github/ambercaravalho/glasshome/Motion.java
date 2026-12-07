package io.github.ambercaravalho.glasshome;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.os.Build;
import android.view.View;
import android.view.ViewPropertyAnimator;
import android.view.animation.PathInterpolator;

/**
 * Home's motion: whether it animates (not when Android's animator duration scale is off, its version of Reduce
 * Motion, nor when the owner turned Animations off in Home Settings), and the easing, springs, timings and fades
 * every screen shares.
 */
final class Motion {
    /** tvOS's focus ease: quick out of the gate, long settle. */
    static final PathInterpolator EASE = new PathInterpolator(0.2f, 0.9f, 0.25f, 1f);
    /** A card's spring to {@link HomeMetrics#FOCUS_SCALE} and back. */
    static final float FOCUS_STIFFNESS = 520f, FOCUS_DAMPING = 0.68f;
    /** A focused card's name fading in under it, and out again. */
    static final long NAME_IN_MS = 220, NAME_OUT_MS = 120;

    private Motion() {
    }

    static boolean on() {
        return Performance.animations && ValueAnimator.areAnimatorsEnabled();
    }

    static void fade(View v, float alpha, long ms) {
        fade(v, alpha, ms, null);
    }

    /**
     * Fades {@code v} to {@code alpha}, then runs {@code end}. With motion off or {@code ms} 0 it sets the alpha and
     * runs {@code end} at once. Cancels anything else {@code v} was animating.
     */
    static void fade(View v, float alpha, long ms, Runnable end) {
        ViewPropertyAnimator a = start(v, alpha, ms, end);
        if (a != null) a.start();
    }

    /**
     * {@link #fade} through a hardware layer, for a group of views that is costly to draw (a row of cards, a caption
     * over a photo): each frame then only blends the layer. Not for a single picture or a plain view, which fade as
     * cheaply without one.
     */
    static void fadeLayer(View v, float alpha, long ms, Runnable end) {
        ViewPropertyAnimator a = start(v, alpha, ms, end);
        if (a != null) a.withLayer().start();
    }

    private static ViewPropertyAnimator start(View v, float alpha, long ms, Runnable end) {
        v.animate().cancel();
        if (ms <= 0 || !on()) {
            v.setAlpha(alpha);
            if (end != null) end.run();
            return null;
        }
        ViewPropertyAnimator a = v.animate().alpha(alpha).setDuration(ms).setStartDelay(0);
        if (end != null) a.withEndAction(end);
        return a;
    }

    /**
     * For an activity Home fades to, from its {@code onCreate}: from SDK 34 the opened activity sets its own fade in,
     * and its fade out when {@code alsoOnClose}.
     */
    static void fadeWhenOpened(Activity opened, boolean alsoOnClose) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE || !on()) return;
        opened.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_OPEN, android.R.anim.fade_in,
                android.R.anim.fade_out);
        if (alsoOnClose) {
            opened.overrideActivityTransition(Activity.OVERRIDE_TRANSITION_CLOSE, android.R.anim.fade_in,
                    android.R.anim.fade_out);
        }
    }

    /** Right after {@code startActivity} or {@code finish}: the same fade below SDK 34. */
    @SuppressWarnings("deprecation")
    static void fade(Activity from) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE || !on()) return;
        from.overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
    }
}

package io.github.ambercaravalho.glasshome;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.os.Build;
import android.view.animation.PathInterpolator;

/**
 * Home's motion: whether it animates (not when Android's animator duration scale is off, its version of Reduce
 * Motion), and the easing, springs and timings every screen shares.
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
        return ValueAnimator.areAnimatorsEnabled();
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

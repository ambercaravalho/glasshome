package io.github.ambercaravalho.glasshome;

import android.animation.ValueAnimator;

/** Whether Home animates: not when Android's animator duration scale is off, its version of Reduce Motion. */
final class Motion {
    private Motion() {
    }

    static boolean on() {
        return ValueAnimator.areAnimatorsEnabled();
    }
}

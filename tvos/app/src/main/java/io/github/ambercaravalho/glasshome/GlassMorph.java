package io.github.ambercaravalho.glasshome;

import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

import androidx.dynamicanimation.animation.FloatValueHolder;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

/**
 * An overlay's glass panel opening as a morph out of the control it belongs to, as tvOS 26 does. The glass grows on
 * a spring from the control's rectangle and corner radius to the panel's, materialising on the way (the backdrop
 * first, then tint, rim and lensing), and the panel's content fades in once there is room for it. Closing runs it
 * back into the control. With animations off, the panel just appears and goes.
 */
final class GlassMorph {
    interface Listener {
        void onProgress(float t);
    }

    private final ViewGroup panel;
    private final LiquidGlassDrawable glass;
    private final View source;
    private final float radius;
    private final FloatValueHolder value = new FloatValueHolder(0f);
    private final SpringAnimation spring;
    private final RectF from = new RectF(), to = new RectF(), now = new RectF();
    private final Rect clip = new Rect();
    private final int[] a = new int[2], b = new int[2];
    private float fromRadius;
    private Listener listener;
    private Runnable onClosed;
    private boolean closing;

    GlassMorph(ViewGroup panel, LiquidGlassDrawable glass, View source, float radius) {
        this.panel = panel;
        this.glass = glass;
        this.source = visual(source);
        this.radius = radius;
        spring = new SpringAnimation(value);
        spring.setSpring(new SpringForce(1f));
        spring.setMinimumVisibleChange(0.002f);
        spring.addUpdateListener((anim, v, velocity) -> apply(v));
        spring.addEndListener((anim, canceled, v, velocity) -> {
            if (closing) finish();
            else if (!canceled) settle();
        });
    }

    GlassMorph setListener(Listener l) {
        listener = l;
        return this;
    }

    boolean isClosing() {
        return closing;
    }

    /** Starts the morph once the panel is laid out, before its first frame. */
    void open() {
        if (!Motion.on()) {
            if (listener != null) listener.onProgress(1f);
            return;
        }
        apply(0f);
        panel.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                panel.getViewTreeObserver().removeOnPreDrawListener(this);
                if (closing) return true;
                measure();
                apply(0f);
                spring.getSpring().setStiffness(420f).setDampingRatio(0.78f);
                spring.animateToFinalPosition(1f);
                return true;
            }
        });
    }

    /** Runs the morph back into the control, then {@code done}. */
    void close(Runnable done) {
        if (closing) return;
        closing = true;
        onClosed = done;
        if (!Motion.on() || !panel.isAttachedToWindow() || panel.getWidth() == 0) {
            spring.cancel();
            finish();
            return;
        }
        measure();
        if (!spring.isRunning()) spring.setStartValue(1f);
        spring.getSpring().setStiffness(700f).setDampingRatio(1f);
        spring.animateToFinalPosition(0f);
    }

    private void finish() {
        Runnable done = onClosed;
        onClosed = null;
        if (done != null) done.run();
    }

    private void measure() {
        panel.getLocationOnScreen(a);
        source.getLocationOnScreen(b);
        float sw = source.getWidth() * source.getScaleX(), sh = source.getHeight() * source.getScaleY();
        from.set(b[0] - a[0], b[1] - a[1], b[0] - a[0] + sw, b[1] - a[1] + sh);
        to.set(0, 0, panel.getWidth(), panel.getHeight());
        fromRadius = radiusOf(source, sw, sh);
    }

    private void apply(float t) {
        float c = GlassRecipe.clamp01(t);
        if (to.isEmpty()) {
            now.setEmpty();
        } else {
            now.set(GlassRecipe.lerp(from.left, to.left, t), GlassRecipe.lerp(from.top, to.top, t),
                    GlassRecipe.lerp(from.right, to.right, t), GlassRecipe.lerp(from.bottom, to.bottom, t));
        }
        glass.setShape(now, GlassRecipe.lerp(fromRadius, radius, c));
        now.roundOut(clip);
        panel.setClipBounds(clip);
        panel.invalidateOutline();
        float content = GlassRecipe.clamp01((t - 0.4f) / 0.6f);
        for (int i = 0; i < panel.getChildCount(); i++) panel.getChildAt(i).setAlpha(content);
        glass.painter.setProgress(c * 1.5f);
        glass.painter.setLens(c);
        if (listener != null) listener.onProgress(c);
    }

    /** Open: hand the panel back its own bounds, so later layout changes draw right. */
    private void settle() {
        glass.setShape(null, 0f);
        panel.setClipBounds(null);
        panel.invalidateOutline();
        for (int i = 0; i < panel.getChildCount(); i++) panel.getChildAt(i).setAlpha(1f);
        glass.painter.setProgress(1f);
        glass.painter.setLens(1f);
        if (listener != null) listener.onProgress(1f);
    }

    /** The view a menu opens out of: an app's card rather than the cell around it. */
    static View visual(View anchor) {
        if (anchor instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) anchor;
            for (int i = 0; i < g.getChildCount(); i++) if (g.getChildAt(i) instanceof AppCardView) return g.getChildAt(i);
        }
        return anchor;
    }

    private static float radiusOf(View v, float w, float h) {
        Drawable bg = v.getBackground();
        float r;
        if (v instanceof AppCardView) r = ((AppCardView) v).radius() * v.getScaleX();
        else if (bg instanceof LiquidGlassDrawable) r = ((LiquidGlassDrawable) bg).radiusFor(new RectF(0, 0, w, h));
        else if (bg instanceof VibrantFill) r = ((VibrantFill) bg).radius();
        else r = Math.min(w, h) / 4f;
        return Math.min(r, Math.min(w, h) / 2f);
    }
}

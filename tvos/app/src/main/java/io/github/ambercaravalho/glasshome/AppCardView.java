package io.github.ambercaravalho.glasshome;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.FloatValueHolder;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

/**
 * One app on Home: its banner edge to edge on a 5:3 card with tvOS's continuous corners, or its icon on a card tinted
 * from it, with a faint glass edge. Focused, the card springs up to 1.2x and lifts with a shadow and a light rim,
 * then sways gently while it waits; a soft glare follows the D-pad across it and the banner shifts against the tilt.
 * A press that goes nowhere leans it toward that side and lets it settle back. While being moved, it jiggles. With
 * animations off, it only grows.
 */
final class AppCardView extends View {
    private static final float TILT_DEGREES = 6f;
    /** The idle sway's peak, in degrees, and its period. */
    private static final float SWAY_DEGREES = 1.5f;
    private static final long SWAY_MS = 4000;
    /** The direction of the last D-pad press, which the glare comes in from. */
    private static int lastDx, lastDy;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glare = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Matrix glareMatrix = new Matrix();
    private final RectF rect = new RectF();
    private final RectF bounds = new RectF();
    /** The card's continuous-corner outline, which its content is clipped to. */
    private final Path shape = new Path();
    private final Path rimPath = new Path();
    private final SpringAnimation scaleX, scaleY;
    private final FloatValueHolder tiltXv = new FloatValueHolder(0f), tiltYv = new FloatValueHolder(0f);
    private final FloatValueHolder glareXv = new FloatValueHolder(0f), glareYv = new FloatValueHolder(0f);
    private final SpringAnimation tiltX, tiltY, glareX, glareY;
    private final float lift, parallax;
    private float radius;
    private Drawable banner, icon;
    private int tileTop = 0xFF2C2C2E, tileBottom = 0xFF1C1C1E;
    private boolean tileShaderStale = true;
    private ValueAnimator sway, jiggle;
    private float swayX, swayY;
    private boolean lifted;

    AppCardView(Context ctx) {
        super(ctx);
        float dp = getResources().getDisplayMetrics().density;
        lift = 14 * dp;
        parallax = 3 * dp;
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(Math.max(1f, 1.5f * dp));
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                if (shape.isEmpty()) return;
                GlassShape.outline(outline, shape, bounds, radius);
            }
        });
        setCameraDistance(8000 * dp);
        scaleX = spring(DynamicAnimation.SCALE_X, 1f, 520f, 0.68f);
        scaleY = spring(DynamicAnimation.SCALE_Y, 1f, 520f, 0.68f);
        tiltX = spring(tiltXv, 260f, 0.42f, 0.01f);
        tiltY = spring(tiltYv, 260f, 0.42f, 0.01f);
        glareX = spring(glareXv, 120f, 0.9f, 0.002f);
        glareY = spring(glareYv, 120f, 0.9f, 0.002f);
    }

    private SpringAnimation spring(DynamicAnimation.ViewProperty property, float rest, float stiffness, float damping) {
        SpringAnimation a = new SpringAnimation(this, property, rest);
        a.getSpring().setStiffness(stiffness).setDampingRatio(damping);
        return a;
    }

    private SpringAnimation spring(FloatValueHolder value, float stiffness, float damping, float visibleChange) {
        SpringAnimation a = new SpringAnimation(value);
        a.setSpring(new SpringForce(0f).setStiffness(stiffness).setDampingRatio(damping));
        a.setMinimumVisibleChange(visibleChange);
        a.addUpdateListener((anim, v, velocity) -> applyMotion());
        return a;
    }

    /** A D-pad press, so the next card to light up takes its glare from that side. */
    static void pointed(int dx, int dy) {
        lastDx = dx;
        lastDy = dy;
    }

    void setRadius(float r) {
        radius = r;
        rebuildShape();
    }

    float radius() {
        return radius;
    }

    private void rebuildShape() {
        bounds.set(0, 0, getWidth(), getHeight());
        GlassShape.build(shape, bounds, radius);
        invalidateOutline();
        invalidate();
    }

    void bind(Apps.App app) {
        banner = app.banner;
        icon = app.icon;
        if (banner == null && icon != null) {
            int c = dominant(icon);
            tileTop = mix(c, Color.WHITE, 0.12f);
            tileBottom = mix(c, Color.BLACK, 0.28f);
        } else {
            tileTop = 0xFF2C2C2E;
            tileBottom = 0xFF1C1C1E;
        }
        tileShaderStale = true;
        setContentDescription(app.label);
        invalidate();
    }

    /** Focus: grow and lift, or settle back. Called by the cell. */
    void setLifted(boolean on, boolean animate) {
        if (on == lifted && animate) return;
        lifted = on;
        boolean motion = animate && Motion.on();
        float s = on ? HomeMetrics.FOCUS_SCALE : 1f;
        if (motion) {
            scaleX.animateToFinalPosition(s);
            scaleY.animateToFinalPosition(s);
            animate().translationZ(on ? lift : 0f).setDuration(on ? 180 : 140)
                    .setInterpolator(new DecelerateInterpolator()).start();
        } else {
            scaleX.cancel();
            scaleY.cancel();
            setScaleX(s);
            setScaleY(s);
            setTranslationZ(on ? lift : 0f);
        }
        if (on && motion) {
            // The glare arrives from the side the press came from and drifts on the way it was going.
            glareX.cancel();
            glareY.cancel();
            glareX.setStartValue(-0.7f * lastDx);
            glareY.setStartValue(-0.7f * lastDy);
            glareX.animateToFinalPosition(0.25f * lastDx);
            glareY.animateToFinalPosition(0.25f * lastDy);
            startSway();
        } else {
            glareX.cancel();
            glareY.cancel();
            glareXv.setValue(0f);
            glareYv.setValue(0f);
        }
        if (!on) {
            stopSway();
            if (motion) {
                tiltX.animateToFinalPosition(0f);
                tiltY.animateToFinalPosition(0f);
            } else {
                tiltX.cancel();
                tiltY.cancel();
                tiltXv.setValue(0f);
                tiltYv.setValue(0f);
            }
        }
        applyMotion();
    }

    /** A press toward an edge with nothing beyond it: lean that way and spring back, as the Siri Remote's touch does. */
    void nudge(int dx, int dy) {
        if (!Motion.on()) return;
        if (dx != 0) kick(tiltY, dx * TILT_DEGREES);
        if (dy != 0) kick(tiltX, -dy * TILT_DEGREES);
        if (lifted) {
            glareX.animateToFinalPosition(0.45f * dx);
            glareY.animateToFinalPosition(0.45f * dy);
        }
    }

    private static void kick(SpringAnimation tilt, float degrees) {
        tilt.cancel();
        tilt.setStartValue(degrees);
        tilt.animateToFinalPosition(0f);
    }

    void setJiggle(boolean on) {
        if (jiggle != null) {
            jiggle.cancel();
            jiggle = null;
            setRotation(0f);
        }
        if (!on || !Motion.on()) return;
        jiggle = ValueAnimator.ofFloat(-1.6f, 1.6f);
        jiggle.setDuration(130);
        jiggle.setRepeatMode(ValueAnimator.REVERSE);
        jiggle.setRepeatCount(ValueAnimator.INFINITE);
        jiggle.addUpdateListener(a -> setRotation((float) a.getAnimatedValue()));
        jiggle.start();
    }

    /** A slow figure of eight while focus rests here, easing in over the first second. */
    private void startSway() {
        stopSway();
        sway = ValueAnimator.ofFloat(0f, 1f);
        sway.setDuration(SWAY_MS);
        sway.setRepeatCount(ValueAnimator.INFINITE);
        sway.setInterpolator(new LinearInterpolator());
        final long start = SystemClock.uptimeMillis();
        sway.addUpdateListener(a -> {
            float ease = GlassRecipe.smoothstep(0f, 1f, (SystemClock.uptimeMillis() - start) / 1000f);
            double phase = 2 * Math.PI * (float) a.getAnimatedValue();
            swayY = (float) (SWAY_DEGREES * Math.sin(phase)) * ease;
            swayX = (float) (0.5f * SWAY_DEGREES * Math.sin(2 * phase)) * ease;
            applyMotion();
        });
        sway.start();
    }

    private void stopSway() {
        if (sway != null) {
            sway.cancel();
            sway = null;
        }
        swayX = 0f;
        swayY = 0f;
    }

    private void applyMotion() {
        setRotationX(tiltXv.getValue() + swayX);
        setRotationY(tiltYv.getValue() + swayY);
        invalidate();
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        stopSway();
    }

    /** Sways only while Home is in front, so nothing animates behind an app. */
    @Override
    public void onWindowFocusChanged(boolean hasWindowFocus) {
        super.onWindowFocusChanged(hasWindowFocus);
        if (!hasWindowFocus) {
            stopSway();
            applyMotion();
        } else if (lifted && sway == null && Motion.on()) {
            startSway();
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        tileShaderStale = true;
        rim.setShader(new LinearGradient(0, 0, 0, h, 0xCCFFFFFF, 0x26FFFFFF, Shader.TileMode.CLAMP));
        glare.setShader(new RadialGradient(0, 0, Math.max(1f, 0.8f * w), new int[] {0x30FFFFFF, 0x0DFFFFFF, 0x00FFFFFF},
                new float[] {0f, 0.45f, 1f}, Shader.TileMode.CLAMP));
        rebuildShape();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        int clip = canvas.save();
        canvas.clipPath(shape);
        // The picture shifts against the tilt, so the card reads as a pane in front of it.
        float sx = -(getRotationY() / TILT_DEGREES) * parallax, sy = (getRotationX() / TILT_DEGREES) * parallax;
        int over = Math.round(parallax);
        if (banner != null) {
            int bw = banner.getIntrinsicWidth(), bh = banner.getIntrinsicHeight();
            if (bw <= 0 || bh <= 0) {
                banner.setBounds(-over, -over, w + over, h + over);
            } else {
                float s = Math.max((w + 2f * over) / bw, (h + 2f * over) / bh);
                int dw = Math.round(bw * s), dh = Math.round(bh * s);
                banner.setBounds((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2);
            }
            canvas.translate(sx, sy);
            banner.draw(canvas);
            canvas.translate(-sx, -sy);
        } else {
            if (tileShaderStale) {
                fill.setShader(new LinearGradient(0, 0, 0, h, tileTop, tileBottom, Shader.TileMode.CLAMP));
                tileShaderStale = false;
            }
            canvas.drawRect(0, 0, w, h, fill);
            if (icon != null) {
                int side = Math.round(h * 0.62f);
                icon.setBounds((w - side) / 2, (h - side) / 2, (w + side) / 2, (h + side) / 2);
                canvas.translate(sx, sy);
                icon.draw(canvas);
                canvas.translate(-sx, -sy);
            }
        }
        if (lifted) {
            float gx = glareXv.getValue() + getRotationY() / TILT_DEGREES * 0.3f;
            float gy = glareYv.getValue() - getRotationX() / TILT_DEGREES * 0.3f;
            glareMatrix.setTranslate((0.5f + 0.5f * gx) * w, (0.2f + 0.4f * gy) * h);
            glare.getShader().setLocalMatrix(glareMatrix);
            canvas.drawRect(0, 0, w, h, glare);
        }
        canvas.restoreToCount(clip);
        float inset = rim.getStrokeWidth() / 2f;
        rect.set(inset, inset, w - inset, h - inset);
        rim.setAlpha(lifted ? 255 : 64);
        canvas.drawPath(GlassShape.build(rimPath, rect, radius - inset), rim);
    }

    /** The icon's most common saturated colour, or its average when it has none. */
    static int dominant(Drawable d) {
        Bitmap b = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        if (d instanceof BitmapDrawable && ((BitmapDrawable) d).getBitmap() != null) {
            c.drawBitmap(((BitmapDrawable) d).getBitmap(), null, new RectF(0, 0, 16, 16), new Paint(Paint.FILTER_BITMAP_FLAG));
        } else {
            android.graphics.Rect old = d.copyBounds();
            d.setBounds(0, 0, 16, 16);
            d.draw(c);
            d.setBounds(old);
        }
        int[] px = new int[256];
        b.getPixels(px, 0, 16, 0, 0, 16, 16);
        b.recycle();
        float[] hsv = new float[3];
        int[] buckets = new int[12];
        long[][] sums = new long[12][3];
        long r = 0, g = 0, bl = 0;
        int n = 0;
        for (int p : px) {
            if (Color.alpha(p) < 128) continue;
            r += Color.red(p);
            g += Color.green(p);
            bl += Color.blue(p);
            n++;
            Color.colorToHSV(p, hsv);
            if (hsv[1] < 0.3f || hsv[2] < 0.25f) continue;
            int k = Math.min(11, (int) (hsv[0] / 30f));
            buckets[k]++;
            sums[k][0] += Color.red(p);
            sums[k][1] += Color.green(p);
            sums[k][2] += Color.blue(p);
        }
        int best = 0;
        for (int k = 1; k < 12; k++) if (buckets[k] > buckets[best]) best = k;
        if (buckets[best] >= 8) {
            int m = buckets[best];
            return Color.rgb((int) (sums[best][0] / m), (int) (sums[best][1] / m), (int) (sums[best][2] / m));
        }
        if (n == 0) return 0xFF2C2C2E;
        return mix(Color.rgb((int) (r / n), (int) (g / n), (int) (bl / n)), 0xFF2C2C2E, 0.4f);
    }

    static int mix(int a, int b, float t) {
        return Color.rgb(Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }
}

package io.github.ambercaravalho.glasshome;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;

import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * One app on Home: its banner edge to edge on a 16:9 card with tvOS's continuous corners, or its icon on a card
 * tinted from it. Focused, the card springs up to 1.2x and lifts with a shadow. It doesn't tilt or sway: without the
 * Siri Remote's touch surface there is nothing to drive that. While being moved, it jiggles. With animations off,
 * it only grows.
 */
@SuppressLint("ViewConstructor")
final class AppCardView extends View {
    /** An empty card's gradient, and the color an icon's tint leans toward. */
    private static final int TILE_TOP = 0xFF2C2C2E, TILE_BOTTOM = 0xFF1C1C1E;
    /** Each icon's tint, so a card bound again as the grid scrolls doesn't draw its icon again to find it. */
    private static final Map<Drawable, Integer> TINTS = new WeakHashMap<>();
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bounds = new RectF();
    /** The card's continuous-corner outline, which its content is clipped to. */
    private final Path shape = new Path();
    private final SpringAnimation scaleX, scaleY;
    private final float lift;
    private float radius;
    private Drawable banner, icon;
    private int tileTop = TILE_TOP, tileBottom = TILE_BOTTOM;
    private boolean tileShaderStale = true;
    private ValueAnimator jiggle;
    private boolean lifted;

    AppCardView(Context ctx, HomeMetrics m) {
        super(ctx);
        lift = m.px(14);
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                if (shape.isEmpty()) return;
                GlassShape.outline(outline, shape, bounds, radius);
            }
        });
        scaleX = spring(DynamicAnimation.SCALE_X);
        scaleY = spring(DynamicAnimation.SCALE_Y);
    }

    private SpringAnimation spring(DynamicAnimation.ViewProperty property) {
        SpringAnimation a = new SpringAnimation(this, property, 1f);
        a.getSpring().setStiffness(Motion.FOCUS_STIFFNESS).setDampingRatio(Motion.FOCUS_DAMPING);
        return a;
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
        bind(app.banner, app.icon, app.label);
    }

    /** A picture edge to edge, else an icon on a tinted card; with neither, an empty dark card. */
    void bind(Drawable banner, Drawable icon, CharSequence label) {
        this.banner = banner;
        this.icon = icon;
        if (banner == null && icon != null) {
            Integer known = TINTS.get(icon);
            int c = known != null ? known : dominant(icon);
            if (known == null) TINTS.put(icon, c);
            tileTop = mix(c, Color.WHITE, 0.12f);
            tileBottom = mix(c, Color.BLACK, 0.28f);
        } else {
            tileTop = TILE_TOP;
            tileBottom = TILE_BOTTOM;
        }
        tileShaderStale = true;
        setContentDescription(label);
        invalidate();
    }

    /** Focus: grow and lift, or settle back. Called by the cell. */
    void setLifted(boolean on, boolean animate) {
        if (on == lifted && animate) return;
        lifted = on;
        float s = on ? HomeMetrics.FOCUS_SCALE : 1f;
        if (animate && Motion.on()) {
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

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        tileShaderStale = true;
        rebuildShape();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        int clip = canvas.save();
        canvas.clipPath(shape);
        if (banner != null) {
            int bw = banner.getIntrinsicWidth(), bh = banner.getIntrinsicHeight();
            if (bw <= 0 || bh <= 0) {
                banner.setBounds(0, 0, w, h);
            } else {
                float s = Math.max((float) w / bw, (float) h / bh);
                int dw = Math.round(bw * s), dh = Math.round(bh * s);
                banner.setBounds((w - dw) / 2, (h - dh) / 2, (w + dw) / 2, (h + dh) / 2);
            }
            banner.draw(canvas);
        } else {
            if (tileShaderStale) {
                fill.setShader(new LinearGradient(0, 0, 0, h, tileTop, tileBottom, Shader.TileMode.CLAMP));
                tileShaderStale = false;
            }
            canvas.drawRect(0, 0, w, h, fill);
            if (icon != null) {
                int side = Math.round(h * 0.62f);
                icon.setBounds((w - side) / 2, (h - side) / 2, (w + side) / 2, (h + side) / 2);
                icon.draw(canvas);
            }
        }
        canvas.restoreToCount(clip);
    }

    /** The icon's most common saturated colour, or its average when it has none. */
    static int dominant(Drawable d) {
        Bitmap b = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        if (d instanceof BitmapDrawable && ((BitmapDrawable) d).getBitmap() != null) {
            c.drawBitmap(((BitmapDrawable) d).getBitmap(), null, new RectF(0, 0, 16, 16), new Paint(Paint.FILTER_BITMAP_FLAG));
        } else {
            Rect old = d.copyBounds();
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
        if (n == 0) return TILE_TOP;
        return mix(Color.rgb((int) (r / n), (int) (g / n), (int) (bl / n)), TILE_TOP, 0.4f);
    }

    static int mix(int a, int b, float t) {
        return Color.rgb(Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }
}

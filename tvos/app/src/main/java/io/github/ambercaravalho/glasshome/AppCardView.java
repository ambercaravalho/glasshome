package io.github.ambercaravalho.glasshome;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.dynamicanimation.animation.SpringForce;

/**
 * One app on Home: its banner edge to edge on a 5:3 card with tvOS's rounded corners, or its icon on a card tinted
 * from it. Focused, the card springs up to 1.2x and lifts with a shadow, a light rim and one sweep of shine; a D-pad
 * press that goes nowhere tilts it toward that side and lets it settle back. While being moved, it jiggles.
 */
final class AppCardView extends View {
    private static final float TILT_DEGREES = 6f;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shine = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final SpringAnimation scaleX, scaleY, tiltX, tiltY;
    private final float lift;
    private float radius;
    private Drawable banner, icon;
    private int tileTop = 0xFF2C2C2E, tileBottom = 0xFF1C1C1E;
    private boolean tileShaderStale = true;
    private float shinePos = -1f;
    private ValueAnimator shineAnim, jiggle;
    private boolean lifted;

    AppCardView(Context ctx) {
        super(ctx);
        float dp = getResources().getDisplayMetrics().density;
        lift = 14 * dp;
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(Math.max(1f, 1.5f * dp));
        setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        setClipToOutline(true);
        setCameraDistance(8000 * dp);
        scaleX = spring(DynamicAnimation.SCALE_X, 1f, 520f, 0.68f);
        scaleY = spring(DynamicAnimation.SCALE_Y, 1f, 520f, 0.68f);
        tiltX = spring(DynamicAnimation.ROTATION_X, 0f, 260f, 0.42f);
        tiltY = spring(DynamicAnimation.ROTATION_Y, 0f, 260f, 0.42f);
    }

    private SpringAnimation spring(DynamicAnimation.ViewProperty property, float rest, float stiffness, float damping) {
        SpringAnimation a = new SpringAnimation(this, property, rest);
        a.getSpring().setStiffness(stiffness).setDampingRatio(damping);
        return a;
    }

    void setRadius(float r) {
        radius = r;
        invalidateOutline();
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
        float s = on ? HomeMetrics.FOCUS_SCALE : 1f;
        if (animate) {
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
        if (on && animate) sweep();
        if (!on) {
            if (shineAnim != null) shineAnim.cancel();
            shinePos = -1f;
            tiltX.animateToFinalPosition(0f);
            tiltY.animateToFinalPosition(0f);
        }
        invalidate();
    }

    /** A press toward an edge with nothing beyond it: lean that way and spring back, as the Siri Remote's touch does. */
    void nudge(int dx, int dy) {
        if (dx != 0) {
            setRotationY(dx * TILT_DEGREES);
            tiltY.animateToFinalPosition(0f);
        }
        if (dy != 0) {
            setRotationX(-dy * TILT_DEGREES);
            tiltX.animateToFinalPosition(0f);
        }
    }

    void setJiggle(boolean on) {
        if (jiggle != null) {
            jiggle.cancel();
            jiggle = null;
            setRotation(0f);
        }
        if (!on) return;
        jiggle = ValueAnimator.ofFloat(-1.6f, 1.6f);
        jiggle.setDuration(130);
        jiggle.setRepeatMode(ValueAnimator.REVERSE);
        jiggle.setRepeatCount(ValueAnimator.INFINITE);
        jiggle.addUpdateListener(a -> setRotation((float) a.getAnimatedValue()));
        jiggle.start();
    }

    private void sweep() {
        if (shineAnim != null) shineAnim.cancel();
        shineAnim = ValueAnimator.ofFloat(0f, 1f);
        shineAnim.setStartDelay(90);
        shineAnim.setDuration(650);
        shineAnim.setInterpolator(new LinearInterpolator());
        shineAnim.addUpdateListener(a -> {
            shinePos = (float) a.getAnimatedValue();
            invalidate();
        });
        shineAnim.start();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        tileShaderStale = true;
        rim.setShader(new LinearGradient(0, 0, 0, h, 0xCCFFFFFF, 0x26FFFFFF, Shader.TileMode.CLAMP));
        invalidateOutline();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        if (banner != null) {
            int bw = banner.getIntrinsicWidth(), bh = banner.getIntrinsicHeight();
            if (bw <= 0 || bh <= 0) {
                banner.setBounds(0, 0, w, h);
            } else {
                float s = Math.max(w / (float) bw, h / (float) bh);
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
        if (lifted) {
            if (shinePos >= 0f) {
                float band = w * 0.45f, x = -band + shinePos * (w + 2 * band);
                shine.setShader(new LinearGradient(x - band, 0, x + band, h * 0.4f,
                        new int[] {0x00FFFFFF, 0x38FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, w, h, shine);
            }
            float inset = rim.getStrokeWidth() / 2f;
            rect.set(inset, inset, w - inset, h - inset);
            canvas.drawRoundRect(rect, radius - inset, radius - inset, rim);
        }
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

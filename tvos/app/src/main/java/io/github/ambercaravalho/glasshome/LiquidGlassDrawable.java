package io.github.ambercaravalho.glasshome;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;

import androidx.annotation.NonNull;

/**
 * A Liquid Glass surface. Its fill is the slice of GlassBackdrop's blurred picture that lies under it on screen, then
 * a tint, a specular sheen from the top, a faint shade at the bottom and a rim that catches the light at the top-left
 * and bottom-right corners. Focused, it turns to solid white as tvOS buttons do.
 * Used as a view's background (the host's screen position places the backdrop), or through paint() for surfaces
 * drawn on another view's canvas such as the app platter.
 */
final class LiquidGlassDrawable extends Drawable {
    /** A radius that makes the ends fully round, whatever the height. */
    static final float PILL = -1f;
    /** The light tint of pills and menus. */
    static final int CLEAR = 0x1CFFFFFF;
    /** The smoky tint of the app platter, which sits on the brightest part of the picture. */
    static final int SMOKE = 0x38000000;

    private final View host;
    private final float radius;
    private final Painter painter;
    private final int[] location = new int[2];
    private final RectF rect = new RectF();
    private boolean focused;
    private boolean activated;

    LiquidGlassDrawable(View host, float radiusPx) {
        this(host, radiusPx, CLEAR);
    }

    LiquidGlassDrawable(View host, float radiusPx, int tint) {
        this.host = host;
        this.radius = radiusPx;
        this.painter = new Painter(host.getResources().getDisplayMetrics().density, tint);
        GlassBackdrop.watch(host);
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        rect.set(getBounds());
        if (rect.isEmpty()) return;
        host.getLocationOnScreen(location);
        float r = radius < 0 ? Math.min(rect.width(), rect.height()) / 2f : radius;
        painter.paint(canvas, rect, r, location[0], location[1], focused, activated);
    }

    @Override
    public boolean isStateful() {
        return true;
    }

    @Override
    protected boolean onStateChange(@NonNull int[] state) {
        boolean f = false, a = false;
        for (int s : state) {
            if (s == android.R.attr.state_focused) f = true;
            if (s == android.R.attr.state_activated) a = true;
        }
        if (f == focused && a == activated) return false;
        focused = f;
        activated = a;
        invalidateSelf();
        return true;
    }

    @Override
    public void setAlpha(int alpha) {
        // The glass keeps its own alphas; a fading view fades through its layer.
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }

    /** Draws glass into a rectangle of any canvas, given where that canvas's origin sits on the screen. */
    static final class Painter {
        private final Paint backdrop = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shade = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint solid = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix matrix = new Matrix();
        private final boolean smoky;
        private Bitmap shaderBitmap;
        private BitmapShader shader;
        private float gradTop = Float.NaN, gradBottom = Float.NaN, gradLeft = Float.NaN, gradRight = Float.NaN;

        Painter(float density, int tintColor) {
            tint.setColor(tintColor);
            smoky = tintColor == SMOKE;
            rim.setStyle(Paint.Style.STROKE);
            rim.setStrokeWidth(Math.max(1f, 1.2f * density));
        }

        void paint(Canvas canvas, RectF r, float radius, float originX, float originY, boolean focused, boolean activated) {
            if (focused) {
                solid.setColor(0xF5FFFFFF);
                canvas.drawRoundRect(r, radius, radius, solid);
                return;
            }
            Bitmap blurred = GlassBackdrop.get();
            if (blurred != null && GlassBackdrop.screenWidth() > 0) {
                if (blurred != shaderBitmap) {
                    shaderBitmap = blurred;
                    shader = new BitmapShader(blurred, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                    backdrop.setShader(shader);
                }
                matrix.setScale(GlassBackdrop.screenWidth() / (float) blurred.getWidth(),
                        GlassBackdrop.screenHeight() / (float) blurred.getHeight());
                matrix.postTranslate(-originX, -originY);
                shader.setLocalMatrix(matrix);
                canvas.drawRoundRect(r, radius, radius, backdrop);
            } else {
                solid.setColor(smoky ? 0x66202020 : 0x2EFFFFFF);
                canvas.drawRoundRect(r, radius, radius, solid);
            }
            if (activated) {
                solid.setColor(0x596EC1FF);
                canvas.drawRoundRect(r, radius, radius, solid);
            }
            if (r.top != gradTop || r.bottom != gradBottom || r.left != gradLeft || r.right != gradRight) {
                float h = r.height();
                sheen.setShader(new LinearGradient(0, r.top, 0, r.top + h * 0.55f,
                        smoky ? 0x1FFFFFFF : 0x40FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
                shade.setShader(new LinearGradient(0, r.top + h * 0.6f, 0, r.bottom, 0x00000000,
                        smoky ? 0x26000000 : 0x1A000000, Shader.TileMode.CLAMP));
                rim.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom,
                        smoky ? new int[] {0x80FFFFFF, 0x14FFFFFF, 0x14FFFFFF, 0x4DFFFFFF}
                                : new int[] {0xB3FFFFFF, 0x1FFFFFFF, 0x1FFFFFFF, 0x73FFFFFF},
                        new float[] {0f, 0.35f, 0.65f, 1f}, Shader.TileMode.CLAMP));
                gradTop = r.top;
                gradBottom = r.bottom;
                gradLeft = r.left;
                gradRight = r.right;
            }
            canvas.drawRoundRect(r, radius, radius, tint);
            canvas.drawRoundRect(r, radius, radius, sheen);
            canvas.drawRoundRect(r, radius, radius, shade);
            float inset = rim.getStrokeWidth() / 2f;
            r.inset(inset, inset);
            canvas.drawRoundRect(r, radius - inset, radius - inset, rim);
            r.inset(-inset, -inset);
        }
    }
}

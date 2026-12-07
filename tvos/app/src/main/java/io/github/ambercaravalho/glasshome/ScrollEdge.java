package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ComposeShader;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

/**
 * The scroll edge effect: once lower rows scroll up under the pills, the top of the screen fades back into the
 * blurred, dimmed picture behind them (the same one the lower rows sit on), so the apps soften away under the bar
 * instead of being cut by the screen edge.
 */
public final class ScrollEdge extends View {
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Matrix matrix = new Matrix();
    private final int[] location = new int[2];
    private Bitmap bitmap;
    private boolean stale = true;

    public ScrollEdge(Context ctx) {
        super(ctx);
    }

    public ScrollEdge(Context ctx, AttributeSet attrs) {
        super(ctx, attrs);
    }

    /** The blurred picture (covering the screen) and the grid dim over it, 0 to 255. */
    void set(Bitmap blurred, int dim) {
        bitmap = blurred;
        paint.setColorFilter(dim > 0 ? new PorterDuffColorFilter(Color.argb(dim, 0, 0, 0), PorterDuff.Mode.SRC_ATOP)
                : null);
        stale = true;
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        stale = true;
    }

    /** One rectangle: its alpha can be applied to the draw itself, without an offscreen buffer every frame it fades. */
    @Override
    public boolean hasOverlappingRendering() {
        return false;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        int sw = GlassBackdrop.screenWidth(), sh = GlassBackdrop.screenHeight();
        if (bitmap == null || sw <= 0 || getHeight() <= 0) return;
        if (stale) {
            getLocationOnScreen(location);
            BitmapShader picture = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            matrix.setScale(sw / (float) bitmap.getWidth(), sh / (float) bitmap.getHeight());
            matrix.postTranslate(-location[0], -location[1]);
            picture.setLocalMatrix(matrix);
            LinearGradient fade = new LinearGradient(0, 0, 0, getHeight(),
                    new int[] {0xFF000000, 0xD9000000, 0x00000000}, new float[] {0f, 0.5f, 1f},
                    Shader.TileMode.CLAMP);
            paint.setShader(new ComposeShader(picture, fade, PorterDuff.Mode.DST_IN));
            stale = false;
        }
        canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
    }
}

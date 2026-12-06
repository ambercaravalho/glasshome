package io.github.ambercaravalho.glasshome;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;

/**
 * A control sitting on glass (a Control Center tile, a menu row). Glass never samples glass, so these are flat
 * translucent fills that take their colour from the glass under them, and turn bright when focused.
 */
final class VibrantFill extends Drawable {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final float radius;
    private final int normal, focusedColor;
    private boolean focused;

    VibrantFill(float radius, int normal, int focused) {
        this.radius = radius;
        this.normal = normal;
        this.focusedColor = focused;
    }

    float radius() {
        return radius;
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        int color = focused ? focusedColor : normal;
        if ((color >>> 24) == 0) return;
        rect.set(getBounds());
        paint.setColor(color);
        canvas.drawPath(GlassShape.build(path, rect, radius), paint);
    }

    @Override
    public boolean isStateful() {
        return true;
    }

    @Override
    protected boolean onStateChange(@NonNull int[] state) {
        boolean f = false;
        for (int s : state) if (s == android.R.attr.state_focused) f = true;
        if (f == focused) return false;
        focused = f;
        invalidateSelf();
        return true;
    }

    @Override
    public void setAlpha(int alpha) {
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}

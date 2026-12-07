package io.github.ambercaravalho.glasshome.connectors;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Card pictures drawn on the TV, for connectors with nothing to download: a color with a white glyph on it. */
public final class Tiles {
    private Tiles() {
    }

    /** A {@code w} by {@code h} tile in {@code color}, lighter at the top, with glyph {@code icon} in white. */
    public static Bitmap paint(Context ctx, int w, int h, int color, int icon) {
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
        p.setShader(new LinearGradient(0, 0, 0, h, mix(color, Color.WHITE, 0.18f), mix(color, Color.BLACK, 0.28f),
                Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, h, p);
        Drawable glyph = ctx.getDrawable(icon);
        if (glyph != null) {
            glyph = glyph.mutate();
            glyph.setTint(Color.WHITE);
            int s = Math.round(Math.min(w, h) * 0.42f), x = (w - s) / 2, y = (h - s) / 2;
            glyph.setBounds(x, y, x + s, y + s);
            glyph.draw(c);
        }
        return b;
    }

    /** {@code a} moved {@code t} of the way to {@code b}, keeping {@code a}'s alpha. */
    public static int mix(int a, int b, float t) {
        int out = a & 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) {
            int from = (a >> shift) & 0xFF, to = (b >> shift) & 0xFF;
            out |= Math.round(from + (to - from) * t) << shift;
        }
        return out;
    }
}

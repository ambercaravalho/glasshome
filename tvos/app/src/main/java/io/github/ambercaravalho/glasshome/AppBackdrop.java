package io.github.ambercaravalho.glasshome;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;

/**
 * The Top Shelf backdrop of an app without connector content, painted from its {@link AppColors}: a deep base of
 * the brand color, soft glows of it and its second color where Apple's Top Shelf art is brightest, a faint sheen,
 * and a darker foot so the title and the platter stay readable. ARGB_8888 and dithered, so the gradients don't band.
 */
final class AppBackdrop {
    private AppBackdrop() {
    }

    /** The backdrop at {@code w} x {@code h}, or null when there is no memory for it. Off the main thread. */
    static Bitmap render(AppColors c, int w, int h) {
        try {
            Bitmap out = Bitmap.createBitmap(Math.max(1, w), Math.max(1, h), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(out);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
            float base = c.dark ? 0.16f : 0.22f;
            p.setShader(new LinearGradient(0, 0, 0, h, AppColors.tone(c.primary, 0.75f, base),
                    AppColors.tone(c.primary, 0.8f, 0.06f), Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, p);

            glow(canvas, p, w * 0.82f, h * 0.08f, w * 0.85f, AppColors.tone(c.primary, 0.85f, 0.92f), 0.78f);
            glow(canvas, p, w * 0.06f, h * 0.98f, w * 0.70f, AppColors.tone(c.secondary, 0.8f, 0.7f), 0.5f);
            glow(canvas, p, w * 0.58f, -h * 0.05f, w * 0.42f, AppColors.tone(c.primary, 0.35f, 1f), 0.24f);

            p.setShader(new LinearGradient(0, 0, w, h, new int[] {0x00FFFFFF, 0x12FFFFFF, 0x00FFFFFF},
                    new float[] {0.2f, 0.45f, 0.7f}, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, p);
            p.setShader(new LinearGradient(0, h * 0.4f, 0, h, 0x00000000, 0x99000000, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, w, h, p);
            return out;
        } catch (RuntimeException | OutOfMemoryError e) {
            return null;
        }
    }

    private static void glow(Canvas canvas, Paint p, float x, float y, float radius, int color, float alpha) {
        int rgb = color & 0x00FFFFFF;
        p.setShader(new RadialGradient(x, y, radius,
                new int[] {alpha(rgb, alpha), alpha(rgb, alpha * 0.42f), alpha(rgb, alpha * 0.12f), rgb},
                new float[] {0f, 0.4f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, canvas.getWidth(), canvas.getHeight(), p);
    }

    private static int alpha(int rgb, float a) {
        return (Math.round(Math.max(0f, Math.min(1f, a)) * 255) << 24) | rgb;
    }
}

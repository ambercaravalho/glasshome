package io.github.ambercaravalho.glasshome;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.view.View;

import androidx.annotation.NonNull;

/**
 * A Liquid Glass surface. Its fill is what lies under it on screen (GlassBackdrop's copies of the picture, or of Home
 * under an overlay), mixed as {@link GlassRecipe} says and bent inward along the edge ({@link LensMesh}), with a
 * rim lit from straight above (equal lobes at the top
 * and bottom edges, none at the sides) and a dark hairline at the sides. Focused, it becomes bright glass, as tvOS
 * buttons do. Used as a view's background (the host's screen position places the backdrop), or through
 * {@link Painter} for surfaces drawn on another view's canvas such as the app platter.
 */
final class LiquidGlassDrawable extends Drawable {
    /** A radius that makes the ends fully round, whatever the height. */
    static final float PILL = -1f;
    static final int REGULAR = 0, CLEAR = 1;

    private final View host;
    private final float radius;
    final Painter painter;
    private final int[] location = new int[2];
    private final RectF rect = new RectF();
    private final Path outlinePath = new Path();
    private final RectF shape = new RectF();
    private boolean focused, shaped;
    private float shapeRadius;

    LiquidGlassDrawable(View host, float radiusPx) {
        this(host, radiusPx, REGULAR);
    }

    LiquidGlassDrawable(View host, float radiusPx, int variant) {
        this.host = host;
        this.radius = radiusPx;
        this.painter = new Painter(host.getResources().getDisplayMetrics().density, variant);
        GlassBackdrop.watch(host);
    }

    /** Draws the glass in {@code r} (host coordinates) at corner radius {@code radius} instead of the bounds, or null. */
    void setShape(RectF r, float radius) {
        shaped = r != null;
        if (shaped) shape.set(r);
        shapeRadius = radius;
        invalidateSelf();
    }

    private float area(RectF out) {
        if (shaped) {
            out.set(shape);
            return shapeRadius;
        }
        out.set(getBounds());
        return radiusFor(out);
    }

    @Override
    public void draw(@NonNull Canvas canvas) {
        float r = area(rect);
        if (rect.isEmpty()) return;
        host.getLocationOnScreen(location);
        painter.paint(canvas, rect, r, location[0], location[1], focused);
    }

    /**
     * Small glass flips between dark and light with the luminance under it, with some hysteresis so it doesn't
     * flicker on mid-grey. Returns whether it flipped, so the host can flip its glyphs too.
     */
    boolean adaptAppearance() {
        boolean light = GlassRecipe.lightFor(luminanceUnder(), painter.isLight());
        if (light == painter.isLight()) return false;
        painter.setLight(light);
        invalidateSelf();
        return true;
    }

    /** The host's elevation shadow deepens over bright content, as Apple's does (Android 9 and later). */
    void adaptShadow() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return;
        int c = Color.argb(Math.round(255 * Math.min(1f, GlassRecipe.shadowAlpha(luminanceUnder()) / 0.42f)), 0, 0, 0);
        host.setOutlineAmbientShadowColor(c);
        host.setOutlineSpotShadowColor(c);
    }

    private float luminanceUnder() {
        host.getLocationOnScreen(location);
        rect.set(0, 0, host.getWidth(), host.getHeight());
        return painter.luminance(rect, location[0], location[1]);
    }

    float radiusFor(RectF r) {
        return radius < 0 ? Math.min(r.width(), r.height()) / 2f : radius;
    }

    @Override
    public void getOutline(@NonNull Outline outline) {
        float r = area(rect);
        if (rect.isEmpty()) {
            outline.setEmpty();
            return;
        }
        GlassShape.outline(outline, GlassShape.build(outlinePath, rect, r), rect, r);
        outline.setAlpha(1f);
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
        /** High-contrast text is on: every surface draws frosted. Set once by Home at start. */
        static boolean frosted;

        private final Paint blurredPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint sharpPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dark = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix matrix = new Matrix();
        private final Path path = new Path();
        private final RectF inner = new RectF();
        private final LensMesh mesh = new LensMesh();
        private final float density;
        private final int variant;
        private int source = GlassBackdrop.WALLPAPER;
        private boolean lightGlass, large;
        private float progress = 1f, lens = 1f;
        private Bitmap sharpBitmap, blurredBitmap;
        private BitmapShader sharpShader, blurredShader;
        private float rimTop = Float.NaN, rimBottom, rimLeft, rimRight, rimRadius;

        Painter(float density, int variant) {
            this.density = density;
            this.variant = variant;
            light.setStyle(Paint.Style.STROKE);
            light.setStrokeWidth(Math.max(1f, 0.8f * density));
            light.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
            dark.setStyle(Paint.Style.STROKE);
            dark.setStrokeWidth(Math.max(1f, 0.75f * density));
        }

        /** Which backdrop this surface samples: GlassBackdrop.WALLPAPER, HOME or OVERLAY. */
        void setSource(int source) {
            this.source = source;
        }

        /** Light Regular glass instead of dark. */
        void setLight(boolean light) {
            lightGlass = light;
        }

        boolean isLight() {
            return lightGlass;
        }

        /** A large surface (Control Center, a menu): its tint follows the content under it instead of flipping. */
        void setLarge(boolean large) {
            this.large = large;
        }

        /** Materialisation, 0 (just the backdrop) to 1 (the full recipe). */
        void setProgress(float p) {
            progress = GlassRecipe.clamp01(p);
        }

        /** How strongly the edge bends the backdrop, 0 (flat) to 1; scaled again by the materialisation. */
        void setLens(float amount) {
            lens = GlassRecipe.clamp01(amount);
        }

        GlassRecipe recipe(boolean focused) {
            if (focused) return GlassRecipe.FOCUSED;
            if (frosted) return GlassRecipe.FROSTED;
            if (variant == CLEAR) return GlassRecipe.CLEAR;
            return lightGlass ? GlassRecipe.LIGHT : GlassRecipe.DARK;
        }

        /** The mean luminance of what this surface sits on, for a rectangle in canvas coordinates. */
        float luminance(RectF r, float originX, float originY) {
            GlassBackdrop.Layers g = GlassBackdrop.get(source);
            return g == null ? 0.3f
                    : g.luminance(originX + r.left, originY + r.top, originX + r.right, originY + r.bottom);
        }

        Path shape(RectF r, float radius) {
            return GlassShape.build(path, r, radius);
        }

        /**
         * A soft shadow under a surface drawn through this painter (views use their elevation instead). The glass
         * fill is opaque, so the shape this draws is covered and only the shadow around it shows.
         */
        void drawShadow(Canvas canvas, RectF r, float radius, float alpha) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || GlassBackdrop.get(source) == null) return;
            shadow.setColor(0xFF000000);
            shadow.setShadowLayer(16 * density, 0, 6 * density, Color.argb(Math.round(255 * alpha * progress), 0, 0, 0));
            canvas.drawPath(shape(r, radius), shadow);
        }

        void paint(Canvas canvas, RectF r, float radius, float originX, float originY, boolean focused) {
            GlassRecipe recipe = recipe(focused);
            float p = progress;
            Path shape = shape(r, radius);
            GlassBackdrop.Layers g = GlassBackdrop.get(source);
            if (g == null || GlassBackdrop.screenWidth() <= 0) {
                fill.setColor(focused ? 0xE6FFFFFF : variant == CLEAR ? 0x40FFFFFF : 0xB32C2C2E);
                fill.setAlpha(Math.round(fill.getAlpha() * p));
                canvas.drawPath(shape, fill);
                drawRim(canvas, r, radius, p);
                return;
            }
            bind(g, originX, originY);
            blurredPaint.setAlpha(255);
            canvas.drawPath(shape, blurredPaint);
            int sharpAlpha = Math.round(255 * recipe.sharpAlpha(p));
            sharpPaint.setAlpha(sharpAlpha);
            canvas.drawPath(shape, sharpPaint);
            if (!frosted) drawLens(canvas, g, r, radius, originX, originY, sharpAlpha, lens * p);

            float lum = recipe == GlassRecipe.CLEAR || recipe == GlassRecipe.DARK ? luminance(r, originX, originY) : 0f;
            if (recipe == GlassRecipe.CLEAR) {
                float dim = GlassRecipe.clearDim(lum) * p;
                if (dim > 0.004f) {
                    fill.setColor(0xFF000000);
                    fill.setAlpha(Math.round(255 * dim));
                    canvas.drawPath(shape, fill);
                }
            }
            float tint = recipe == GlassRecipe.DARK && large ? GlassRecipe.largeTint(lum) * p : recipe.tintAlpha(p);
            fill.setColor(recipe.tintColor);
            fill.setAlpha(Math.round(255 * tint));
            canvas.drawPath(shape, fill);
            drawRim(canvas, r, radius, focused ? 0.6f * p : p);
        }

        /**
         * Redraws the band along the edge through {@link LensMesh}, so the backdrop there is pulled in from further
         * inside and folds over near the rim. Hardware canvases draw vertices from Android 10; before that the edge
         * stays flat.
         */
        private void drawLens(Canvas canvas, GlassBackdrop.Layers g, RectF r, float radius, float originX,
                              float originY, int sharpAlpha, float amount) {
            if (amount < 0.01f) return;
            if (canvas.isHardwareAccelerated() && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return;
            if (!mesh.update(r.width(), r.height(), radius, amount, 4 * density)) return;
            int save = canvas.save();
            canvas.translate(r.left, r.top);
            bind(g, originX + r.left, originY + r.top);
            blurredPaint.setAlpha(255);
            canvas.drawVertices(Canvas.VertexMode.TRIANGLES, mesh.verts.length, mesh.verts, 0, mesh.texs, 0,
                    null, 0, mesh.indices, 0, mesh.indexCount, blurredPaint);
            if (sharpAlpha > 0) {
                sharpPaint.setAlpha(sharpAlpha);
                canvas.drawVertices(Canvas.VertexMode.TRIANGLES, mesh.verts.length, mesh.verts, 0, mesh.texs, 0,
                        null, 0, mesh.indices, 0, mesh.indexCount, sharpPaint);
            }
            canvas.restoreToCount(save);
            bind(g, originX, originY);
        }

        /** The two backdrop copies as shaders whose space is this canvas's. */
        private void bind(GlassBackdrop.Layers g, float originX, float originY) {
            if (g.blurred != blurredBitmap) {
                blurredBitmap = g.blurred;
                blurredShader = new BitmapShader(g.blurred, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                blurredPaint.setShader(blurredShader);
            }
            if (g.sharp != sharpBitmap) {
                sharpBitmap = g.sharp;
                sharpShader = new BitmapShader(g.sharp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                sharpPaint.setShader(sharpShader);
            }
            float sw = GlassBackdrop.screenWidth(), sh = GlassBackdrop.screenHeight();
            matrix.setScale(sw / g.blurred.getWidth(), sh / g.blurred.getHeight());
            matrix.postTranslate(-originX, -originY);
            blurredShader.setLocalMatrix(matrix);
            matrix.setScale(sw / g.sharp.getWidth(), sh / g.sharp.getHeight());
            matrix.postTranslate(-originX, -originY);
            sharpShader.setLocalMatrix(matrix);
        }

        /**
         * The rim: additive white lobes at the top and bottom edges that fade out through the corners (a vertical
         * gradient, which for a round corner follows the normal's vertical part exactly), and under it a dark
         * hairline strongest at the sides.
         */
        void drawRim(Canvas canvas, RectF r, float radius, float intensity) {
            if (intensity <= 0.01f) return;
            if (r.top != rimTop || r.bottom != rimBottom || r.left != rimLeft || r.right != rimRight
                    || radius != rimRadius) {
                float h = r.height(), w = r.width();
                float fy = Math.min(0.5f, Math.max(0.01f, radius / h)), fx = Math.min(0.5f, Math.max(0.01f, radius / w));
                light.setShader(new LinearGradient(0, r.top, 0, r.bottom,
                        new int[] {0x4DFFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x40FFFFFF},
                        new float[] {0f, fy, 1f - fy, 1f}, Shader.TileMode.CLAMP));
                dark.setShader(new LinearGradient(r.left, 0, r.right, 0,
                        new int[] {0x4D000000, 0x00000000, 0x00000000, 0x4D000000},
                        new float[] {0f, fx, 1f - fx, 1f}, Shader.TileMode.CLAMP));
                rimTop = r.top;
                rimBottom = r.bottom;
                rimLeft = r.left;
                rimRight = r.right;
                rimRadius = radius;
            }
            int a = Math.round(255 * GlassRecipe.clamp01(intensity));
            dark.setAlpha(a);
            light.setAlpha(a);
            float di = dark.getStrokeWidth() / 2f;
            inner.set(r.left + di, r.top + di, r.right - di, r.bottom - di);
            canvas.drawPath(shape(inner, Math.max(0f, radius - di)), dark);
            float li = light.getStrokeWidth() / 2f;
            inner.set(r.left + li, r.top + li, r.right - li, r.bottom - li);
            canvas.drawPath(shape(inner, Math.max(0f, radius - li)), light);
        }
    }
}

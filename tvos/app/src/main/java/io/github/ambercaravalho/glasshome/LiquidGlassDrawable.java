package io.github.ambercaravalho.glasshome;

import android.animation.ValueAnimator;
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
     * flicker on mid-grey. The flip blends over {@code ms}. Returns whether it flipped, so the host can flip its
     * glyphs too.
     */
    boolean adaptAppearance(long ms) {
        boolean light = GlassRecipe.lightFor(luminanceUnder(), painter.isLight());
        if (light == painter.isLight()) return false;
        painter.setLight(light, ms, this::invalidateSelf);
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

    /**
     * Draws glass into a rectangle of any canvas, given where that canvas's origin sits on the screen. It draws in the
     * rectangle's own coordinates, so its outline, rim and shadow are built once per size, not every frame a surface
     * moves.
     */
    static final class Painter {
        /** High-contrast text is on: every surface draws frosted. Set once by Home at start. */
        static boolean frosted;
        /** What a surface takes to be under it when it doesn't look: mid-dark, as with no picture yet. */
        private static final float UNKNOWN_LUMINANCE = 0.3f;
        /** The platter shadow's blur and drop, in dp. */
        private static final float SHADOW_BLUR = 16f, SHADOW_DY = 6f;

        /** The backdrop now, and the one before it while a change fades in. */
        private final Shaders now = new Shaders(), was = new Shaders();
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint light = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dark = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shadowMaskPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Path body = new Path(), darkRim = new Path(), lightRim = new Path(), shadowPath = new Path();
        private final RectF local = new RectF();
        private final RectF inner = new RectF();
        private final LensMesh mesh = new LensMesh();
        private final float density;
        private final int variant;
        private int source = GlassBackdrop.WALLPAPER;
        private boolean lightGlass, large, frostedSurface;
        private float progress = 1f, lens = 1f;
        /** How light the glass is now, 0 (dark) to 1, between the two while a flip blends; and that blend. */
        private float lightness;
        private ValueAnimator lighting;
        private GlassRecipe mixed;
        private float mixedAt;
        /** The size and radius {@link #body} and the rim are built for. */
        private float builtW = -1f, builtH, builtRadius;
        private Bitmap shadowMask;
        private float shadowW = -1f, shadowH, shadowRadius;
        private int shadowPad;

        Painter(float density, int variant) {
            this.density = density;
            this.variant = variant;
            light.setStyle(Paint.Style.STROKE);
            light.setStrokeWidth(Math.max(1f, 0.8f * density));
            light.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
            dark.setStyle(Paint.Style.STROKE);
            dark.setStrokeWidth(Math.max(1f, 0.75f * density));
            shadowMaskPaint.setColor(0xFF000000);
        }

        /** Which backdrop this surface samples: GlassBackdrop.WALLPAPER, HOME or OVERLAY. */
        void setSource(int source) {
            this.source = source;
        }

        /**
         * Light Regular glass instead of dark, blending from what it is now over {@code ms}; {@code redraw} runs on
         * every frame of the blend.
         */
        void setLight(boolean light, long ms, Runnable redraw) {
            lightGlass = light;
            if (lighting != null) lighting.cancel();
            lighting = null;
            float to = light ? 1f : 0f;
            if (ms <= 0 || !Motion.on()) {
                lightness = to;
                return;
            }
            ValueAnimator a = ValueAnimator.ofFloat(lightness, to);
            a.setDuration(ms);
            a.addUpdateListener(v -> {
                lightness = (float) v.getAnimatedValue();
                redraw.run();
            });
            lighting = a;
            a.start();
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

        /** Frosted whatever the text contrast, for a surface of text to read, such as the release notes. */
        void setFrosted(boolean on) {
            frostedSurface = on;
        }

        private boolean isFrosted() {
            return frosted || frostedSurface;
        }

        GlassRecipe recipe(boolean focused) {
            if (focused) return GlassRecipe.FOCUSED;
            if (isFrosted()) return GlassRecipe.FROSTED;
            if (variant == CLEAR) return GlassRecipe.CLEAR;
            if (lightness <= 0f) return GlassRecipe.DARK;
            if (lightness >= 1f) return GlassRecipe.LIGHT;
            if (mixed == null || mixedAt != lightness) {
                mixed = GlassRecipe.mix(GlassRecipe.DARK, GlassRecipe.LIGHT, lightness);
                mixedAt = lightness;
            }
            return mixed;
        }

        /**
         * The mean luminance of what this surface sits on, for a rectangle in canvas coordinates. With Glass Effects
         * off nothing adapts, so it doesn't look.
         */
        float luminance(RectF r, float originX, float originY) {
            GlassBackdrop.Layers g = GlassBackdrop.get(source);
            if (g == null || !Performance.glass) return UNKNOWN_LUMINANCE;
            return g.luminance(originX + r.left, originY + r.top, originX + r.right, originY + r.bottom);
        }

        /**
         * A soft shadow under a surface drawn through this painter (views use their elevation instead). The glass
         * fill is opaque, so the shape under it is covered and only the shadow around it shows. The blur is drawn
         * once per size into a mask, then each frame only places it.
         */
        void drawShadow(Canvas canvas, RectF r, float radius, float alpha) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P || GlassBackdrop.get(source) == null) return;
            int a = Math.round(255 * GlassRecipe.clamp01(alpha * progress));
            if (a <= 0 || !shadowMask(r.width(), r.height(), radius)) return;
            shadowMaskPaint.setAlpha(a);
            canvas.drawBitmap(shadowMask, r.left - shadowPad, r.top - shadowPad, shadowMaskPaint);
        }

        private boolean shadowMask(float w, float h, float radius) {
            if (shadowMask != null && w == shadowW && h == shadowH && radius == shadowRadius) return true;
            if (shadowMask != null) shadowMask.recycle();
            shadowMask = null;
            float blur = SHADOW_BLUR * density, dy = SHADOW_DY * density;
            int pad = (int) Math.ceil(blur * 1.5f + dy);
            try {
                shadowMask = Bitmap.createBitmap((int) Math.ceil(w) + 2 * pad, (int) Math.ceil(h) + 2 * pad,
                        Bitmap.Config.ALPHA_8);
            } catch (IllegalArgumentException | OutOfMemoryError e) {
                return false;
            }
            shadowW = w;
            shadowH = h;
            shadowRadius = radius;
            shadowPad = pad;
            shadow.setColor(0xFF000000);
            shadow.setShadowLayer(blur, 0, dy, 0xFF000000);
            local.set(pad, pad, pad + w, pad + h);
            new Canvas(shadowMask).drawPath(GlassShape.build(shadowPath, local, radius), shadow);
            return true;
        }

        void paint(Canvas canvas, RectF r, float radius, float originX, float originY, boolean focused) {
            GlassRecipe recipe = recipe(focused);
            float p = progress, w = r.width(), h = r.height();
            if (w <= 0f || h <= 0f) return;
            Path shape = build(w, h, radius);
            local.set(0, 0, w, h);
            float ox = originX + r.left, oy = originY + r.top;
            int save = canvas.save();
            canvas.translate(r.left, r.top);
            GlassBackdrop.Layers g = GlassBackdrop.get(source);
            if (g == null || GlassBackdrop.screenWidth() <= 0) {
                fill.setColor(focused ? 0xE6FFFFFF : variant == CLEAR ? 0x40FFFFFF : 0xB32C2C2E);
                fill.setAlpha(Math.round(fill.getAlpha() * p));
                canvas.drawPath(shape, fill);
                drawRim(canvas, p);
                canvas.restoreToCount(save);
                return;
            }
            int sharpAlpha = Math.round(255 * recipe.sharpAlpha(p));
            // A change of backdrop fades in over the one before, as the picture behind does.
            GlassBackdrop.Layers before = GlassBackdrop.previous(source);
            float in = 1f;
            if (before != null) {
                in = GlassBackdrop.fade(source);
                was.bind(before, ox, oy);
                was.blurred.setAlpha(255);
                canvas.drawPath(shape, was.blurred);
                if (Performance.glass) {
                    was.sharp.setAlpha(sharpAlpha);
                    canvas.drawPath(shape, was.sharp);
                }
            } else {
                was.clear();
            }
            now.bind(g, ox, oy);
            now.blurred.setAlpha(Math.round(255 * in));
            canvas.drawPath(shape, now.blurred);
            // Glass Effects off: the blurred backdrop and the tint only, no sharp layer and no lens.
            if (Performance.glass) {
                now.sharp.setAlpha(Math.round(sharpAlpha * in));
                canvas.drawPath(shape, now.sharp);
                if (!isFrosted()) drawLens(canvas, g, local, radius, ox, oy, sharpAlpha, lens * p, in);
            }

            float lum = recipe == GlassRecipe.CLEAR || recipe == GlassRecipe.DARK ? luminance(local, ox, oy) : 0f;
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
            drawRim(canvas, focused ? 0.6f * p : p);
            canvas.restoreToCount(save);
        }

        /** The outline, rim paths and rim gradients for a {@code w} x {@code h} surface, rebuilt only when it changes. */
        private Path build(float w, float h, float radius) {
            if (w == builtW && h == builtH && radius == builtRadius) return body;
            builtW = w;
            builtH = h;
            builtRadius = radius;
            local.set(0, 0, w, h);
            GlassShape.build(body, local, radius);
            float di = dark.getStrokeWidth() / 2f;
            inner.set(di, di, w - di, h - di);
            GlassShape.build(darkRim, inner, Math.max(0f, radius - di));
            float li = light.getStrokeWidth() / 2f;
            inner.set(li, li, w - li, h - li);
            GlassShape.build(lightRim, inner, Math.max(0f, radius - li));
            float fy = Math.min(0.5f, Math.max(0.01f, radius / h)), fx = Math.min(0.5f, Math.max(0.01f, radius / w));
            light.setShader(new LinearGradient(0, 0, 0, h,
                    new int[] {0x4DFFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x40FFFFFF},
                    new float[] {0f, fy, 1f - fy, 1f}, Shader.TileMode.CLAMP));
            dark.setShader(new LinearGradient(0, 0, w, 0,
                    new int[] {0x4D000000, 0x00000000, 0x00000000, 0x4D000000},
                    new float[] {0f, fx, 1f - fx, 1f}, Shader.TileMode.CLAMP));
            return body;
        }

        /**
         * Redraws the band along the edge through {@link LensMesh}, so the backdrop there is pulled in from further
         * inside and folds over near the rim. Hardware canvases draw vertices from Android 10; before that the edge
         * stays flat. While a change of backdrop fades in, the bent band is the new one at {@code in}, over the flat
         * mix already drawn.
         */
        private void drawLens(Canvas canvas, GlassBackdrop.Layers g, RectF r, float radius, float originX,
                              float originY, int sharpAlpha, float amount, float in) {
            if (amount < 0.01f) return;
            if (canvas.isHardwareAccelerated() && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return;
            if (!mesh.update(r.width(), r.height(), radius, amount, 4 * density)) return;
            int save = canvas.save();
            canvas.translate(r.left, r.top);
            now.bind(g, originX + r.left, originY + r.top);
            now.blurred.setAlpha(Math.round(255 * in));
            canvas.drawVertices(Canvas.VertexMode.TRIANGLES, mesh.verts.length, mesh.verts, 0, mesh.texs, 0,
                    null, 0, mesh.indices, 0, mesh.indexCount, now.blurred);
            if (sharpAlpha > 0) {
                now.sharp.setAlpha(Math.round(sharpAlpha * in));
                canvas.drawVertices(Canvas.VertexMode.TRIANGLES, mesh.verts.length, mesh.verts, 0, mesh.texs, 0,
                        null, 0, mesh.indices, 0, mesh.indexCount, now.sharp);
            }
            canvas.restoreToCount(save);
            now.bind(g, originX, originY);
        }

        /**
         * The rim: additive white lobes at the top and bottom edges that fade out through the corners (a vertical
         * gradient, which for a round corner follows the normal's vertical part exactly), and under it a dark
         * hairline strongest at the sides. Drawn in the surface's own coordinates, after {@link #build}.
         */
        private void drawRim(Canvas canvas, float intensity) {
            if (intensity <= 0.01f) return;
            int a = Math.round(255 * GlassRecipe.clamp01(intensity));
            dark.setAlpha(a);
            light.setAlpha(a);
            canvas.drawPath(darkRim, dark);
            canvas.drawPath(lightRim, light);
        }
    }

    /** A backdrop's two copies as shaders whose space is the surface's canvas, rebuilt only when the copies change. */
    private static final class Shaders {
        final Paint blurred = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        final Paint sharp = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Matrix matrix = new Matrix();
        private Bitmap blurredBitmap, sharpBitmap;
        private BitmapShader blurredShader, sharpShader;

        void bind(GlassBackdrop.Layers g, float originX, float originY) {
            if (g.blurred != blurredBitmap) {
                blurredBitmap = g.blurred;
                blurredShader = new BitmapShader(g.blurred, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                blurred.setShader(blurredShader);
            }
            if (g.sharp != sharpBitmap) {
                sharpBitmap = g.sharp;
                sharpShader = new BitmapShader(g.sharp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                sharp.setShader(sharpShader);
            }
            float sw = GlassBackdrop.screenWidth(), sh = GlassBackdrop.screenHeight();
            matrix.setScale(sw / g.blurred.getWidth(), sh / g.blurred.getHeight());
            matrix.postTranslate(-originX, -originY);
            blurredShader.setLocalMatrix(matrix);
            matrix.setScale(sw / g.sharp.getWidth(), sh / g.sharp.getHeight());
            matrix.postTranslate(-originX, -originY);
            sharpShader.setLocalMatrix(matrix);
        }

        /** Lets go of the copies, so a backdrop that has faded out isn't kept alive. */
        void clear() {
            if (blurredBitmap == null && sharpBitmap == null) return;
            blurredBitmap = sharpBitmap = null;
            blurredShader = sharpShader = null;
            blurred.setShader(null);
            sharp.setShader(null);
        }
    }
}

package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * A row on glass: a {@link VibrantFill} that lights up when focused, with an optional icon, a title, and an optional
 * value, check or dot at its end, all in {@code glass_ink}. Menus and Control Center use {@link Size#COMPACT} rows,
 * Home Settings {@link Size#REGULAR} ones. The caller sets the layout params and the click listener.
 */
final class GlassRow {
    enum Size {
        /** Corners concentric with Control Center's and the menus' panels. */
        COMPACT(36, 14, 12, 16, 12, HomeText.Role.LABEL),
        REGULAR(40, 10, 18, 16, 16, HomeText.Role.ROW);

        /** In reference dp, scaled by {@link HomeMetrics}. */
        final int height, radius, padding, icon, trailingGap;
        final HomeText.Role text;

        Size(int height, int radius, int padding, int icon, int trailingGap, HomeText.Role text) {
            this.height = height;
            this.radius = radius;
            this.padding = padding;
            this.icon = icon;
            this.trailingGap = trailingGap;
            this.text = text;
        }
    }

    private static final int ICON_GAP = 10, VALUE_MAX_WIDTH = 170, DOT = 7;

    final LinearLayout view;
    private final Context ctx;
    private final HomeMetrics m;
    private final Size size;

    /** A row with {@code fill} at rest (0 for none) and {@code icon} before the title (0 for none). */
    GlassRow(Context ctx, HomeMetrics m, Size size, int fill, int icon, CharSequence title) {
        this.ctx = ctx;
        this.m = m;
        this.size = size;
        view = new LinearLayout(ctx);
        view.setOrientation(LinearLayout.HORIZONTAL);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setPadding(m.px(size.padding), 0, m.px(size.padding), 0);
        view.setMinimumHeight(m.px(size.height));
        view.setFocusable(true);
        view.setClickable(true);
        view.setBackground(new VibrantFill(m.px(size.radius), fill, HomeStyle.FILL_FOCUSED));
        if (icon != 0) {
            LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(m.px(size.icon), m.px(size.icon));
            il.rightMargin = m.px(ICON_GAP);
            view.addView(icon(ctx, icon), il);
        }
        TextView t = HomeText.line(ctx, size.text, m);
        t.setText(title);
        t.setDuplicateParentStateEnabled(true);
        view.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
    }

    /** A dimmed value after the title, such as the current choice. */
    GlassRow value(CharSequence text) {
        TextView v = HomeText.line(ctx, size.text, m);
        v.setAlpha(HomeStyle.INK_SECONDARY_ALPHA);
        v.setText(text);
        v.setMaxWidth(m.px(VALUE_MAX_WIDTH));
        v.setDuplicateParentStateEnabled(true);
        view.addView(v, trailing(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return this;
    }

    GlassRow check() {
        int side = m.px(size.icon);
        view.addView(icon(ctx, R.drawable.ic_check), trailing(side, side));
        return this;
    }

    /** A small dot in {@code color}, such as an input's "connected" green. */
    GlassRow dot(int color) {
        View dot = new View(ctx);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        dot.setBackground(g);
        int side = m.px(DOT);
        view.addView(dot, trailing(side, side));
        return this;
    }

    private LinearLayout.LayoutParams trailing(int w, int h) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(w, h);
        lp.leftMargin = m.px(size.trailingGap);
        return lp;
    }

    /** An icon in {@code glass_ink} that follows its parent's focus. */
    static ImageView icon(Context ctx, int res) {
        ImageView i = new ImageView(ctx);
        i.setImageResource(res);
        i.setImageTintList(ctx.getColorStateList(R.color.glass_ink));
        i.setDuplicateParentStateEnabled(true);
        return i;
    }
}

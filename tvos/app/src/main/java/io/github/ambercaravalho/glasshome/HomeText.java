package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.util.SparseArray;
import android.util.TypedValue;
import android.widget.TextView;

/**
 * Home's type scale. Every piece of text has a {@link Role}: its size on the 960 x 540 dp reference screen, its Inter
 * weight, its color and its shadow. Sizes scale through {@link HomeMetrics}, like the rest of the geometry.
 */
final class HomeText {
    /** A role's color when it is {@code R.color.glass_ink}, for text on glass. */
    static final int INK = 0;

    enum Shadow {
        NONE(0f, 0),
        SOFT(6f, HomeStyle.SHADOW_SOFT),
        STRONG(7f, HomeStyle.SHADOW_STRONG);

        final float radius;
        final int color;

        Shadow(float radius, int color) {
            this.radius = radius;
            this.color = color;
        }
    }

    enum Role {
        /** The Top Shelf title. */
        DISPLAY(44f, R.font.inter_bold, HomeStyle.TEXT, Shadow.SOFT),
        /** Control Center's and the screensaver's time. */
        CLOCK(30f, R.font.inter_semibold, HomeStyle.TEXT, Shadow.NONE),
        /** A Home Settings page's title. */
        PAGE_TITLE(26f, R.font.inter_semibold, HomeStyle.TEXT, Shadow.NONE),
        /** A screensaver photo's title. */
        CAPTION(20f, R.font.inter_semibold, HomeStyle.TEXT, Shadow.STRONG),
        /** A Home Settings row and its text field. */
        ROW(15f, R.font.inter_medium, INK, Shadow.NONE),
        /** Descriptions and status lines. */
        BODY(13f, R.font.inter_regular, HomeStyle.TEXT_SECONDARY, Shadow.NONE),
        /** A Control Center tile's name and a Top Shelf section's title. */
        HEADING(12f, R.font.inter_semibold, INK, Shadow.NONE),
        /** Menu and Control Center rows, and the edit hint. */
        LABEL(12f, R.font.inter_medium, INK, Shadow.NONE),
        /** The status pill, the date, a focused card's name and a photo's credit. */
        SMALL(11f, R.font.inter_medium, INK, Shadow.NONE),
        /** A Control Center tile's detail, such as the network's name. */
        DETAIL(10f, R.font.inter_regular, INK, Shadow.NONE);

        final float size;
        final int font, color;
        final Shadow shadow;

        Role(float size, int font, int color, Shadow shadow) {
            this.size = size;
            this.font = font;
            this.color = color;
            this.shadow = shadow;
        }
    }

    /** Main thread only, like the views that use them. */
    private static final SparseArray<Typeface> FONTS = new SparseArray<>();

    private HomeText() {
    }

    static TextView make(Context ctx, Role role, HomeMetrics m) {
        return style(new TextView(ctx), role, m);
    }

    /** One line, cut short with an ellipsis. */
    static TextView line(Context ctx, Role role, HomeMetrics m) {
        TextView t = make(ctx, role, m);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    static <T extends TextView> T style(T t, Role role, HomeMetrics m) {
        Context ctx = t.getContext();
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, size(role, m));
        t.setTypeface(font(ctx, role.font));
        t.setIncludeFontPadding(false);
        if (role.color == INK) t.setTextColor(ctx.getColorStateList(R.color.glass_ink));
        else t.setTextColor(role.color);
        shadow(t, role.shadow, m);
        return t;
    }

    static void shadow(TextView t, Shadow s, HomeMetrics m) {
        if (s == Shadow.NONE) t.setShadowLayer(0f, 0f, 0f, 0);
        else t.setShadowLayer(s.radius * m.dp, 0f, m.dp, s.color);
    }

    /** {@code role}'s size in pixels on this screen. */
    static float size(Role role, HomeMetrics m) {
        return role.size * m.dp;
    }

    static Typeface font(Context ctx, int res) {
        Typeface t = FONTS.get(res);
        if (t == null) {
            t = ctx.getResources().getFont(res);
            FONTS.put(res, t);
        }
        return t;
    }
}

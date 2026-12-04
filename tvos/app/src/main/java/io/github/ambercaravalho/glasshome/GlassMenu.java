package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * A tvOS context menu: a Liquid Glass panel of rows that drops out of the button or card it belongs to. It lives in
 * Home's overlay layer (a {@link FocusTrap}), so focus stays inside until Back or a choice closes it.
 */
final class GlassMenu {

    static final class Row {
        final int icon;
        final CharSequence title;
        final boolean dot;
        final Runnable action;

        Row(int icon, CharSequence title, boolean dot, Runnable action) {
            this.icon = icon;
            this.title = title;
            this.dot = dot;
            this.action = action;
        }
    }

    private final FocusTrap overlay;
    private final LinearLayout panel;
    private final View restoreFocus;
    private Runnable onDismiss;
    private Runnable previousBack;

    private GlassMenu(FocusTrap overlay, LinearLayout panel, View restoreFocus) {
        this.overlay = overlay;
        this.panel = panel;
        this.restoreFocus = restoreFocus;
    }

    /**
     * Shows the rows under {@code anchor} (or over it when there is no room below), aligned to its right edge when
     * {@code alignEnd}. Focus goes back to {@code anchor} when the menu closes.
     */
    static GlassMenu show(FocusTrap overlay, View anchor, List<Row> rows, boolean alignEnd, int minWidth) {
        Context ctx = overlay.getContext();
        float dp = ctx.getResources().getDisplayMetrics().density;
        LinearLayout panel = new LinearLayout(ctx);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(6 * dp);
        panel.setPadding(pad, pad, pad, pad);
        panel.setBackground(new LiquidGlassDrawable(panel, 20 * dp));
        panel.setElevation(12 * dp);
        GlassMenu menu = new GlassMenu(overlay, panel, anchor);
        for (Row r : rows) panel.addView(menu.row(ctx, r, dp));

        panel.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int w = Math.max(minWidth, Math.min(panel.getMeasuredWidth(), Math.round(320 * dp)));
        int h = panel.getMeasuredHeight();
        int[] a = new int[2], o = new int[2];
        anchor.getLocationOnScreen(a);
        overlay.getLocationOnScreen(o);
        int ax = a[0] - o[0], ay = a[1] - o[1];
        int gapPx = Math.round(8 * dp);
        int x = alignEnd ? ax + anchor.getWidth() - w : ax;
        int y = ay + anchor.getHeight() + gapPx;
        boolean above = y + h > overlay.getHeight() - gapPx;
        if (above) y = Math.max(gapPx, ay - h - gapPx);
        x = Math.max(gapPx, Math.min(x, overlay.getWidth() - w - gapPx));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.leftMargin = x;
        lp.topMargin = y;
        lp.gravity = Gravity.TOP | Gravity.START;
        overlay.addView(panel, lp);
        overlay.setVisibility(View.VISIBLE);

        panel.setPivotX(alignEnd ? w : 0);
        panel.setPivotY(above ? h : 0);
        panel.setScaleX(0.9f);
        panel.setScaleY(0.9f);
        panel.setAlpha(0f);
        panel.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(200)
                .setInterpolator(new DecelerateInterpolator(1.6f)).start();
        if (panel.getChildCount() > 0) panel.getChildAt(0).requestFocus();
        menu.previousBack = overlay.getOnBack();
        overlay.setOnBack(menu::dismiss);
        return menu;
    }

    GlassMenu setOnDismiss(Runnable r) {
        onDismiss = r;
        return this;
    }

    void dismiss() {
        if (panel.getParent() == null) return;
        overlay.setOnBack(previousBack);
        panel.animate().cancel();
        overlay.removeView(panel);
        if (overlay.getChildCount() == 0) overlay.setVisibility(View.GONE);
        if (restoreFocus != null && restoreFocus.isAttachedToWindow()) restoreFocus.requestFocus();
        if (onDismiss != null) onDismiss.run();
    }

    private View row(Context ctx, Row r, float dp) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int ph = Math.round(12 * dp), pv = Math.round(8 * dp);
        row.setPadding(ph, pv, Math.round(16 * dp), pv);
        row.setMinimumHeight(Math.round(36 * dp));
        row.setFocusable(true);
        row.setClickable(true);
        row.setBackground(rowBackground(14 * dp));
        ColorStateList ink = ctx.getColorStateList(R.color.glass_ink);
        if (r.icon != 0) {
            ImageView icon = new ImageView(ctx);
            icon.setImageResource(r.icon);
            icon.setImageTintList(ink);
            icon.setDuplicateParentStateEnabled(true);
            int side = Math.round(18 * dp);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(side, side);
            lp.rightMargin = Math.round(10 * dp);
            row.addView(icon, lp);
        }
        TextView title = new TextView(ctx);
        title.setText(r.title);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        title.setTextColor(ink);
        title.setTypeface(ctx.getResources().getFont(R.font.inter_medium));
        title.setSingleLine(true);
        title.setDuplicateParentStateEnabled(true);
        row.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (r.dot) {
            View dot = new View(ctx);
            GradientDrawable g = new GradientDrawable();
            g.setShape(GradientDrawable.OVAL);
            g.setColor(0xFF30D158);
            dot.setBackground(g);
            int side = Math.round(7 * dp);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(side, side);
            lp.leftMargin = Math.round(12 * dp);
            row.addView(dot, lp);
        }
        row.setOnClickListener(v -> {
            dismiss();
            if (r.action != null) r.action.run();
        });
        return row;
    }

    static StateListDrawable rowBackground(float radius) {
        GradientDrawable focused = new GradientDrawable();
        focused.setColor(0xF5FFFFFF);
        focused.setCornerRadius(radius);
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[] {android.R.attr.state_focused}, focused);
        return s;
    }
}

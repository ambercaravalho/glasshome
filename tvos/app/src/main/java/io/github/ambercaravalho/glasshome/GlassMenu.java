package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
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
    private final GlassMorph morph;
    private Runnable onDismiss;
    private Runnable previousBack;

    private GlassMenu(FocusTrap overlay, LinearLayout panel, View restoreFocus, GlassMorph morph) {
        this.overlay = overlay;
        this.panel = panel;
        this.restoreFocus = restoreFocus;
        this.morph = morph;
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
        LiquidGlassDrawable glass = new LiquidGlassDrawable(panel, 20 * dp);
        glass.painter.setLarge(true);
        glass.painter.setSource(GlassBackdrop.OVERLAY);
        panel.setBackground(glass);
        // Above whatever is already open in the overlay, such as Control Center under its Inputs menu.
        float top = 0f;
        for (int i = 0; i < overlay.getChildCount(); i++) top = Math.max(top, overlay.getChildAt(i).getZ());
        panel.setElevation(Math.max(12 * dp, top + 4 * dp));
        panel.post(glass::adaptShadow);
        GlassMenu menu = new GlassMenu(overlay, panel, anchor, new GlassMorph(panel, glass, anchor, 20 * dp));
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

        menu.morph.open();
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
        if (panel.getParent() == null || morph.isClosing()) return;
        overlay.setOnBack(previousBack);
        if (restoreFocus != null && restoreFocus.isAttachedToWindow()) restoreFocus.requestFocus();
        morph.close(() -> {
            overlay.removeView(panel);
            if (overlay.getChildCount() == 0) overlay.setVisibility(View.GONE);
        });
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
        row.setBackground(new VibrantFill(14 * dp, 0, ControlCenter.FILL_FOCUSED));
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
            if (morph.isClosing()) return;
            dismiss();
            if (r.action != null) r.action.run();
        });
        return row;
    }
}

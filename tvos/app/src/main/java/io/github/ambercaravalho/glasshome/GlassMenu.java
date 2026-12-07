package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import java.util.List;

/**
 * A tvOS context menu: a Liquid Glass panel of rows that drops out of the button or card it belongs to. It lives in
 * Home's overlay layer (a {@link FocusTrap}), so focus stays inside until Back or a choice closes it.
 */
final class GlassMenu {
    private static final int RADIUS = 20, PADDING = 6, MAX_WIDTH = 320, GAP = 8, ELEVATION = 12;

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
    static GlassMenu show(FocusTrap overlay, View anchor, HomeMetrics m, List<Row> rows, boolean alignEnd,
                          int minWidth) {
        Context ctx = overlay.getContext();
        LinearLayout panel = new LinearLayout(ctx);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = m.px(PADDING);
        panel.setPadding(pad, pad, pad, pad);
        LiquidGlassDrawable glass = new LiquidGlassDrawable(panel, m.px(RADIUS));
        glass.painter.setLarge(true);
        glass.painter.setSource(GlassBackdrop.OVERLAY);
        panel.setBackground(glass);
        // Above whatever is already open in the overlay, such as Control Center under its Inputs menu.
        float top = 0f;
        for (int i = 0; i < overlay.getChildCount(); i++) top = Math.max(top, overlay.getChildAt(i).getZ());
        panel.setElevation(Math.max(m.px(ELEVATION), top + m.px(4)));
        panel.post(glass::adaptShadow);
        GlassMenu menu = new GlassMenu(overlay, panel, anchor, new GlassMorph(panel, glass, anchor, m.px(RADIUS)));
        for (Row r : rows) panel.addView(menu.row(ctx, m, r));

        panel.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int w = Math.max(minWidth, Math.min(panel.getMeasuredWidth(), m.px(MAX_WIDTH)));
        int h = panel.getMeasuredHeight();
        int[] a = new int[2], o = new int[2];
        anchor.getLocationOnScreen(a);
        overlay.getLocationOnScreen(o);
        int ax = a[0] - o[0], ay = a[1] - o[1];
        int gap = m.px(GAP);
        int x = alignEnd ? ax + anchor.getWidth() - w : ax;
        int y = ay + anchor.getHeight() + gap;
        boolean above = y + h > overlay.getHeight() - gap;
        if (above) y = Math.max(gap, ay - h - gap);
        x = Math.max(gap, Math.min(x, overlay.getWidth() - w - gap));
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

    private View row(Context ctx, HomeMetrics m, Row r) {
        GlassRow row = new GlassRow(ctx, m, GlassRow.Size.COMPACT, 0, r.icon, r.title);
        if (r.dot) row.dot(HomeStyle.CONNECTED);
        row.view.setOnClickListener(v -> {
            if (morph.isClosing()) return;
            dismiss();
            if (r.action != null) r.action.run();
        });
        return row.view;
    }
}

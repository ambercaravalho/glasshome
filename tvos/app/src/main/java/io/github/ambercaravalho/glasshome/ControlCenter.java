package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.content.Intent;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

/**
 * tvOS Control Center: a glass panel that drops from the time pill, with the time and date, a tile for the network,
 * Inputs, Picture and the screensaver, then TV Settings, Home Settings and Edit Home Screen. Back or Home closes it.
 */
final class ControlCenter {
    interface Host {
        void showInputsFrom(View anchor);
        void startScreensaver();
        void editHome();
        void openHomeSettings();

        /** A newer glasshome is waiting: Home Settings gets a dot. */
        boolean updateAvailable();
    }

    private final FocusTrap overlay;
    private final View scrim;
    private final LinearLayout panel;
    private final View anchor;
    private final Runnable previousBack;
    private final GlassMorph morph;

    private ControlCenter(FocusTrap overlay, View scrim, LinearLayout panel, View anchor, GlassMorph morph) {
        this.overlay = overlay;
        this.scrim = scrim;
        this.panel = panel;
        this.anchor = anchor;
        this.morph = morph;
        this.previousBack = overlay.getOnBack();
    }

    static ControlCenter show(FocusTrap overlay, View anchor, HomeMetrics m, Host host) {
        Context ctx = overlay.getContext();
        View scrim = new View(ctx);
        scrim.setBackgroundColor(HomeStyle.OVERLAY_SCRIM);
        scrim.setAlpha(0f);
        overlay.addView(scrim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout panel = new LinearLayout(ctx);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = m.px(14);
        panel.setPadding(pad, pad, pad, pad);
        LiquidGlassDrawable glass = new LiquidGlassDrawable(panel, m.px(28));
        glass.painter.setLarge(true);
        glass.painter.setSource(GlassBackdrop.OVERLAY);
        panel.setBackground(glass);
        panel.setElevation(m.px(16));
        panel.post(glass::adaptShadow);
        GlassMorph morph = new GlassMorph(panel, glass, anchor, m.px(28)).setListener(scrim::setAlpha);
        ControlCenter cc = new ControlCenter(overlay, scrim, panel, anchor, morph);

        // The time and date.
        TextClock time = HomeText.style(new TextClock(ctx), HomeText.Role.CLOCK, m);
        time.setFormat12Hour("h:mm");
        time.setFormat24Hour("H:mm");
        panel.addView(time);
        TextClock date = HomeText.style(new TextClock(ctx), HomeText.Role.SMALL, m);
        date.setFormat12Hour("EEEE, MMMM d");
        date.setFormat24Hour("EEEE, d MMMM");
        date.setTextColor(HomeStyle.TEXT_SECONDARY);
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        dl.topMargin = m.px(3);
        dl.bottomMargin = m.px(12);
        panel.addView(date, dl);

        // Two rows of two tiles.
        Network net = Network.current(ctx);
        int netIcon = net.kind == Network.ETHERNET ? R.drawable.ic_ethernet : R.drawable.ic_wifi;
        String netTitle = ctx.getString(net.kind == Network.ETHERNET ? R.string.ethernet : R.string.wifi);
        String netDetail = net.kind == Network.NONE ? ctx.getString(R.string.wifi_off)
                : net.ssid != null ? net.ssid : net.kind == Network.ETHERNET ? null : "";
        LinearLayout r1 = cc.tileRow(ctx, m);
        View wifi = cc.tile(ctx, m, r1, netIcon, netTitle, netDetail, true, v -> {
            cc.dismiss(false);
            SystemIntents.open(ctx, wifiSettings(ctx));
        });
        cc.tile(ctx, m, r1, R.drawable.ic_input, ctx.getString(R.string.inputs), null, false,
                v -> host.showInputsFrom(v));
        LinearLayout r2 = cc.tileRow(ctx, m);
        cc.tile(ctx, m, r2, R.drawable.ic_picture, ctx.getString(R.string.picture), null, true, v -> {
            cc.dismiss(false);
            SystemIntents.open(ctx, SystemIntents.picture(ctx));
        });
        cc.tile(ctx, m, r2, R.drawable.ic_screensaver, ctx.getString(R.string.screensaver), null, false, v -> {
            cc.dismiss(false);
            host.startScreensaver();
        });

        // Full-width rows.
        cc.wideRow(ctx, m, R.drawable.ic_settings, ctx.getString(R.string.tv_settings), false, v -> {
            cc.dismiss(false);
            SystemIntents.open(ctx, SystemIntents.settings(ctx));
        });
        boolean update = host.updateAvailable();
        cc.wideRow(ctx, m, R.drawable.ic_sliders, ctx.getString(R.string.home_settings), update, v -> {
            cc.dismiss(false);
            host.openHomeSettings();
        });
        cc.wideRow(ctx, m, R.drawable.ic_apps, ctx.getString(R.string.edit_home), false, v -> {
            cc.dismiss(true);
            host.editHome();
        });
        int w = m.px(300);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        lp.topMargin = m.pillTop;
        lp.rightMargin = m.pillRight;
        overlay.addView(panel, lp);
        overlay.setVisibility(View.VISIBLE);
        morph.open();
        wifi.requestFocus();
        overlay.setOnBack(() -> cc.dismiss(true));
        return cc;
    }

    private static Intent wifiSettings(Context ctx) {
        Intent wifi = new Intent(Settings.ACTION_WIFI_SETTINGS);
        return ctx.getPackageManager().resolveActivity(wifi, 0) != null ? wifi : SystemIntents.settings(ctx);
    }

    /** Closes the panel; focus goes back to the time pill when {@code restoreFocus}. */
    void dismiss(boolean restoreFocus) {
        if (panel.getParent() == null || morph.isClosing()) return;
        overlay.setOnBack(previousBack);
        if (restoreFocus && anchor.isAttachedToWindow()) anchor.requestFocus();
        morph.close(() -> {
            overlay.removeView(panel);
            overlay.removeView(scrim);
            if (overlay.getChildCount() == 0) overlay.setVisibility(View.GONE);
        });
    }

    private LinearLayout tileRow(Context ctx, HomeMetrics m) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.px(64));
        lp.bottomMargin = m.px(10);
        panel.addView(row, lp);
        return row;
    }

    private View tile(Context ctx, HomeMetrics m, LinearLayout row, int icon, String title, String detail, boolean first,
                      View.OnClickListener click) {
        LinearLayout t = new LinearLayout(ctx);
        t.setOrientation(LinearLayout.VERTICAL);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(m.px(12), m.px(8), m.px(10), m.px(8));
        t.setFocusable(true);
        t.setClickable(true);
        t.setBackground(new VibrantFill(m.px(18), HomeStyle.FILL, HomeStyle.FILL_FOCUSED));
        t.setOnClickListener(v -> {
            if (!morph.isClosing()) click.onClick(v);
        });
        t.addView(GlassRow.icon(ctx, icon), new LinearLayout.LayoutParams(m.px(18), m.px(18)));
        TextView tv = label(ctx, m, HomeText.Role.HEADING, title);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        tl.topMargin = m.px(6);
        t.addView(tv, tl);
        if (detail != null && !detail.isEmpty()) {
            TextView d = label(ctx, m, HomeText.Role.DETAIL, detail);
            d.setAlpha(HomeStyle.INK_SECONDARY_ALPHA);
            t.addView(d);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        if (first) lp.rightMargin = m.px(10);
        row.addView(t, lp);
        return t;
    }

    /** A full-width row; {@code dot} adds the red badge at its end. */
    private void wideRow(Context ctx, HomeMetrics m, int icon, String title, boolean dot, View.OnClickListener click) {
        GlassRow r = new GlassRow(ctx, m, GlassRow.Size.COMPACT, HomeStyle.FILL, icon, title);
        if (dot) r.dot(HomeStyle.BADGE);
        r.view.setOnClickListener(v -> {
            if (!morph.isClosing()) click.onClick(v);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                m.px(GlassRow.Size.COMPACT.height));
        lp.topMargin = m.px(6);
        panel.addView(r.view, lp);
    }

    private static TextView label(Context ctx, HomeMetrics m, HomeText.Role role, String text) {
        TextView tv = HomeText.line(ctx, role, m);
        tv.setText(text);
        tv.setDuplicateParentStateEnabled(true);
        return tv;
    }
}

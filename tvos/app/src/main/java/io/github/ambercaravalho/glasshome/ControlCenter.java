package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

/**
 * tvOS Control Center: a glass panel that drops from the time pill, with the time and date, a tile for the network,
 * Inputs, Picture and the screensaver, then Settings, Edit Home Screen and Hidden Apps. Back or Home closes it.
 */
final class ControlCenter {
    /** Tiles and rows sit on the panel's glass, so they are fills, not glass of their own. */
    static final int FILL = 0x1FFFFFFF, FILL_FOCUSED = 0xF2FFFFFF;
    /** The dimming between Home and the panel; Home's snapshot for the panel's glass is darkened to match. */
    static final int SCRIM = 0x66000000;

    interface Host {
        void showInputsFrom(View anchor);
        void startScreensaver();
        void editHome();
        void showHiddenApps(View anchor);
        void openHomeSettings();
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
        scrim.setBackgroundColor(SCRIM);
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
        TextClock time = new TextClock(ctx);
        time.setFormat12Hour("h:mm");
        time.setFormat24Hour("H:mm");
        time.setTextColor(0xFFFFFFFF);
        time.setTextSize(TypedValue.COMPLEX_UNIT_PX, m.px(30));
        time.setTypeface(ctx.getResources().getFont(R.font.inter_semibold));
        time.setIncludeFontPadding(false);
        panel.addView(time);
        TextClock date = new TextClock(ctx);
        date.setFormat12Hour("EEEE, MMMM d");
        date.setFormat24Hour("EEEE, d MMMM");
        date.setTextColor(0xB3FFFFFF);
        date.setTextSize(TypedValue.COMPLEX_UNIT_PX, m.px(11));
        date.setTypeface(ctx.getResources().getFont(R.font.inter_medium));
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
        cc.wideRow(ctx, m, R.drawable.ic_settings, ctx.getString(R.string.tv_settings), v -> {
            cc.dismiss(false);
            SystemIntents.open(ctx, SystemIntents.settings(ctx));
        });
        cc.wideRow(ctx, m, R.drawable.ic_sliders, ctx.getString(R.string.home_settings), v -> {
            cc.dismiss(false);
            host.openHomeSettings();
        });
        cc.wideRow(ctx, m, R.drawable.ic_apps, ctx.getString(R.string.edit_home), v -> {
            cc.dismiss(true);
            host.editHome();
        });
        cc.wideRow(ctx, m, R.drawable.ic_home_settings, ctx.getString(R.string.hidden_apps), host::showHiddenApps);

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
        t.setBackground(new VibrantFill(m.px(18), FILL, FILL_FOCUSED));
        t.setOnClickListener(v -> {
            if (!morph.isClosing()) click.onClick(v);
        });
        ColorStateList ink = ctx.getColorStateList(R.color.glass_ink);
        ImageView i = new ImageView(ctx);
        i.setImageResource(icon);
        i.setImageTintList(ink);
        i.setDuplicateParentStateEnabled(true);
        t.addView(i, new LinearLayout.LayoutParams(m.px(18), m.px(18)));
        TextView tv = label(ctx, m, title, 12, ink, R.font.inter_semibold);
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        tl.topMargin = m.px(6);
        t.addView(tv, tl);
        if (detail != null && !detail.isEmpty()) {
            TextView d = label(ctx, m, detail, 10, ink, R.font.inter_regular);
            d.setAlpha(0.75f);
            t.addView(d);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
        if (first) lp.rightMargin = m.px(10);
        row.addView(t, lp);
        return t;
    }

    private void wideRow(Context ctx, HomeMetrics m, int icon, String title, View.OnClickListener click) {
        LinearLayout r = new LinearLayout(ctx);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(m.px(12), 0, m.px(12), 0);
        r.setFocusable(true);
        r.setClickable(true);
        r.setBackground(new VibrantFill(m.px(14), FILL, FILL_FOCUSED));
        r.setOnClickListener(v -> {
            if (!morph.isClosing()) click.onClick(v);
        });
        ColorStateList ink = ctx.getColorStateList(R.color.glass_ink);
        ImageView i = new ImageView(ctx);
        i.setImageResource(icon);
        i.setImageTintList(ink);
        i.setDuplicateParentStateEnabled(true);
        LinearLayout.LayoutParams il = new LinearLayout.LayoutParams(m.px(16), m.px(16));
        il.rightMargin = m.px(10);
        r.addView(i, il);
        r.addView(label(ctx, m, title, 12, ink, R.font.inter_medium));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.px(36));
        lp.topMargin = m.px(6);
        panel.addView(r, lp);
    }

    private static TextView label(Context ctx, HomeMetrics m, String text, int sizeDp, ColorStateList ink, int font) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, m.px(sizeDp));
        tv.setTextColor(ink);
        tv.setTypeface(ctx.getResources().getFont(font));
        tv.setSingleLine(true);
        tv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        tv.setIncludeFontPadding(false);
        tv.setDuplicateParentStateEnabled(true);
        return tv;
    }
}

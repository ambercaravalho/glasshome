package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.graphics.drawable.GradientDrawable;
import android.media.session.PlaybackState;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * tvOS's Now Playing: a glass panel that drops from the status pill's Now Playing segment, with the song (its cover,
 * title and artist; OK opens the app), how far through it is, and previous, play/pause and next. It follows the
 * song while open and closes with Back or Home.
 */
final class NowPlayingPanel {
    /** The cover's side, in reference dp. */
    static final int ART = 40;
    private static final int WIDTH = 250, BUTTON = 36, BUTTON_ICON = 16;
    private static final float DIMMED = 0.35f;
    private static final int TRACK = 0x33FFFFFF, TRACK_FILL = 0xE6FFFFFF;

    private final FocusTrap overlay;
    private final View scrim;
    private final LinearLayout panel;
    private final View anchor;
    private final Runnable previousBack;
    private final GlassMorph morph;
    private final NowPlaying nowPlaying;
    private ImageView cover, playPauseIcon;
    private TextView title, artist, elapsed, remaining;
    private View fill, previous, playPause, next;
    private final Runnable tick = this::tick;

    private NowPlayingPanel(FocusTrap overlay, View scrim, LinearLayout panel, View anchor, GlassMorph morph,
                            NowPlaying nowPlaying) {
        this.overlay = overlay;
        this.scrim = scrim;
        this.panel = panel;
        this.anchor = anchor;
        this.morph = morph;
        this.nowPlaying = nowPlaying;
        this.previousBack = overlay.getOnBack();
    }

    /** {@code openApp} runs when OK is pressed on the song, once the panel is closing. */
    static NowPlayingPanel show(FocusTrap overlay, View anchor, HomeMetrics m, NowPlaying nowPlaying, Runnable openApp) {
        Context ctx = overlay.getContext();
        View scrim = new View(ctx);
        scrim.setBackgroundColor(HomeStyle.OVERLAY_SCRIM);
        scrim.setAlpha(0f);
        overlay.addView(scrim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));

        LinearLayout panel = new LinearLayout(ctx);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = m.px(10);
        panel.setPadding(pad, pad, pad, pad);
        LiquidGlassDrawable glass = new LiquidGlassDrawable(panel, m.px(24));
        glass.painter.setLarge(true);
        glass.painter.setSource(GlassBackdrop.OVERLAY);
        panel.setBackground(glass);
        panel.setElevation(m.px(16));
        panel.post(glass::adaptShadow);
        GlassMorph morph = new GlassMorph(panel, glass, anchor, m.px(24)).setListener(scrim::setAlpha);
        NowPlayingPanel p = new NowPlayingPanel(overlay, scrim, panel, anchor, morph, nowPlaying);

        View song = p.song(ctx, m);
        song.setOnClickListener(v -> {
            if (morph.isClosing()) return;
            p.dismiss(false);
            openApp.run();
        });
        p.progress(ctx, m);
        p.buttons(ctx, m);
        p.refresh();

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(m.px(WIDTH), ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        lp.topMargin = m.pillTop;
        lp.rightMargin = m.pillRight;
        overlay.addView(panel, lp);
        overlay.setVisibility(View.VISIBLE);
        morph.open();
        song.requestFocus();
        overlay.setOnBack(() -> p.dismiss(true));
        return p;
    }

    boolean isOpen() {
        return panel.getParent() != null && !morph.isClosing();
    }

    /** Closes the panel; focus goes back to the pill's segment when {@code restoreFocus}. */
    void dismiss(boolean restoreFocus) {
        panel.removeCallbacks(tick);
        if (panel.getParent() == null || morph.isClosing()) return;
        overlay.setOnBack(previousBack);
        if (restoreFocus && anchor.isAttachedToWindow() && anchor.getVisibility() == View.VISIBLE) anchor.requestFocus();
        morph.close(() -> {
            overlay.removeView(panel);
            overlay.removeView(scrim);
            if (overlay.getChildCount() == 0) overlay.setVisibility(View.GONE);
        });
    }

    /** Shows the song as it is now: its names, cover, state and the controls the app offers. */
    void refresh() {
        NowPlaying.Track t = nowPlaying.track();
        if (t == null) return;
        title.setText(t.title);
        artist.setText(t.artist != null ? t.artist : t.album != null ? t.album : "");
        artist.setVisibility(t.artist != null || t.album != null ? View.VISIBLE : View.GONE);
        Bitmap art = nowPlaying.art();
        if (art != null) {
            cover.setImageBitmap(art);
            cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
            cover.setImageTintList(null);
        } else {
            cover.setImageResource(R.drawable.ic_music);
            cover.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            cover.setImageTintList(cover.getContext().getColorStateList(R.color.glass_ink));
        }
        boolean playing = t.playing();
        playPauseIcon.setImageResource(playing ? R.drawable.ic_pause : R.drawable.ic_play);
        playPause.setContentDescription(playPause.getContext().getString(playing ? R.string.np_pause : R.string.np_play));
        playPause.setAlpha(t.canPlayPause() ? 1f : DIMMED);
        previous.setAlpha(t.can(PlaybackState.ACTION_SKIP_TO_PREVIOUS) ? 1f : DIMMED);
        next.setAlpha(t.can(PlaybackState.ACTION_SKIP_TO_NEXT) ? 1f : DIMMED);
        tick();
    }

    /** The time and the bar, once a second while playing. */
    private void tick() {
        panel.removeCallbacks(tick);
        NowPlaying.Track t = nowPlaying.track();
        if (t == null || panel.getParent() == null) return;
        long pos = NowPlaying.position(t, SystemClock.elapsedRealtime());
        boolean known = t.durationMs > 0;
        elapsed.setText(known || pos > 0 ? NowPlaying.elapsed(pos) : "");
        remaining.setText(NowPlaying.remaining(pos, t.durationMs));
        fill.setScaleX(NowPlaying.progress(pos, t.durationMs));
        if (t.state == PlaybackState.STATE_PLAYING) panel.postDelayed(tick, 1000);
    }

    /** The song: cover, title and artist on a fill that lights up when focused. */
    private View song(Context ctx, HomeMetrics m) {
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        int pad = m.px(8);
        card.setPadding(pad, pad, m.px(12), pad);
        card.setFocusable(true);
        card.setClickable(true);
        card.setBackground(new VibrantFill(m.px(14), HomeStyle.FILL, HomeStyle.FILL_FOCUSED));

        cover = new ImageView(ctx);
        cover.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        cover.setDuplicateParentStateEnabled(true);
        GradientDrawable well = new GradientDrawable();
        well.setColor(HomeStyle.FILL);
        well.setCornerRadius(m.px(6));
        cover.setBackground(well);
        float radius = m.px(6);
        cover.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline o) {
                o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), radius);
            }
        });
        cover.setClipToOutline(true);
        card.addView(cover, new LinearLayout.LayoutParams(m.px(ART), m.px(ART)));

        LinearLayout names = new LinearLayout(ctx);
        names.setOrientation(LinearLayout.VERTICAL);
        names.setDuplicateParentStateEnabled(true);
        title = HomeText.line(ctx, HomeText.Role.HEADING, m);
        title.setDuplicateParentStateEnabled(true);
        names.addView(title);
        artist = HomeText.line(ctx, HomeText.Role.DETAIL, m);
        artist.setAlpha(HomeStyle.INK_SECONDARY_ALPHA);
        artist.setDuplicateParentStateEnabled(true);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        al.topMargin = m.px(2);
        names.addView(artist, al);
        LinearLayout.LayoutParams nl = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        nl.leftMargin = m.px(10);
        card.addView(names, nl);

        panel.addView(card, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return card;
    }

    /** The bar, which fills by its scale alone, and the time gone and left under it. */
    private void progress(Context ctx, HomeMetrics m) {
        FrameLayout bar = new FrameLayout(ctx);
        GradientDrawable track = new GradientDrawable();
        track.setColor(TRACK);
        track.setCornerRadius(m.px(2));
        bar.setBackground(track);
        bar.setClipToOutline(true);
        fill = new View(ctx);
        GradientDrawable f = new GradientDrawable();
        f.setColor(TRACK_FILL);
        fill.setBackground(f);
        fill.setPivotX(0f);
        fill.setScaleX(0f);
        bar.addView(fill, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.px(4));
        bl.topMargin = m.px(12);
        bl.leftMargin = m.px(4);
        bl.rightMargin = m.px(4);
        panel.addView(bar, bl);

        LinearLayout times = new LinearLayout(ctx);
        times.setOrientation(LinearLayout.HORIZONTAL);
        elapsed = HomeText.line(ctx, HomeText.Role.DETAIL, m);
        elapsed.setAlpha(HomeStyle.INK_SECONDARY_ALPHA);
        times.addView(elapsed, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        remaining = HomeText.line(ctx, HomeText.Role.DETAIL, m);
        remaining.setAlpha(HomeStyle.INK_SECONDARY_ALPHA);
        remaining.setGravity(Gravity.END);
        times.addView(remaining, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        tl.topMargin = m.px(4);
        tl.leftMargin = m.px(4);
        tl.rightMargin = m.px(4);
        panel.addView(times, tl);
    }

    /** Previous, play/pause and next, each a round fill that lights up when focused. */
    private void buttons(Context ctx, HomeMetrics m) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        previous = button(ctx, m, row, R.drawable.ic_previous, R.string.np_previous, false, () -> {
            NowPlaying.Track t = nowPlaying.track();
            if (t != null && t.can(PlaybackState.ACTION_SKIP_TO_PREVIOUS)) nowPlaying.previous();
        });
        playPause = button(ctx, m, row, R.drawable.ic_play, R.string.np_play, true, () -> {
            NowPlaying.Track t = nowPlaying.track();
            if (t != null && t.canPlayPause()) nowPlaying.playPause();
        });
        playPauseIcon = (ImageView) ((ViewGroup) playPause).getChildAt(0);
        next = button(ctx, m, row, R.drawable.ic_next, R.string.np_next, true, () -> {
            NowPlaying.Track t = nowPlaying.track();
            if (t != null && t.can(PlaybackState.ACTION_SKIP_TO_NEXT)) nowPlaying.next();
        });
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        rl.topMargin = m.px(6);
        panel.addView(row, rl);
    }

    private View button(Context ctx, HomeMetrics m, LinearLayout row, int icon, int label, boolean gapBefore,
                        Runnable press) {
        FrameLayout b = new FrameLayout(ctx);
        b.setFocusable(true);
        b.setClickable(true);
        b.setContentDescription(ctx.getString(label));
        b.setBackground(new VibrantFill(m.px(BUTTON) / 2f, 0, HomeStyle.FILL_FOCUSED));
        b.setOnClickListener(v -> {
            if (!morph.isClosing()) press.run();
        });
        b.addView(GlassRow.icon(ctx, icon), new FrameLayout.LayoutParams(m.px(BUTTON_ICON), m.px(BUTTON_ICON),
                Gravity.CENTER));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(m.px(BUTTON), m.px(BUTTON));
        if (gapBefore) lp.leftMargin = m.px(18);
        row.addView(b, lp);
        return b;
    }
}

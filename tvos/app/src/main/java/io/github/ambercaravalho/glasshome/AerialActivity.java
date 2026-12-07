package io.github.ambercaravalho.glasshome;

import android.app.Activity;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The screensaver, after tvOS's Aerials: photos from the chosen {@link PhotoSource} one after another with a slow
 * Ken Burns drift and a long cross-fade, the title and credit in the lower left as each one arrives, and the time.
 * It plays what is already downloaded at once, fetches a new list while it shows when the old one is stale, and
 * downloads a couple of photos ahead. Nothing runs once it closes. Any button closes it.
 */
public class AerialActivity extends Activity {
    private static final long SLIDE_MS = 30_000;
    private static final long FADE_MS = 2_500;
    private static final long CAPTION_MS = 7_000;
    private static final long LOADING_MS = 1_500, ERROR_MS = 5_000;
    /** Photos downloaded ahead of the one on screen. */
    private static final int AHEAD = 2;
    private static final LinearInterpolator LINEAR = new LinearInterpolator();

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService decoder = Executors.newSingleThreadExecutor();
    /** Fetching, downloading and the cache's bookkeeping, one after another; only this thread touches the cache. */
    private final ExecutorService net = Executors.newSingleThreadExecutor();
    private ImageView[] layers;
    private TextView caption, credit, status;
    private View captionBox;
    private int front;
    private int screenW, screenH, width;
    private boolean sawDown;
    private Http http;
    private PhotoCache cache;
    private PhotoSource source;
    private String key;

    // The play list, on the main thread.
    private final List<PhotoCache.Item> queue = new ArrayList<>();
    private final Map<PhotoCache.Item, File> files = new HashMap<>();
    private final Set<PhotoCache.Item> loading = new HashSet<>();
    private int index = -1;
    /** The list is complete: nothing more is coming from the source. */
    private boolean listed;
    /** The next photo is still downloading; it is shown as soon as it arrives. */
    private boolean waiting;
    private boolean showing, decoding;
    private String failure;
    private final Runnable next = this::advance;
    private final Runnable hideCaption = () -> captionBox.setAlpha(0f);
    private final Runnable showLoading = () -> {
        if (!showing && failure == null) setStatus(getString(R.string.ss_loading, source != null ? source.label() : ""));
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        Performance.apply(this, Config.load(this));
        Motion.fadeWhenOpened(this, false);
        setContentView(R.layout.activity_aerial);
        layers = new ImageView[] {findViewById(R.id.aerial_a), findViewById(R.id.aerial_b)};
        caption = findViewById(R.id.caption);
        credit = findViewById(R.id.credit);
        captionBox = findViewById(R.id.caption_box);
        status = findViewById(R.id.aerial_status);
        HomeMetrics m = new HomeMetrics(getResources());
        place(m);
        screenW = m.screenW;
        screenH = m.screenH;
        width = requestWidth();
        http = new Http(this);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        main.postDelayed(showLoading, LOADING_MS);
        net.execute(this::prepare);
    }

    /** The time where Home's status pill is, the caption where Home's title starts, all in Home's type. */
    private void place(HomeMetrics m) {
        TextView clock = HomeText.style((TextView) findViewById(R.id.aerial_clock), HomeText.Role.CLOCK, m);
        HomeText.shadow(clock, HomeText.Shadow.STRONG, m);
        FrameLayout.LayoutParams cl = (FrameLayout.LayoutParams) clock.getLayoutParams();
        cl.topMargin = m.pillTop;
        cl.rightMargin = m.pillRight;
        clock.setLayoutParams(cl);

        HomeText.style(caption, HomeText.Role.CAPTION, m);
        HomeText.style(credit, HomeText.Role.SMALL, m);
        credit.setTextColor(HomeStyle.TEXT_SECONDARY);
        HomeText.shadow(credit, HomeText.Shadow.STRONG, m);
        LinearLayout.LayoutParams crl = (LinearLayout.LayoutParams) credit.getLayoutParams();
        crl.topMargin = m.px(5);
        credit.setLayoutParams(crl);
        HomeText.style(status, HomeText.Role.BODY, m);
        for (TextView t : new TextView[] {caption, credit, status}) t.setMaxWidth(m.px(560));
        for (View v : new View[] {captionBox, status}) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) v.getLayoutParams();
            lp.leftMargin = m.titleX;
            lp.bottomMargin = m.px(40);
            v.setLayoutParams(lp);
        }
    }

    /**
     * The panel's own width, so a 4K TV gets 4K photos even when the UI is drawn at 1080p. Without Screensaver
     * Motion nothing zooms in, so a 1920 photo is enough and lighter to download and decode.
     */
    @SuppressWarnings("deprecation")
    private int requestWidth() {
        if (!Performance.screensaverMotion) return Photo.MIN_WIDTH;
        int w = screenW;
        Display d = getWindowManager().getDefaultDisplay();
        if (d != null) w = Math.max(w, Math.max(d.getMode().getPhysicalWidth(), d.getMode().getPhysicalHeight()));
        return Math.max(Photo.MIN_WIDTH, Math.min(3840, w));
    }

    @Override
    protected void onPause() {
        super.onPause();
        main.removeCallbacks(next);
        // noHistory: leaving the screensaver ends it.
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        main.removeCallbacksAndMessages(null);
        decoder.shutdownNow();
        net.shutdownNow();
        for (ImageView v : layers) {
            v.animate().cancel();
            v.setImageDrawable(null);
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        // Closes on the release of a press that began here, not on the release of the button that opened it.
        if (event.getAction() == KeyEvent.ACTION_DOWN) sawDown = true;
        else if (event.getAction() == KeyEvent.ACTION_UP && sawDown) finish();
        return true;
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent ev) {
        finish();
        return true;
    }

    // ---- the list (net thread) --------------------------------------------------------------------

    /**
     * Plays the downloaded photos, fetches a new list when the old one is stale, then queues what is left to
     * download. When the source or categories changed, the old photos only play if the new list can't be had.
     */
    private void prepare() {
        Config cfg = Config.load(this);
        PhotoSource src = PhotoSources.of(cfg);
        List<PhotoCategory> cats = PhotoSources.chosen(cfg.screensaverCategories, src);
        List<String> ids = new ArrayList<>();
        for (PhotoCategory c : cats) ids.add(PhotoSources.settingId(src, c));
        String k = src.needsKey() ? PhotoSources.key(this, src) : null;
        PhotoCache c = PhotoCache.open(this);
        cache = c;
        boolean changed = !src.id().equals(c.source) || !ids.equals(c.categories);
        Map<PhotoCache.Item, File> ready = readyFiles(c, c.downloaded());
        post(() -> {
            source = src;
            key = k;
            if (!changed) enqueue(ready);
        });

        long now = System.currentTimeMillis();
        String error = null;
        boolean refreshed = false;
        if (c.stale(src.id(), ids, now)) {
            if (src.needsKey() && k == null) {
                error = getString(R.string.ss_needs_key, src.label());
            } else {
                try {
                    List<Photo> fresh = src.fetch(http, cats, width, k);
                    if (fresh.isEmpty()) {
                        error = getString(R.string.ss_nothing, src.label());
                    } else {
                        c.refresh(src.id(), ids, fresh, now);
                        refreshed = true;
                    }
                } catch (IOException e) {
                    error = getString(src.needsKey() ? R.string.ss_key_failed : R.string.ss_failed, src.label());
                }
            }
        }
        Map<PhotoCache.Item, File> rest = changed && !refreshed ? readyFiles(c, c.downloaded()) : new HashMap<>();
        List<PhotoCache.Item> pending = c.pending();
        String err = error;
        post(() -> {
            enqueue(rest);
            for (PhotoCache.Item i : pending) if (!queue.contains(i)) queue.add(i);
            listed = true;
            if (queue.isEmpty()) {
                fail(err != null ? err : getString(R.string.ss_nothing, src.label()));
            } else {
                if (err != null && !showing) failure = err;
                prefetch();
                if (!showing) advance();
            }
        });
    }

    private static Map<PhotoCache.Item, File> readyFiles(PhotoCache c, List<PhotoCache.Item> items) {
        Collections.shuffle(items);
        Map<PhotoCache.Item, File> out = new LinkedHashMap<>();
        for (PhotoCache.Item i : items) out.put(i, c.file(i));
        return out;
    }

    private void post(Runnable r) {
        main.post(() -> {
            if (!isFinishing() && !isDestroyed()) r.run();
        });
    }

    // ---- playing (main thread) --------------------------------------------------------------------

    private void enqueue(Map<PhotoCache.Item, File> ready) {
        for (Map.Entry<PhotoCache.Item, File> e : ready.entrySet()) {
            if (queue.contains(e.getKey())) continue;
            queue.add(e.getKey());
            files.put(e.getKey(), e.getValue());
        }
        if (!showing && !queue.isEmpty()) advance();
    }

    /** Starts downloading the next few photos that aren't on disk yet. */
    private void prefetch() {
        int scheduled = loading.size();
        for (int step = 1; step <= queue.size() && scheduled < AHEAD; step++) {
            PhotoCache.Item item = queue.get((index + step) % queue.size());
            if (files.containsKey(item) || loading.contains(item)) continue;
            loading.add(item);
            scheduled++;
            net.execute(() -> download(item));
        }
    }

    /** Net thread. */
    private void download(PhotoCache.Item item) {
        try {
            cache.download(item, http);
            File f = cache.file(item);
            post(() -> {
                loading.remove(item);
                files.put(item, f);
                if (waiting || !showing) advance();
                else prefetch();
            });
        } catch (IOException e) {
            cache.remove(item);
            post(() -> {
                loading.remove(item);
                drop(item);
                if (waiting || !showing) advance();
                else prefetch();
            });
        }
    }

    private void drop(PhotoCache.Item item) {
        int at = queue.indexOf(item);
        if (at < 0) return;
        queue.remove(at);
        files.remove(item);
        if (at <= index) index--;
    }

    private void advance() {
        if (decoding) return;
        main.removeCallbacks(next);
        if (queue.isEmpty()) {
            if (listed && loading.isEmpty() && !showing) fail(failure != null ? failure : getString(R.string.ss_failed, source.label()));
            return;
        }
        int n = index + 1;
        if (n >= queue.size()) {
            if (!listed) {
                waiting = true;
                return;
            }
            n = 0;
        }
        PhotoCache.Item item = queue.get(n);
        File f = files.get(item);
        if (f == null) {
            waiting = true;
            prefetch();
            return;
        }
        waiting = false;
        index = n;
        decoding = true;
        decoder.execute(() -> {
            Bitmap b = Bitmaps.decodeSampled(() -> new FileInputStream(f), screenW, screenH);
            post(() -> {
                decoding = false;
                if (b == null) {
                    drop(item);
                    net.execute(() -> cache.remove(item));
                    advance();
                    return;
                }
                show(b, item.photo);
                shown(item);
                prefetch();
                main.postDelayed(next, SLIDE_MS);
            });
        });
    }

    /** Records that {@code item} was on screen, and tells its source the first time. */
    private void shown(PhotoCache.Item item) {
        PhotoSource src = source;
        String k = key;
        net.execute(() -> {
            boolean first = item.shownAt == 0;
            cache.markShown(item, System.currentTimeMillis());
            if (!first) return;
            try {
                src.shown(http, item.photo, k);
            } catch (IOException ignored) {
                // Reporting a view is best effort; the photo is on screen either way.
            }
        });
    }

    private void fail(String message) {
        if (showing || isFinishing()) return;
        failure = message;
        main.removeCallbacks(showLoading);
        setStatus(message);
        main.postDelayed(this::finish, ERROR_MS);
    }

    private void setStatus(String text) {
        if (text != null) status.setText(text);
        Motion.fade(status, text == null ? 0f : 1f, 400);
    }

    private void show(Bitmap b, Photo photo) {
        if (!showing) {
            showing = true;
            main.removeCallbacks(showLoading);
            setStatus(null);
        }
        ImageView out = layers[front];
        front = 1 - front;
        ImageView in = layers[front];
        in.animate().cancel();
        in.setImageBitmap(b);
        in.bringToFront();
        captionBox.bringToFront();
        findViewById(R.id.aerial_clock).bringToFront();
        // Ken Burns: from a slight zoom on one side drifting to the other, alternating direction. Without motion
        // the photos crossfade still, and without animations they cut.
        boolean animate = Motion.on(), pan = animate && Performance.screensaverMotion;
        boolean left = front == 0;
        float shift = pan ? screenW * 0.03f : 0f;
        in.setScaleX(pan ? 1.08f : 1f);
        in.setScaleY(pan ? 1.08f : 1f);
        in.setTranslationX(left ? -shift : shift);
        if (animate) {
            in.setAlpha(0f);
            in.animate().alpha(1f).setDuration(FADE_MS).setStartDelay(0).setInterpolator(LINEAR).start();
            if (pan) {
                in.animate().scaleX(1.16f).scaleY(1.16f).translationX(left ? shift : -shift)
                        .setDuration(SLIDE_MS + FADE_MS).setInterpolator(LINEAR).start();
            }
            out.animate().alpha(0f).setDuration(FADE_MS).setStartDelay(0).withEndAction(() -> {
                if (out != layers[front]) out.setImageDrawable(null);
            }).start();
        } else {
            in.setAlpha(1f);
            out.animate().cancel();
            out.setAlpha(0f);
            out.setImageDrawable(null);
        }

        boolean titled = !photo.title.isEmpty(), credited = !photo.credit.isEmpty();
        caption.setText(titled ? photo.title : photo.credit);
        credit.setText(titled ? photo.credit : "");
        credit.setVisibility(titled && credited ? View.VISIBLE : View.GONE);
        captionBox.animate().cancel();
        main.removeCallbacks(hideCaption);
        captionBox.setAlpha(0f);
        if (!titled && !credited) return;
        if (animate) {
            captionBox.animate().alpha(1f).setStartDelay(FADE_MS / 2).setDuration(900).withLayer()
                    .withEndAction(() -> captionBox.animate().alpha(0f).setStartDelay(CAPTION_MS).setDuration(1200)
                            .withLayer().start())
                    .start();
        } else {
            captionBox.setAlpha(1f);
            main.postDelayed(hideCaption, CAPTION_MS);
        }
    }
}

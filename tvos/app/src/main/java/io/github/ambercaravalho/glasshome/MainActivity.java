package io.github.ambercaravalho.glasshome;

import android.app.Activity;
import android.app.ActivityOptions;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.drawable.AnimatedVectorDrawable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.DefaultItemAnimator;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Home: the Top Shelf, the app grid on its glass platter, and the status pill with the time, Inputs and Now Playing. */
public class MainActivity extends Activity implements ControlCenter.Host {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    /** The software update check, apart from {@link #worker} so a slow network never holds up Home. */
    private final ExecutorService updates = Executors.newSingleThreadExecutor();
    private final Runnable updateCheck = this::checkForUpdate;
    private boolean updateAvailable;
    private HomeMetrics m;
    private Config cfg;
    private RecyclerView grid;
    private TextView title, hint;
    private View titleBox;
    private ImageView lowerBackdrop;
    /** The Top Shelf's two cross-fading picture layers. */
    private ViewGroup shelfLayers;
    private ScrollEdge scrollEdge;
    private View topBar, inputsPill, nowPlayingPill, timePill;
    private FocusTrap overlay;
    private NowPlaying nowPlaying;
    private ImageView nowPlayingIcon;
    private boolean nowPlayingMoving;
    /** The open Now Playing panel, or null. */
    private NowPlayingPanel nowPlayingPanel;
    private TopShelf shelf;
    private ShelfRow shelfRow;
    private ShelfLoader shelfLoader;
    /** The top-row app the Top Shelf is showing, or loading content for. */
    private Apps.App shelfApp;
    private HomeSnapshot snapshot;
    private final Runnable homeCapture = this::captureHome;
    private final Runnable pillInk = this::inkPills;
    private final AppsAdapter adapter = new AppsAdapter();
    private final List<Apps.App> apps = new ArrayList<>();
    private int row;
    private String focusedKey;
    private int loadGeneration;
    private final Runnable backdropSync = this::syncLowerBackdrop;
    private static final int FOCUS_FIRST = 1, FOCUS_LAST = 2;
    private int pendingFocus;
    private boolean resumed;
    /** Edit Home Screen: OK opens an app's menu instead of the app. */
    private boolean editing;
    /** The position of the app being moved, or -1. */
    private int moving = -1;
    /** Home Settings was opened, so the settings are read again when Home comes back. */
    private boolean settingsOpened;
    /** The app opened from Home, until Home comes back: its Top Shelf has likely changed meanwhile. */
    private String opened;
    /** Focus is in the Top Shelf's row, which is open. */
    private boolean shelfOpen;
    /** Whether this Home has asked if the first-run setup is due, and since when it waits for the backdrop. */
    private boolean setupAsked;
    private long setupSince;
    private final Runnable setupWhenReady = this::openSetupWhenReady;
    /** How long the setup waits for the Top Shelf's picture, which its blurred backdrop is made from. */
    private static final long SETUP_WAIT_MS = 3_000;

    private final BroadcastReceiver packages = new BroadcastReceiver() {
        @Override
        public void onReceive(Context c, Intent i) {
            reloadApps();
        }
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_main);
        m = new HomeMetrics(getResources());
        cfg = Config.load(this);
        Performance.apply(this, cfg);
        LiquidGlassDrawable.Painter.frosted = highTextContrast();

        grid = findViewById(R.id.grid);
        title = findViewById(R.id.title);
        titleBox = findViewById(R.id.title_box);
        hint = findViewById(R.id.hint);
        lowerBackdrop = findViewById(R.id.lower_backdrop);
        shelfLayers = findViewById(R.id.shelf);
        topBar = findViewById(R.id.top_bar);
        inputsPill = findViewById(R.id.inputs_pill);
        nowPlayingPill = findViewById(R.id.now_playing_pill);
        nowPlayingIcon = findViewById(R.id.now_playing_icon);
        timePill = findViewById(R.id.time_pill);
        overlay = findViewById(R.id.overlay);
        scrollEdge = findViewById(R.id.scroll_edge);
        snapshot = new HomeSnapshot(findViewById(R.id.root), worker, main);
        overlay.setOnClosed(() -> {
            snapshot.clear(GlassBackdrop.OVERLAY);
            scheduleHomeCapture(300);
        });

        placeChrome();
        nowPlaying = new NowPlaying(this, main, worker, m.px(NowPlayingPanel.ART), this::nowPlayingChanged);
        setUpGrid();
        shelf = new TopShelf(this, findViewById(R.id.shelf_a), findViewById(R.id.shelf_b), title, m.screenW, m.screenH,
                HomeText.size(HomeText.Role.DISPLAY, m), m.px(32));
        shelfLoader = new ShelfLoader(this, main, this::shelfTargets);
        shelfRow = new ShelfRow(findViewById(R.id.shelf_row), m, shelfHost);
        placeShelfRow();
        GlassBackdrop.addListener(backdropSync);

        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) registerReceiver(packages, f, RECEIVER_NOT_EXPORTED);
        else registerReceiver(packages, f);
        reloadApps();
    }

    /** Android's high-contrast text, its nearest to Increase Contrast: the glass turns frosted and more opaque. */
    private boolean highTextContrast() {
        try {
            return Settings.Secure.getInt(getContentResolver(), "high_text_contrast_enabled", 0) == 1;
        } catch (RuntimeException e) {
            return false;
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        unregisterReceiver(packages);
        GlassBackdrop.removeListener(backdropSync);
        main.removeCallbacks(homeCapture);
        main.removeCallbacks(pillInk);
        main.removeCallbacks(setupWhenReady);
        shelf.release();
        shelfLoader.release();
        shelfRow.release();
        worker.shutdownNow();
        updates.shutdownNow();
    }

    @Override
    protected void onResume() {
        super.onResume();
        resumed = true;
        if (settingsOpened) {
            settingsOpened = false;
            applyConfig();
        }
        String back = opened;
        opened = null;
        if (back != null) cameBackFrom(back);
        nowPlaying.start();
        shelfLoader.start();
        armIdle();
        scheduleUpdateCheck();
        askForSetup();
    }

    /** On a new glasshome, once Home is up: the first-run setup. */
    private void askForSetup() {
        if (setupAsked) return;
        setupAsked = true;
        worker.execute(() -> {
            if (!Setup.due(this)) return;
            main.post(() -> {
                setupSince = SystemClock.uptimeMillis();
                openSetupWhenReady();
            });
        });
    }

    /** Opens the setup once Home has its picture, or after a few seconds without one; while Home is in front. */
    private void openSetupWhenReady() {
        if (isDestroyed()) return;
        if (!resumed) {
            setupAsked = false;
            return;
        }
        boolean drawn = GlassBackdrop.get(GlassBackdrop.WALLPAPER) != null;
        if (!drawn && SystemClock.uptimeMillis() - setupSince < SETUP_WAIT_MS) {
            main.postDelayed(setupWhenReady, 100);
            return;
        }
        startHomeSettings(new Intent(this, SettingsActivity.class).putExtra(SettingsActivity.EXTRA_SETUP, true));
    }

    /**
     * Reads the settings again and puts every one of them into effect, for Home Settings' changes. Read on the
     * settings' own writer thread, so a change still being saved is in what it reads.
     */
    private void applyConfig() {
        HomeSettings.IO.execute(() -> {
            Config c = Config.load(this);
            main.post(() -> {
                if (!isDestroyed()) applyConfig(c);
            });
        });
    }

    private void applyConfig(Config c) {
        cfg = c;
        boolean glassWas = Performance.glass;
        Performance.apply(this, cfg);
        if (glassWas != Performance.glass) {
            if (!Performance.glass) {
                snapshot.clear(GlassBackdrop.HOME);
                adaptPills();
            }
            grid.invalidate();
            topBar.getBackground().invalidateSelf();
        }
        boolean onInputs = inputsPill.isFocused();
        inputsPill.setVisibility(cfg.inputsPill ? View.VISIBLE : View.GONE);
        if (onInputs && !cfg.inputsPill) timePill.requestFocus();
        lowerBackdrop.setColorFilter(Color.argb(gridDim(), 0, 0, 0), PorterDuff.Mode.SRC_ATOP);
        syncLowerBackdrop();
        shelfLoader.clear();
        clearShelfRow();
        shelfApp = null;
        int pos = indexOf(focusedKey);
        if (pos >= 0 && pos < HomeMetrics.COLUMNS) showShelf(apps.get(pos));
        reloadApps();
        armIdle();
        scheduleUpdateCheck();
    }

    @Override
    public void openHomeSettings() {
        openHomeSettings(null);
    }

    /** Opens Home Settings, on {@code pkg}'s page when it is not null. */
    void openHomeSettings(String pkg) {
        Intent i = new Intent(this, SettingsActivity.class);
        if (pkg != null) i.putExtra(SettingsActivity.EXTRA_APP, pkg);
        startHomeSettings(i);
    }

    private void startHomeSettings(Intent i) {
        try {
            startActivity(i);
            Motion.fade(this);
            settingsOpened = true;
        } catch (RuntimeException e) {
            toast(R.string.not_available);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        resumed = false;
        main.removeCallbacks(idle);
        main.removeCallbacks(updateCheck);
        shelfLoader.stop();
        nowPlaying.stop();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // Home pressed on Home goes back to the first app, as tvOS does; coming back from an app or an input
        // lands on the app that was focused.
        if (overlay.isOpen()) closeOverlay();
        if (moving >= 0) endMove();
        setEditing(false);
        pendingFocus = resumed ? FOCUS_FIRST : FOCUS_LAST;
        if (hasWindowFocus()) applyPendingFocus();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyPendingFocus();
    }

    private void applyPendingFocus() {
        int p = pendingFocus;
        pendingFocus = 0;
        if (p == FOCUS_FIRST) focusPosition(0, row != 0);
        else if (p == FOCUS_LAST) focusPosition(Math.max(0, indexOf(focusedKey)));
    }

    @Override
    public void onBackPressed() {
        if (overlay.isOpen()) {
            closeOverlay();
        } else if (moving >= 0) {
            endMove();
        } else if (editing) {
            setEditing(false);
        } else if (shelfRow.hasFocus()) {
            restoreGridFocus();
        } else if (row != 0) {
            focusPosition(0, true);
        } else if (cfg.backOpensScreensaver) {
            startScreensaver();
        }
    }

    private void closeOverlay() {
        Runnable back = overlay.getOnBack();
        if (back != null) back.run();
        overlay.removeAllViews();
        overlay.setVisibility(View.GONE);
        overlay.setOnBack(null);
    }

    // ---- layout ---------------------------------------------------------------------------------

    private void placeChrome() {
        FrameLayout.LayoutParams tl = (FrameLayout.LayoutParams) titleBox.getLayoutParams();
        tl.leftMargin = m.titleX;
        tl.topMargin = m.titleY;
        titleBox.setLayoutParams(tl);
        HomeText.style(title, HomeText.Role.DISPLAY, m);
        title.setMaxWidth(Math.round(m.screenW * 0.62f));
        title.setEllipsize(TextUtils.TruncateAt.END);

        FrameLayout.LayoutParams bl = (FrameLayout.LayoutParams) topBar.getLayoutParams();
        bl.topMargin = m.pillTop;
        bl.rightMargin = m.pillRight;
        bl.height = m.pillH;
        topBar.setLayoutParams(bl);
        inputsPill.setPadding(m.px(9), 0, m.px(11), 0);
        nowPlayingPill.setPadding(m.px(9), 0, m.px(9), 0);
        timePill.setPadding(m.px(11), 0, m.px(4), 0);
        place(findViewById(R.id.inputs_icon), m.px(13), m.px(13), 0);
        FrameLayout.LayoutParams nl = (FrameLayout.LayoutParams) nowPlayingIcon.getLayoutParams();
        nl.width = m.px(14);
        nl.height = m.px(14);
        nowPlayingIcon.setLayoutParams(nl);
        place(HomeText.style((TextView) findViewById(R.id.inputs_label), HomeText.Role.SMALL, m),
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, m.px(5));
        HomeText.style((TextView) findViewById(R.id.clock), HomeText.Role.SMALL, m);
        place(findViewById(R.id.avatar), m.px(20), m.px(20), m.px(7));
        place(findViewById(R.id.avatar_icon), m.px(12), m.px(12), 0);
        // One glass capsule for the status area, as tvOS has; the time and Inputs are segments of it that light up
        // when focused, not glass of their own.
        LiquidGlassDrawable glass = new LiquidGlassDrawable(topBar, LiquidGlassDrawable.PILL);
        glass.painter.setSource(GlassBackdrop.HOME);
        topBar.setBackground(glass);
        topBar.setElevation(m.px(3));
        // Siblings draw in Z order, so the overlay has to sit above the bar's elevation to cover the pills.
        overlay.setTranslationZ(m.px(8));
        for (View pill : new View[] {inputsPill, nowPlayingPill, timePill}) {
            pill.setBackground(new VibrantFill(m.pillH / 2f, 0, HomeStyle.FILL_FOCUSED));
        }
        inputsPill.setVisibility(cfg.inputsPill ? View.VISIBLE : View.GONE);
        inputsPill.setOnClickListener(v -> showInputs(inputsPill));
        nowPlayingPill.setOnClickListener(v -> openNowPlaying());
        timePill.setOnClickListener(v -> openControlCenter());
        View.OnKeyListener down = (v, code, e) -> {
            if (e.getAction() != KeyEvent.ACTION_DOWN) return false;
            if (code == KeyEvent.KEYCODE_DPAD_DOWN) {
                if (row != 0 || !shelfRow.focus()) restoreGridFocus();
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_UP) return true;
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT && v == timePill) return true;
            if (code == KeyEvent.KEYCODE_DPAD_LEFT && v == firstPill()) return true;
            return false;
        };
        inputsPill.setOnKeyListener(down);
        nowPlayingPill.setOnKeyListener(down);
        timePill.setOnKeyListener(down);
        lowerBackdrop.setColorFilter(Color.argb(gridDim(), 0, 0, 0), PorterDuff.Mode.SRC_ATOP);
        HomeText.style(hint, HomeText.Role.LABEL, m);
        hint.setTextColor(HomeStyle.TEXT_LABEL);
        HomeText.shadow(hint, HomeText.Shadow.STRONG, m);
        FrameLayout.LayoutParams hl = (FrameLayout.LayoutParams) hint.getLayoutParams();
        hl.bottomMargin = m.px(22);
        hint.setLayoutParams(hl);
        ViewGroup.LayoutParams el = scrollEdge.getLayoutParams();
        el.height = m.pillTop + m.pillH + m.px(30);
        scrollEdge.setLayoutParams(el);
    }

    private static void place(View v, int w, int h, int marginStart) {
        ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
        lp.width = w;
        lp.height = h;
        lp.setMarginStart(marginStart);
        v.setLayoutParams(lp);
    }

    private View firstPill() {
        if (inputsPill.getVisibility() == View.VISIBLE) return inputsPill;
        return nowPlayingPill.getVisibility() == View.VISIBLE ? nowPlayingPill : timePill;
    }

    private void placeShelfRow() {
        View v = findViewById(R.id.shelf_row);
        FrameLayout.LayoutParams sl = (FrameLayout.LayoutParams) v.getLayoutParams();
        sl.topMargin = m.shelfLabelTop;
        sl.height = m.shelfLabelGap + m.labelTop(m.shelfCardHOpen) + m.px(24);
        v.setLayoutParams(sl);
        v.getViewTreeObserver().addOnGlobalFocusChangeListener((was, now) -> syncShelfOpen());
    }

    /** The row opens while focus is in it, growing in the space above the platter, and closes once focus leaves. */
    private void syncShelfOpen() {
        boolean open = shelfRow.hasFocus();
        if (open == shelfOpen) return;
        shelfOpen = open;
        shelfRow.setOpen(open);
        scheduleHomeCapture(ShelfRow.OPEN_MS + 120);
    }

    // ---- Top Shelf content ------------------------------------------------------------------------

    /**
     * A top-row app is focused: its connector's row of content when it has one and it has loaded, else its picture.
     * A row already showing that app stays as it is, so newer content never replaces cards while they are watched;
     * it shows the next time focus comes from another app.
     */
    private void showShelf(Apps.App app) {
        ShelfConnector c = Connectors.forPackage(cfg, app.pkg);
        shelfApp = app;
        if (c == null) {
            shelfLoader.cancel();
            clearShelfRow();
            shelf.focus(app);
            return;
        }
        if (app.pkg.equals(shelfRow.pkg())) {
            shelfLoader.cancel();
            shelf.showItem(shelfRow.current(), app.label);
            return;
        }
        clearShelfRow();
        shelf.focus(app);
        shelfLoader.request(c, app.pkg, (pkg, content) -> {
            if (isDestroyed() || shelfApp == null || !pkg.equals(shelfApp.pkg)) return;
            if (content.isEmpty()) {
                clearShelfRow();
                shelf.focus(shelfApp);
                return;
            }
            shelfRow.show(pkg, content);
            if (row != 0) shelfRow.setAlphaFor(row);
            shelf.showItem(shelfRow.current(), shelfApp.label);
        });
    }

    /**
     * Home is back from {@code pkg}, opened from Home: its content is loaded again first, and its row gives way to
     * the app's picture until that load lands, rather than showing what it was before.
     */
    private void cameBackFrom(String pkg) {
        ShelfConnector c = Connectors.forPackage(cfg, pkg);
        if (c == null) return;
        shelfLoader.markStale(c, pkg);
        if (shelfApp != null && pkg.equals(shelfApp.pkg)) {
            Apps.App app = shelfApp;
            if (pkg.equals(shelfRow.pkg())) clearShelfRow();
            showShelf(app);
        }
    }

    /** The top-row apps with a connector, for the loader to keep loaded while Home is in front. */
    private List<ShelfLoader.Target> shelfTargets() {
        List<ShelfLoader.Target> out = new ArrayList<>();
        for (int i = 0; i < Math.min(HomeMetrics.COLUMNS, apps.size()); i++) {
            String pkg = apps.get(i).pkg;
            ShelfConnector c = Connectors.forPackage(cfg, pkg);
            if (c != null) out.add(new ShelfLoader.Target(c, pkg));
        }
        return out;
    }

    /** Empties the row, putting focus back on the app if it was in the row. */
    private void clearShelfRow() {
        boolean had = shelfRow.hasFocus();
        shelfRow.clear();
        if (had) restoreGridFocus();
    }

    private final ShelfRow.Host shelfHost = new ShelfRow.Host() {
        @Override
        public void itemFocused(ShelfItem item) {
            shelf.showItem(item, shelfApp == null ? null : shelfApp.label);
        }

        @Override
        public void itemChosen(ShelfItem item) {
            if (shelfApp == null || !Apps.open(MainActivity.this, shelfApp, item)) toast(R.string.not_available);
            else opened = shelfApp.pkg;
        }

        @Override
        public void leave(int keyCode, boolean rightHalf) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_UP) (rightHalf ? timePill : firstPill()).requestFocus();
            else restoreGridFocus();
        }
    };

    private int gridDim() {
        return Math.round(cfg.gridDim * 2.55f);
    }

    private void setUpGrid() {
        GridLayoutManager lm = new GridLayoutManager(this, HomeMetrics.COLUMNS) {
            @Override
            public boolean requestChildRectangleOnScreen(@NonNull RecyclerView parent, @NonNull View child,
                                                         @NonNull Rect rect, boolean immediate,
                                                         boolean focusedChildVisible) {
                return false;
            }

            @Override
            protected void calculateExtraLayoutSpace(@NonNull RecyclerView.State s, @NonNull int[] extra) {
                extra[0] = m.rowPitch * 2;
                extra[1] = m.rowPitch * 2;
            }
        };
        grid.setLayoutManager(lm);
        grid.setItemAnimator(null);
        grid.setHasFixedSize(true);
        grid.setItemViewCacheSize(HomeMetrics.COLUMNS * 2);
        grid.setPadding(m.gridPadH, m.firstRowTop, m.gridPadH, m.screenH);
        grid.addItemDecoration(new PlatterDecoration(m, getResources().getDisplayMetrics().density));
        GlassBackdrop.watch(grid);
        grid.setAdapter(adapter);
        grid.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrollStateChanged(@NonNull RecyclerView rv, int state) {
                if (state == RecyclerView.SCROLL_STATE_IDLE) scheduleHomeCapture(120);
            }
        });
    }

    // ---- what the glass sees ----------------------------------------------------------------------

    /** Retakes the picture of Home the pills sit on once things have settled for {@code delayMs}. */
    private void scheduleHomeCapture(long delayMs) {
        main.removeCallbacks(homeCapture);
        main.postDelayed(homeCapture, delayMs);
    }

    /**
     * Without Glass Effects the pill is a flat tint that doesn't adapt, so it needs no picture of Home. The Top
     * Shelf's picture is drawn as it will be once its fade ends.
     */
    private void captureHome() {
        if (isDestroyed() || overlay.isOpen() || !Performance.glass) return;
        snapshot.capture(GlassBackdrop.HOME, 0, shelfLayers, this::adaptPills, topBar, overlay);
    }

    /** Takes the picture of Home an overlay's glass sits on, unless one is open already (a menu over a menu). */
    private void captureOverlay(int scrim) {
        if (!overlay.isOpen()) snapshot.capture(GlassBackdrop.OVERLAY, scrim, shelfLayers, null, overlay);
    }

    /**
     * The status pill flips between dark and light glass with what is under it, blending over the rest of the
     * snapshot's fade; its glyphs switch halfway through.
     */
    private void adaptPills() {
        if (!(topBar.getBackground() instanceof LiquidGlassDrawable)) return;
        LiquidGlassDrawable glass = (LiquidGlassDrawable) topBar.getBackground();
        long ms = GlassBackdrop.fadeLeft(GlassBackdrop.HOME);
        if (glass.adaptAppearance(ms)) {
            main.removeCallbacks(pillInk);
            main.postDelayed(pillInk, ms / 2);
        }
        glass.adaptShadow();
    }

    private void inkPills() {
        if (!(topBar.getBackground() instanceof LiquidGlassDrawable)) return;
        boolean light = ((LiquidGlassDrawable) topBar.getBackground()).painter.isLight();
        ink(topBar, getColorStateList(light ? R.color.glass_ink_on_light : R.color.glass_ink));
    }

    private static void ink(View v, ColorStateList ink) {
        if (v instanceof TextView) ((TextView) v).setTextColor(ink);
        else if (v instanceof ImageView) ((ImageView) v).setImageTintList(ink);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) ink(g.getChildAt(i), ink);
        }
    }

    // ---- apps -----------------------------------------------------------------------------------

    void reloadApps() {
        final int generation = ++loadGeneration;
        final Config c = cfg;
        worker.execute(() -> {
            List<Apps.App> loaded = Apps.load(this, c, false);
            main.post(() -> {
                if (generation != loadGeneration || isDestroyed()) return;
                boolean first = apps.isEmpty();
                DiffUtil.DiffResult diff = DiffUtil.calculateDiff(new AppsDiff(new ArrayList<>(apps), loaded));
                apps.clear();
                apps.addAll(loaded);
                diff.dispatchUpdatesTo(adapter);
                shelfLoader.poke();
                scheduleHomeCapture(400);
                int pos = indexOf(focusedKey);
                if (first || grid.hasFocus() || getCurrentFocus() == null) {
                    grid.post(() -> focusPosition(Math.max(0, pos)));
                }
            });
        });
    }

    private int indexOf(String key) {
        if (key == null) return -1;
        for (int i = 0; i < apps.size(); i++) if (apps.get(i).key.equals(key)) return i;
        return -1;
    }

    void focusPosition(int pos) {
        focusPosition(pos, false);
    }

    void focusPosition(int pos, boolean animate) {
        if (apps.isEmpty()) return;
        pos = Math.max(0, Math.min(pos, apps.size() - 1));
        scrollToRow(pos / HomeMetrics.COLUMNS, animate);
        final int target = pos;
        grid.post(() -> {
            RecyclerView.ViewHolder h = grid.findViewHolderForAdapterPosition(target);
            if (h != null) h.itemView.requestFocus();
        });
    }

    private void restoreGridFocus() {
        int pos = indexOf(focusedKey);
        RecyclerView.ViewHolder h = grid.findViewHolderForAdapterPosition(Math.max(0, pos));
        if (h != null) h.itemView.requestFocus();
        else focusPosition(Math.max(0, pos));
    }

    private void onCardFocused(int pos) {
        Apps.App app = apps.get(pos);
        focusedKey = app.key;
        int r = pos / HomeMetrics.COLUMNS;
        if (r != row) scrollToRow(r, true);
        if (r == 0) showShelf(app);
    }

    /** Moves the grid so {@code target} sits where tvOS puts it; the lower rows get the blurred backdrop. */
    private void scrollToRow(int target, boolean animate) {
        row = target;
        int dy = m.scrollFor(target) - currentScroll();
        if (dy != 0) {
            if (animate && Motion.on()) grid.smoothScrollBy(0, dy, Motion.EASE, 480);
            else grid.scrollBy(0, dy);
        }
        boolean lower = target > 0;
        long d = animate ? 380 : 0;
        Motion.fadeLayer(titleBox, lower ? 0f : 1f, d, null);
        shelfRow.animateAlphaFor(target, d);
        Motion.fade(lowerBackdrop, lower ? 1f : 0f, d);
        Motion.fade(scrollEdge, lower ? 1f : 0f, d);
        adapter.refreshLabels();
        scheduleHomeCapture(animate ? 560 : 60);
    }

    /**
     * How far the grid is scrolled, read from where a card sits. The layout can move without reporting a scroll (it
     * keeps a moved, focused card in place), so a running total of scroll deltas would drift.
     */
    private int currentScroll() {
        for (int i = 0; i < grid.getChildCount(); i++) {
            View c = grid.getChildAt(i);
            int pos = grid.getChildAdapterPosition(c);
            if (pos != RecyclerView.NO_POSITION) {
                return grid.getPaddingTop() + (pos / HomeMetrics.COLUMNS) * m.rowPitch - c.getTop();
            }
        }
        return 0;
    }

    private void syncLowerBackdrop() {
        GlassBackdrop.Layers g = GlassBackdrop.get(GlassBackdrop.WALLPAPER);
        lowerBackdrop.setImageBitmap(g == null ? null : g.blurred);
        scrollEdge.set(g == null ? null : g.blurred, gridDim());
        // On the next frame, as the new picture starts fading in: the snapshot shows it settled, and fades in with it.
        scheduleHomeCapture(16);
    }

    // ---- top bar ----------------------------------------------------------------------------------

    private void showInputs(View anchor) {
        List<GlassMenu.Row> rows = new ArrayList<>();
        for (Inputs.Source s : Inputs.list(this, cfg.liveTvPackage)) {
            rows.add(new GlassMenu.Row(s.icon, s.label, s.connected, () -> {
                if (!Inputs.open(this, s, cfg.liveTvPackage)) toast(R.string.not_available);
            }));
        }
        if (rows.isEmpty()) {
            toast(R.string.no_inputs);
            return;
        }
        boolean pill = anchor == inputsPill;
        captureOverlay(0);
        GlassMenu.show(overlay, anchor, m, rows, !pill, Math.max(anchor.getWidth(), m.px(170)));
    }

    void openControlCenter() {
        captureOverlay(HomeStyle.OVERLAY_SCRIM >>> 24);
        ControlCenter.show(overlay, timePill, m, this);
    }

    private void openNowPlaying() {
        if (nowPlaying.track() == null) return;
        captureOverlay(0);
        nowPlayingPanel = NowPlayingPanel.show(overlay, nowPlayingPill, m, nowPlaying, this::openNowPlayingApp);
    }

    /** The pill's segment shows while something plays; an open panel follows the song, and closes when it ends. */
    private void nowPlayingChanged() {
        boolean show = nowPlaying.track() != null;
        boolean panelOpen = nowPlayingPanel != null && nowPlayingPanel.isOpen();
        if (panelOpen && show) nowPlayingPanel.refresh();
        syncNowPlayingIcon();
        boolean shown = nowPlayingPill.getVisibility() == View.VISIBLE;
        if (show == shown) return;
        boolean focused = nowPlayingPill.isFocused();
        if (panelOpen) nowPlayingPanel.dismiss(false);
        nowPlayingPill.setVisibility(show ? View.VISIBLE : View.GONE);
        if (!show && (focused || panelOpen)) timePill.requestFocus();
        if (resumed) scheduleHomeCapture(60);
    }

    /** The waveform moves while the song plays and Home is in front, and holds still otherwise. */
    private void syncNowPlayingIcon() {
        NowPlaying.Track t = nowPlaying.track();
        boolean move = t != null && t.playing() && Motion.on() && resumed;
        if (move == nowPlayingMoving) return;
        nowPlayingMoving = move;
        Drawable d = nowPlayingIcon.getDrawable();
        if (d instanceof AnimatedVectorDrawable) ((AnimatedVectorDrawable) d).stop();
        nowPlayingIcon.setImageResource(move ? R.drawable.ic_now_playing_playing : R.drawable.ic_now_playing);
        if (move) ((AnimatedVectorDrawable) nowPlayingIcon.getDrawable()).start();
    }

    /** OK on the panel's song: the app's own Now Playing screen, else the app. */
    private void openNowPlayingApp() {
        NowPlaying.Track t = nowPlaying.track();
        if (t == null) return;
        PendingIntent screen = nowPlaying.sessionActivity();
        if (screen != null) {
            try {
                Bundle options = null;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    options = ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle();
                }
                screen.send(this, 0, null, null, null, null, options);
                opened = t.pkg;
                return;
            } catch (PendingIntent.CanceledException ignored) {
            }
        }
        for (Apps.App a : apps) {
            if (a.pkg.equals(t.pkg) && Apps.launch(this, a)) {
                opened = t.pkg;
                return;
            }
        }
        toast(R.string.not_available);
    }

    @Override
    public void showInputsFrom(View anchor) {
        showInputs(anchor);
    }

    @Override
    public void startScreensaver() {
        SystemIntents.startScreensaver(this);
    }

    private final Runnable idle = this::onIdle;

    private void onIdle() {
        if (resumed && !overlay.isOpen() && moving < 0 && !editing) startScreensaver();
        else armIdle();
    }

    /** Restarts the idle countdown: Home left alone for idle_screensaver_minutes starts the screensaver. */
    private void armIdle() {
        main.removeCallbacks(idle);
        if (resumed && cfg.idleScreensaverMinutes > 0) main.postDelayed(idle, cfg.idleScreensaverMinutes * 60_000L);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        armIdle();
        return super.dispatchKeyEvent(event);
    }

    @Override
    public void editHome() {
        setEditing(true);
        restoreGridFocus();
    }

    private void setEditing(boolean on) {
        editing = on;
        showHint(on ? getString(R.string.edit_hint) : null);
    }

    private void showHint(CharSequence text) {
        if (text != null) hint.setText(text);
        Motion.fade(hint, text == null ? 0f : 1f, 220);
    }

    // ---- app menu and Move --------------------------------------------------------------------------

    private void showAppMenu(Cell cell) {
        int pos = cell.getBindingAdapterPosition();
        if (pos == RecyclerView.NO_POSITION) return;
        Apps.App app = apps.get(pos);
        List<GlassMenu.Row> rows = new ArrayList<>();
        rows.add(new GlassMenu.Row(R.drawable.ic_apps, getString(R.string.move), false, () -> startMove(app)));
        rows.add(new GlassMenu.Row(R.drawable.ic_home_settings, getString(R.string.hide_app), false, () -> {
            int at = apps.indexOf(app);
            if (apps.size() > 1 && at >= 0) focusedKey = apps.get(at + 1 < apps.size() ? at + 1 : at - 1).key;
            Apps.setHidden(this, app.pkg, true);
            reloadApps();
        }));
        rows.add(new GlassMenu.Row(R.drawable.ic_rename, getString(R.string.rename), false,
                () -> openHomeSettings(app.pkg)));
        rows.add(new GlassMenu.Row(R.drawable.ic_settings, getString(R.string.app_info), false,
                () -> SystemIntents.open(this, SystemIntents.appInfo(app.pkg))));
        captureOverlay(0);
        GlassMenu.show(overlay, cell.itemView, m, rows, (pos % HomeMetrics.COLUMNS) >= HomeMetrics.COLUMNS / 2,
                m.px(180));
    }

    private void startMove(Apps.App app) {
        int pos = apps.indexOf(app);
        if (pos < 0) return;
        moving = pos;
        if (Motion.on()) {
            DefaultItemAnimator slide = new DefaultItemAnimator();
            slide.setSupportsChangeAnimations(false);
            slide.setMoveDuration(220);
            grid.setItemAnimator(slide);
        }
        Cell c = cellAt(pos);
        if (c != null) {
            c.itemView.requestFocus();
            c.card.setJiggle(true);
        }
        showHint(getString(R.string.moving_hint, app.label));
    }

    /** Carries the app being moved one step, {@code dx} columns or {@code dy} rows, as a tvOS home screen does. */
    private void moveBy(int dx, int dy) {
        int to = Order.moveTarget(moving, dx, dy, apps.size(), HomeMetrics.COLUMNS);
        if (to < 0) return;
        int scroll = currentScroll();
        Apps.App a = apps.remove(moving);
        apps.add(to, a);
        adapter.notifyItemMoved(moving, to);
        // The layout would otherwise keep the focused card where it was on screen and shift the whole grid with it.
        ((GridLayoutManager) grid.getLayoutManager())
                .scrollToPositionWithOffset(row * HomeMetrics.COLUMNS, row * m.rowPitch - scroll);
        moving = to;
        focusedKey = a.key;
        int r = to / HomeMetrics.COLUMNS;
        grid.post(() -> {
            if (r != row) scrollToRow(r, true);
            Cell c = cellAt(moving);
            if (c != null && !c.itemView.isFocused()) c.itemView.requestFocus();
        });
    }

    private void endMove() {
        Cell c = cellAt(moving);
        if (c != null) c.card.setJiggle(false);
        moving = -1;
        grid.setItemAnimator(null);
        List<String> keys = new ArrayList<>();
        for (Apps.App a : apps) keys.add(a.key);
        Order order = new Order(Order.dockKey(cfg.appsOrder), keys);
        worker.execute(() -> Order.save(Order.file(this), order));
        shelfLoader.poke();
        showHint(editing ? getString(R.string.edit_hint) : null);
        int pos = indexOf(focusedKey);
        if (pos >= 0 && pos < HomeMetrics.COLUMNS) showShelf(apps.get(pos));
    }

    private Cell cellAt(int pos) {
        if (pos < 0) return null;
        RecyclerView.ViewHolder h = grid.findViewHolderForAdapterPosition(pos);
        return h instanceof Cell ? (Cell) h : null;
    }

    void toast(int res) {
        Toast.makeText(this, res, Toast.LENGTH_SHORT).show();
    }

    @Override
    public boolean updateAvailable() {
        return updateAvailable;
    }

    // ---- software update ------------------------------------------------------------------------

    /**
     * Reads what the last check found, says once per version that an update is there, and sets a wake-up for when
     * the next check is due: at most once a day, an hour after a failure, and only while Home is in front.
     */
    private void scheduleUpdateCheck() {
        updates.execute(() -> {
            Updates.Release found = UpdateCheck.available(this);
            boolean tell = found != null && UpdateCheck.firstNotice(this, found.tag);
            long now = System.currentTimeMillis();
            long wait = Math.max(0, UpdateCheck.nextDue(this, now) - now);
            main.post(() -> {
                if (isDestroyed()) return;
                updateAvailable = found != null;
                if (tell && resumed) {
                    Toast.makeText(this, getString(R.string.su_notice, found.version), Toast.LENGTH_LONG).show();
                }
                main.removeCallbacks(updateCheck);
                if (resumed && cfg.checkUpdates) main.postDelayed(updateCheck, wait);
            });
        });
    }

    /** Asks GitHub once when the check is due and Home is still in front, then schedules the next one. */
    private void checkForUpdate() {
        if (!resumed || !cfg.checkUpdates) return;
        updates.execute(() -> {
            long now = System.currentTimeMillis();
            if (UpdateCheck.nextDue(this, now) <= now) {
                try {
                    UpdateCheck.check(this, new Http(this));
                } catch (IOException e) {
                    // Kept as a failure; the next try is in an hour.
                }
            }
            main.post(() -> {
                if (!isDestroyed() && resumed) scheduleUpdateCheck();
            });
        });
    }

    // ---- grid adapter ---------------------------------------------------------------------------

    private final class AppsAdapter extends RecyclerView.Adapter<Cell> {
        private final List<Cell> bound = new ArrayList<>();

        @Override
        public int getItemCount() {
            return apps.size();
        }

        @NonNull
        @Override
        public Cell onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return new Cell(parent.getContext());
        }

        @Override
        public void onBindViewHolder(@NonNull Cell h, int pos) {
            h.bind(apps.get(pos));
            if (!bound.contains(h)) bound.add(h);
        }

        @Override
        public void onViewRecycled(@NonNull Cell h) {
            bound.remove(h);
        }

        void refreshLabels() {
            for (Cell c : bound) c.updateName(true);
        }
    }

    /** The same app with the same name and art keeps its card; anything else is bound again. */
    private static final class AppsDiff extends DiffUtil.Callback {
        private final List<Apps.App> before, after;

        AppsDiff(List<Apps.App> before, List<Apps.App> after) {
            this.before = before;
            this.after = after;
        }

        @Override
        public int getOldListSize() {
            return before.size();
        }

        @Override
        public int getNewListSize() {
            return after.size();
        }

        @Override
        public boolean areItemsTheSame(int o, int n) {
            return before.get(o).key.equals(after.get(n).key);
        }

        @Override
        public boolean areContentsTheSame(int o, int n) {
            Apps.App a = before.get(o), b = after.get(n);
            return a.component.equals(b.component) && a.label.equals(b.label) && sameArt(a.banner, b.banner)
                    && sameArt(a.icon, b.icon);
        }

        /** PackageManager hands out drawables of one cached state while the app is unchanged. */
        private static boolean sameArt(Drawable a, Drawable b) {
            if (a == b) return true;
            if (a == null || b == null) return false;
            Drawable.ConstantState s = a.getConstantState();
            return s != null && s == b.getConstantState();
        }
    }

    private final class Cell extends CardCell {
        Cell(Context ctx) {
            super(ctx, m, 0, m.iconW, m.iconH, m.iconW + m.gap);
            frame.setLayoutParams(new RecyclerView.LayoutParams(m.cellW, m.rowPitch));
            frame.setOnClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos == RecyclerView.NO_POSITION) return;
                if (moving >= 0) {
                    endMove();
                } else if (editing) {
                    showAppMenu(this);
                } else if (!Apps.launch(MainActivity.this, apps.get(pos))) {
                    toast(R.string.not_available);
                } else {
                    opened = apps.get(pos).pkg;
                }
            });
            frame.setOnLongClickListener(v -> {
                if (moving < 0) showAppMenu(this);
                return true;
            });
            frame.setOnKeyListener((v, code, e) -> e.getAction() == KeyEvent.ACTION_DOWN && onCardKey(this, code));
        }

        @Override
        void onFocusChanged(boolean has) {
            int pos = getBindingAdapterPosition();
            if (has && pos != RecyclerView.NO_POSITION) onCardFocused(pos);
        }

        /** tvOS names the focused app only below the top row. */
        @Override
        boolean showsName() {
            return frame.isFocused() && getBindingAdapterPosition() >= HomeMetrics.COLUMNS;
        }

        void bind(Apps.App app) {
            card.bind(app);
            card.setJiggle(moving >= 0 && getBindingAdapterPosition() == moving);
            name.setText(app.label);
            frame.setContentDescription(app.label);
            settle();
        }
    }

    /** Edges of the grid: a press with nowhere to go keeps focus where it is. Up from the top row goes to the pills. */
    private boolean onCardKey(Cell cell, int code) {
        int pos = cell.getBindingAdapterPosition();
        if (pos == RecyclerView.NO_POSITION) return false;
        int col = pos % HomeMetrics.COLUMNS, n = apps.size();
        if (code == KeyEvent.KEYCODE_MENU && moving < 0) {
            showAppMenu(cell);
            return true;
        }
        if (moving >= 0) {
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_LEFT: moveBy(-1, 0); return true;
                case KeyEvent.KEYCODE_DPAD_RIGHT: moveBy(1, 0); return true;
                case KeyEvent.KEYCODE_DPAD_UP: moveBy(0, -1); return true;
                case KeyEvent.KEYCODE_DPAD_DOWN: moveBy(0, 1); return true;
                default: return false;
            }
        }
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                return col == 0;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                return col == HomeMetrics.COLUMNS - 1 || pos == n - 1;
            case KeyEvent.KEYCODE_DPAD_DOWN: {
                int lastRow = (n - 1) / HomeMetrics.COLUMNS;
                int r = pos / HomeMetrics.COLUMNS;
                if (r >= lastRow) return true;
                focusPosition(Math.min(n - 1, pos + HomeMetrics.COLUMNS), true);
                return true;
            }
            case KeyEvent.KEYCODE_DPAD_UP:
                if (pos < HomeMetrics.COLUMNS) {
                    if (shelfApp != null && shelfApp.key.equals(apps.get(pos).key) && shelfRow.focus()) return true;
                    (col >= HomeMetrics.COLUMNS / 2 ? timePill : firstPill()).requestFocus();
                    return true;
                }
                focusPosition(pos - HomeMetrics.COLUMNS, true);
                return true;
            default:
                return false;
        }
    }
}

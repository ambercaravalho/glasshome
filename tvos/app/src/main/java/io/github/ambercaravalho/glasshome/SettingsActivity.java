package io.github.ambercaravalho.glasshome;

import android.Manifest;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.format.DateUtils;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.BulletSpan;
import android.text.style.MetricAffectingSpan;
import android.text.style.TypefaceSpan;
import android.util.AtomicFile;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import io.github.ambercaravalho.glasshome.connectors.livetv.Gracenote;
import io.github.ambercaravalho.glasshome.connectors.livetv.Lineup;
import io.github.ambercaravalho.glasshome.connectors.livetv.TvGuide;
import io.github.ambercaravalho.glasshome.connectors.youtube.YouTubeConnector;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;

/**
 * Home Settings, full screen like tvOS Settings: the page's picture and the focused row's description on the left,
 * its rows on the right. Pages come from {@link HomeSettings}; each opens on top of the last and Back returns.
 */
public class SettingsActivity extends Activity implements HomeSettings.Host, HomeSettings.Strings {
    /** A package: open straight on that app's page. */
    static final String EXTRA_APP = "app";
    /** True: open on the first-run setup, which ends back on Home. */
    static final String EXTRA_SETUP = "setup";
    private static final long SLIDE_MS = 320;
    /** A sign-in asks whether its code was approved this often, only while its page shows, and for so long. */
    private static final long SIGN_IN_CHECK_MS = 5_000, SIGN_IN_MAX_MS = 10 * 60_000;
    private static final int SIGN_IN_FAILURES = 3;
    /** Darker than Home's overlay scrim: the page's rows behind the release notes shouldn't compete with them. */
    private static final int NOTES_SCRIM = 0x99000000;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<String> stack = new ArrayList<>();
    /** The row that had focus on each page below the top one, to go back to. */
    private final List<Integer> focusStack = new ArrayList<>();
    private HomeMetrics m;
    private HomeSettings.State state;
    private Map<String, String> names = Collections.emptyMap();
    private SettingsPage page;
    private LinearLayout left;
    private ScrollView scroll;
    private LinearLayout list;
    private ImageView picture;
    private TextView title, about;
    private EditText field;
    private int pictureGeneration;
    private File shownPicture;
    /** The release notes over the page, and the row focus goes back to when they close. */
    private FocusTrap notes;
    private boolean notesOpen;
    private int notesRow;

    /**
     * Sign-in's and Software Update's requests, apart from the settings writer so a slow network never holds up a
     * change.
     */
    private final ExecutorService net = Executors.newSingleThreadExecutor();
    /** The sign-in being shown; a new code or leaving its page bumps it, and work for an older one is dropped. */
    private int signInGeneration;
    private ShelfAccount.Code signInCode;
    private long signInStarted;
    private int signInFailures;
    private final Runnable checkSignIn = this::checkSignIn;

    private static final int TV_LISTINGS_REQUEST = 1, LOCATION_REQUEST = 2;
    /** Whether Android was asked for each, so a refusal it won't ask about again can be told apart. */
    private static final String PERMISSIONS = "permissions", ASKED_TV_LISTINGS = "asked_tv_listings",
            ASKED_LOCATION = "asked_location";
    private static final String LOCATION = Manifest.permission.ACCESS_FINE_LOCATION;
    /** Whether this setup has looked for the TV's Live TV app yet. */
    private boolean liveTvAppChecked;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        Motion.fadeWhenOpened(this, true);
        m = new HomeMetrics(getResources());
        setContentView(build(this));
        stack.add(getIntent().getBooleanExtra(EXTRA_SETUP, false) ? Setup.WELCOME : HomeSettings.ROOT);
        boolean installing = saved == null && Updater.ACTION_STATUS.equals(getIntent().getAction());
        if (installing) {
            stack.add(HomeSettings.ABOUT);
            stack.add(HomeSettings.UPDATE);
            focusStack.add(5);
            focusStack.add(1);
        }
        String app = getIntent().getStringExtra(EXTRA_APP);
        if (app != null) {
            stack.add(HomeSettings.APPS);
            stack.add(HomeSettings.APP + app);
            focusStack.add(3);
            focusStack.add(0);
        }
        HomeSettings.IO.execute(() -> {
            Map<String, String> n = Apps.names(this);
            Config cfg = Config.load(this);
            Set<String> hidden = Apps.hidden(this, cfg);
            Set<String> keyed = keyed();
            Map<String, String> accounts = accounts();
            HomeSettings.UpdateState update = updateState(HomeSettings.UpdateState.NONE);
            boolean askedListings = asked(ASKED_TV_LISTINGS), askedLocation = asked(ASKED_LOCATION);
            HomeSettings.LiveTvState.Access nowPlaying = nowPlayingAccess();
            main.post(() -> {
                if (isDestroyed()) return;
                names = n;
                state = new HomeSettings.State(cfg, names, hidden, keyed, Performance.device(this), accounts, null,
                        update, HomeSettings.LiveTvState.NONE.withAccess(access(TvGuide.PERMISSION, askedListings)),
                        access(LOCATION, askedLocation), nowPlaying);
                if (app != null) focusStack.set(1, Math.max(0, appIndex(app)));
                render(0, -1);
                if (installing) installerStatus(getIntent());
            });
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (state != null && top().startsWith(HomeSettings.SIGN_IN)) render(0, focusedIndex());
        // Back from the app's page in the TV's Settings, which may have just allowed TV listings or location.
        if (state != null) showAccess();
        // Back from "Install unknown apps", which may have just allowed installs.
        if (state != null && (top().equals(HomeSettings.UPDATE) || top().equals(Setup.ACCESS))) write(() -> true);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (state != null) installerStatus(intent);
    }

    @Override
    protected void onPause() {
        stopSignIn();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        net.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        back();
    }

    // ---- layout ---------------------------------------------------------------------------------

    private View build(Context ctx) {
        FrameLayout root = new FrameLayout(ctx);
        GlassBackdrop.Layers layers = GlassBackdrop.get(GlassBackdrop.WALLPAPER);
        Bitmap blurred = layers != null ? layers.blurred : null;
        if (blurred != null) {
            ImageView backdrop = new ImageView(ctx);
            backdrop.setScaleType(ImageView.ScaleType.FIT_XY);
            backdrop.setImageBitmap(blurred);
            backdrop.setColorFilter(HomeStyle.PAGE_SCRIM, PorterDuff.Mode.SRC_ATOP);
            root.addView(backdrop, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
        }

        title = HomeText.line(ctx, HomeText.Role.PAGE_TITLE, m);
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout.LayoutParams tl = new FrameLayout.LayoutParams(m.screenW - m.px(240), ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        tl.topMargin = m.px(38);
        root.addView(title, tl);

        left = new LinearLayout(ctx);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setGravity(Gravity.CENTER_HORIZONTAL);
        picture = new ImageView(ctx);
        picture.setScaleType(ImageView.ScaleType.FIT_CENTER);
        left.addView(picture, new LinearLayout.LayoutParams(m.px(220), m.px(150)));
        about = HomeText.make(ctx, HomeText.Role.BODY, m);
        about.setGravity(Gravity.CENTER_HORIZONTAL);
        about.setLineSpacing(0, 1.2f);
        LinearLayout.LayoutParams al = new LinearLayout.LayoutParams(m.px(300), ViewGroup.LayoutParams.WRAP_CONTENT);
        al.topMargin = m.px(22);
        left.addView(about, al);
        FrameLayout.LayoutParams ll = new FrameLayout.LayoutParams(m.screenW / 2, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.START | Gravity.TOP);
        ll.topMargin = m.px(150);
        root.addView(left, ll);

        scroll = new ScrollView(ctx);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setPadding(0, m.px(8), 0, m.px(40));
        list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams sl = new FrameLayout.LayoutParams(m.screenW / 2 - m.px(70), ViewGroup.LayoutParams.MATCH_PARENT,
                Gravity.START | Gravity.TOP);
        sl.leftMargin = m.screenW / 2;
        sl.topMargin = m.px(102);
        root.addView(scroll, sl);

        notes = new FocusTrap(ctx);
        notes.setBackgroundColor(NOTES_SCRIM);
        notes.setVisibility(View.GONE);
        notes.setOnBack(this::closeReleaseNotes);
        root.addView(notes, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        return root;
    }

    // ---- pages ----------------------------------------------------------------------------------

    /**
     * Shows the top page: sliding in from the right ({@code direction} 1), the left (-1) or in place (0), with
     * row {@code focus} focused, or with -1 the checked or first one.
     */
    private void render(int direction, int focus) {
        if (state == null) return;
        findLiveTvApp();
        HomeSettings settings = new HomeSettings(state, this, this);
        SettingsPage p = settings.page(top());
        while (p == null && stack.size() > 1) {
            stack.remove(stack.size() - 1);
            focus = focusStack.remove(focusStack.size() - 1);
            p = settings.page(top());
        }
        if (p == null) return;
        boolean samePage = page != null && page.id.equals(p.id);
        page = p;
        title.setText(p.title);
        about.setText(p.description);

        list.removeAllViews();
        field = null;
        int first = 0;
        if (p.field != null) {
            list.addView(field(p.field));
            list.addView(doneRow(p.field));
            first = 2;
        }
        for (SettingsItem item : p.items) list.addView(row(item));

        syncSignIn();
        syncProviders();
        int n = list.getChildCount();
        if (n == 0) {
            showPictureFor(null, !samePage);
            return;
        }
        if (focus < 0) {
            focus = 0;
            for (int i = 0; i < p.items.size(); i++) {
                if (p.items.get(i).checked) focus = first + i;
            }
        }
        int at = Math.max(0, Math.min(n - 1, focus));
        showPictureFor(at >= first ? p.items.get(at - first) : null, !samePage);
        View target = list.getChildAt(at);
        // The release notes keep focus while they are open; it goes back to the row when they close.
        if (notesOpen) return;
        target.requestFocus();
        if (!samePage) scroll.scrollTo(0, 0);
        if (field != null && target == field) showKeyboard(field);
        if (direction != 0 && Motion.on()) slideIn(direction);
    }

    private void slideIn(int direction) {
        float dx = direction * m.px(48);
        for (View v : new View[] {left, scroll, title}) {
            v.animate().cancel();
            v.setTranslationX(v == title ? 0 : dx);
            v.setAlpha(0f);
            v.animate().translationX(0).alpha(1f).setDuration(SLIDE_MS).setInterpolator(Motion.EASE).start();
        }
    }

    /**
     * The picture on the left for {@code item} focused: its own when it has one, such as a QR code, else the page's.
     * Unless {@code force}, only when that is a different picture from the one showing.
     */
    private void showPictureFor(SettingsItem item, boolean force) {
        File own = item != null ? item.picture : null;
        File want = own != null ? own : page.picture;
        if (!force && Objects.equals(shownPicture, want)) return;
        if (own != null) showPicture(own, 0, null);
        else showPicture(page.picture, page.icon, page.appIcon);
    }

    /** A picture file on a white card, else the drawable {@code icon}, else {@code appIcon}'s banner or icon. */
    private void showPicture(File file, int icon, String appIcon) {
        int generation = ++pictureGeneration;
        shownPicture = file;
        picture.setBackground(null);
        picture.setPadding(0, 0, 0, 0);
        if (file != null) {
            HomeSettings.IO.execute(() -> {
                Bitmap b = BitmapFactory.decodeFile(file.getPath());
                main.post(() -> {
                    if (generation != pictureGeneration || isDestroyed() || b == null) return;
                    picture.setImageTintList(null);
                    picture.setImageBitmap(b);
                    // A QR code needs light around it to scan, whatever the picture's own background.
                    GradientDrawable card = new GradientDrawable();
                    card.setColor(Color.WHITE);
                    card.setCornerRadius(m.px(12));
                    picture.setBackground(card);
                    int pad = m.px(10);
                    picture.setPadding(pad, pad, pad, pad);
                });
            });
        }
        if (icon != 0) {
            picture.setImageResource(icon);
            picture.setImageTintList(ColorStateList.valueOf(HomeStyle.TEXT));
            return;
        }
        picture.setImageDrawable(null);
        picture.setImageTintList(null);
        if (appIcon == null) return;
        String pkg = appIcon;
        HomeSettings.IO.execute(() -> {
            Drawable d = appPicture(pkg);
            main.post(() -> {
                if (generation == pictureGeneration && !isDestroyed()) picture.setImageDrawable(d);
            });
        });
    }

    /** The app's banner, else its icon. */
    private Drawable appPicture(String pkg) {
        PackageManager pm = getPackageManager();
        try {
            Drawable banner = pm.getApplicationBanner(pkg);
            return banner != null ? banner : pm.getApplicationIcon(pkg);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private String top() {
        return stack.get(stack.size() - 1);
    }

    /** Once a setup starts: the TV's own Live TV app, when the one set isn't installed. */
    private void findLiveTvApp() {
        if (liveTvAppChecked || !Setup.isSetup(top())) return;
        liveTvAppChecked = true;
        String pkg = Setup.liveTvApp(names.keySet(), state.cfg.liveTvPackage);
        if (!pkg.equals(state.cfg.liveTvPackage)) set(Config.LIVE_TV_PACKAGE, pkg);
    }

    private int focusedIndex() {
        View f = getCurrentFocus();
        while (f != null && f.getParent() != list) {
            f = f.getParent() instanceof View ? (View) f.getParent() : null;
        }
        return f == null ? 0 : list.indexOfChild(f);
    }

    private int appIndex(String pkg) {
        SettingsPage apps = new HomeSettings(state, this, this).page(HomeSettings.APPS);
        if (apps == null) return -1;
        for (int i = 0; i < apps.items.size(); i++) {
            if ((HomeSettings.APP + pkg).equals(apps.items.get(i).target)) return i;
        }
        return -1;
    }

    private void open(String target) {
        focusStack.add(focusedIndex());
        stack.add(target);
        render(1, -1);
    }

    // ---- rows -----------------------------------------------------------------------------------

    private View row(SettingsItem item) {
        GlassRow r = new GlassRow(this, m, GlassRow.Size.REGULAR, 0, 0, item.title);
        if (item.value != null) r.value(item.value);
        if (item.checked) r.check();
        LinearLayout row = r.view;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                m.px(GlassRow.Size.REGULAR.height));
        lp.bottomMargin = m.px(4);
        row.setLayoutParams(lp);
        row.setOnFocusChangeListener((v, has) -> {
            if (!has) return;
            about.setText(item.description != null ? item.description : page.description);
            showPictureFor(item, false);
        });
        row.setOnClickListener(v -> {
            switch (item.kind) {
                case LINK:
                case CHOICE:
                case TEXT:
                    open(item.target);
                    break;
                case INFO:
                    break;
                default:
                    if (item.action != null) item.action.run();
                    break;
            }
        });
        return row;
    }

    private View field(SettingsPage.TextField f) {
        GlassRow.Size size = GlassRow.Size.REGULAR;
        EditText e = HomeText.style(new EditText(this), size.text, m);
        e.setHintTextColor(HomeStyle.HINT);
        e.setHint(f.hint);
        e.setText(f.initial);
        e.setSelection(e.getText().length());
        e.setSingleLine(true);
        e.setInputType(f.code
                ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        e.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        e.setPadding(m.px(size.padding), 0, m.px(size.padding), 0);
        e.setGravity(Gravity.CENTER_VERTICAL);
        e.setBackground(new VibrantFill(m.px(size.radius), HomeStyle.FILL, HomeStyle.FILL_FOCUSED));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.px(44));
        lp.bottomMargin = m.px(12);
        e.setLayoutParams(lp);
        e.setOnEditorActionListener((v, id, ev) -> {
            boolean enter = ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER && ev.getAction() == KeyEvent.ACTION_DOWN;
            if (id != EditorInfo.IME_ACTION_DONE && !enter) return false;
            f.save.accept(e.getText().toString());
            return true;
        });
        e.setOnFocusChangeListener((v, has) -> {
            if (has) about.setText(page.description);
        });
        field = e;
        return e;
    }

    private View doneRow(SettingsPage.TextField f) {
        EditText e = field;
        return row(SettingsItem.action(getString(R.string.hs_done), null, () -> f.save.accept(e.getText().toString())));
    }

    private void showKeyboard(EditText e) {
        main.postDelayed(() -> {
            if (e.isAttachedToWindow() && e.hasFocus()) {
                InputMethodManager imm = getSystemService(InputMethodManager.class);
                if (imm != null) imm.showSoftInput(e, InputMethodManager.SHOW_IMPLICIT);
            }
        }, 200);
    }

    // ---- HomeSettings.Host ----------------------------------------------------------------------

    @Override
    public void set(String key, Object value) {
        write(() -> Config.save(this, Config.with(Config.read(this), key, value)));
    }

    @Override
    public void setList(String key, List<String> values) {
        write(() -> Config.save(this, Config.withList(Config.read(this), key, values)));
    }

    @Override
    public void setYouTubeList(String key, List<String> values) {
        write(() -> Config.save(this, Config.withYouTubeList(Config.read(this), key, values)));
    }

    @Override
    public void setListenBrainzUser(String user) {
        write(() -> Config.save(this, Config.withListenBrainzUser(Config.read(this), user)));
    }

    @Override
    public void setLiveTvPostalCode(String code) {
        write(() -> Config.save(this, Config.withLiveTvPostalCode(Config.read(this), code)));
    }

    @Override
    public void setLiveTvLineup(Lineup lineup) {
        write(() -> Config.save(this, Config.withLiveTvLineup(Config.read(this), lineup)));
    }

    @Override
    public void requestTvListings() {
        if (state != null) {
            request(state.liveTv.access, TvGuide.PERMISSION, ASKED_TV_LISTINGS, TV_LISTINGS_REQUEST,
                    R.string.hs_lt_access_adb);
        }
    }

    @Override
    public void requestLocation() {
        if (state != null) request(state.location, LOCATION, ASKED_LOCATION, LOCATION_REQUEST, R.string.st_location_adb);
    }

    /** Asks Android for {@code permission} while it will ask, then opens glasshome's page in the TV's Settings. */
    private void request(HomeSettings.LiveTvState.Access access, String permission, String askedKey, int code,
                         int adb) {
        switch (access) {
            case ALLOWED:
                return;
            case ASK:
                getSharedPreferences(PERMISSIONS, MODE_PRIVATE).edit().putBoolean(askedKey, true).apply();
                requestPermissions(new String[]{permission}, code);
                return;
            default:
                try {
                    startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", getPackageName(), null)));
                } catch (ActivityNotFoundException | SecurityException e) {
                    Toast.makeText(this, adb, Toast.LENGTH_LONG).show();
                }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if ((requestCode == TV_LISTINGS_REQUEST || requestCode == LOCATION_REQUEST) && state != null) showAccess();
    }

    @Override
    public void findProviders() {
        Lineup lineup = state != null ? state.cfg.liveTvLineup() : null;
        if (lineup == null) return;
        String postal = lineup.postalCode;
        state = state.withLiveTv(state.liveTv.withLookup(HomeSettings.LiveTvState.Lookup.LOOKING, postal,
                Collections.emptyList()));
        if (field == null && top().equals(HomeSettings.LT_PROVIDER)) render(0, focusedIndex());
        lookUpProviders(postal);
    }

    private boolean asked(String key) {
        return getSharedPreferences(PERMISSIONS, MODE_PRIVATE).getBoolean(key, false);
    }

    /** Once asked, Android only asks again while it would show a rationale; after that, only Settings can allow. */
    private HomeSettings.LiveTvState.Access access(String permission, boolean asked) {
        if (checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED) {
            return HomeSettings.LiveTvState.Access.ALLOWED;
        }
        // Android 12 and newer ignore a request for fine location without coarse, which glasshome doesn't declare.
        if (permission.equals(LOCATION) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return HomeSettings.LiveTvState.Access.BLOCKED;
        }
        return asked && !shouldShowRequestPermissionRationale(permission)
                ? HomeSettings.LiveTvState.Access.BLOCKED : HomeSettings.LiveTvState.Access.ASK;
    }

    private void showAccess() {
        HomeSettings.LiveTvState.Access listings = access(TvGuide.PERMISSION, asked(ASKED_TV_LISTINGS));
        HomeSettings.LiveTvState.Access location = access(LOCATION, asked(ASKED_LOCATION));
        HomeSettings.LiveTvState.Access nowPlaying = nowPlayingAccess();
        if (listings == state.liveTv.access && location == state.location && nowPlaying == state.nowPlaying) return;
        state = state.withLiveTv(state.liveTv.withAccess(listings)).withLocation(location).withNowPlaying(nowPlaying);
        if (field == null) render(0, focusedIndex());
    }

    /** Allowed; else allowed from the TV's notification access page (ASK); else only over ADB (BLOCKED). */
    private HomeSettings.LiveTvState.Access nowPlayingAccess() {
        if (NowPlaying.allowed(this)) return HomeSettings.LiveTvState.Access.ALLOWED;
        return NowPlaying.settingsIntent(this) != null ? HomeSettings.LiveTvState.Access.ASK
                : HomeSettings.LiveTvState.Access.BLOCKED;
    }

    @Override
    public void allowNowPlaying() {
        if (state == null || state.nowPlaying == HomeSettings.LiveTvState.Access.ALLOWED) return;
        Intent i = NowPlaying.settingsIntent(this);
        if (i != null) {
            try {
                startActivity(i);
                return;
            } catch (ActivityNotFoundException | SecurityException ignored) {
            }
        }
        Toast.makeText(this, R.string.hs_now_playing_access_adb, Toast.LENGTH_LONG).show();
    }

    /** Looks up the providers once when the TV Provider page shows and has none for its postal code. */
    private void syncProviders() {
        if (!top().equals(HomeSettings.LT_PROVIDER)) return;
        Lineup lineup = state.cfg.liveTvLineup();
        HomeSettings.LiveTvState lt = state.liveTv;
        if (lineup == null) return;
        if (lt.postalCode.equals(lineup.postalCode) && lt.lookup != HomeSettings.LiveTvState.Lookup.NONE) return;
        state = state.withLiveTv(lt.withLookup(HomeSettings.LiveTvState.Lookup.LOOKING, lineup.postalCode,
                Collections.emptyList()));
        lookUpProviders(lineup.postalCode);
    }

    private void lookUpProviders(String postal) {
        net.execute(() -> {
            List<Lineup> found;
            try {
                found = Gracenote.providers(this, new Http(this), postal);
            } catch (IOException e) {
                found = null;
            }
            List<Lineup> providers = found;
            main.post(() -> {
                if (isDestroyed() || state == null || !postal.equals(state.liveTv.postalCode)) return;
                state = state.withLiveTv(providers == null
                        ? state.liveTv.withLookup(HomeSettings.LiveTvState.Lookup.FAILED, postal,
                                Collections.emptyList())
                        : state.liveTv.withLookup(HomeSettings.LiveTvState.Lookup.FOUND, postal, providers));
                if (field == null && top().equals(HomeSettings.LT_PROVIDER)) render(0, focusedIndex());
            });
        });
    }

    @Override
    public void setKey(String sourceId, String key) {
        write(() -> PhotoSources.setKey(this, PhotoSources.byId(sourceId), key));
    }

    @Override
    public void setLabel(String pkg, String name) {
        write(() -> Config.save(this, Config.withLabel(Config.read(this), pkg, name)));
    }

    @Override
    public void setShelfConnector(String pkg, String id) {
        write(() -> Config.save(this, Config.withShelfConnector(Config.read(this), pkg, id)));
    }

    @Override
    public void setPerformance(String preset) {
        write(() -> Config.save(this, Config.withPerformance(Config.read(this), preset)));
    }

    @Override
    public void startSignIn(String id) {
        beginSignIn(id);
        if (state != null) render(0, focusedIndex());
    }

    @Override
    public void signOut(String id) {
        ShelfAccount a = account(id);
        if (a == null) return;
        write(() -> {
            a.signOut(this);
            return true;
        });
    }

    @Override
    public void setHidden(String pkg, boolean hidden) {
        write(() -> {
            Apps.setHidden(this, pkg, hidden);
            return true;
        });
    }

    @Override
    public void resetAll() {
        write(() -> {
            Config.delete(this);
            new AtomicFile(Order.file(this)).delete();
            Apps.clearHidden(this);
            PhotoCache.clear(this);
            ShelfImages.clear(this);
            Updater.clear(this);
            boolean keys = PhotoSources.clearKeys(this);
            boolean updates = UpdateCheck.clear(this);
            boolean channels = YouTubeConnector.forget(this);
            return ShelfAccount.forgetAll(this) && keys && updates && channels;
        });
    }

    // ---- software update ------------------------------------------------------------------------

    @Override
    public void checkUpdates() {
        if (state == null || state.update.busy()) return;
        showUpdate(state.update.with(HomeSettings.UpdateState.Status.CHECKING, 0, 0));
        net.execute(() -> {
            boolean ok;
            try {
                UpdateCheck.check(this, new Http(this));
                ok = true;
            } catch (IOException e) {
                ok = false;
            }
            HomeSettings.UpdateState done = updateState(HomeSettings.UpdateState.NONE);
            HomeSettings.UpdateState shown = !ok
                    ? done.with(HomeSettings.UpdateState.Status.FAILED, 0, R.string.su_check_failed)
                    : done.available() ? done : done.with(HomeSettings.UpdateState.Status.CHECKED, 0, 0);
            main.post(() -> showUpdate(shown));
        });
    }

    @Override
    public void installUpdate() {
        if (state == null || state.update.busy() || !state.update.available() || !state.update.canInstall) return;
        HomeSettings.UpdateState u = state.update;
        Updates.Release r = u.latest;
        showUpdate(u.with(HomeSettings.UpdateState.Status.DOWNLOADING, 0, 0));
        net.execute(() -> {
            int[] shownPercent = {0};
            boolean downloaded = false;
            try {
                File apk = Updater.download(this, new Http(this), r, (done, total) -> {
                    long all = total > 0 ? total : r.size;
                    int percent = all > 0 ? (int) Math.min(100, done * 100 / all) : 0;
                    if (percent == shownPercent[0]) return;
                    shownPercent[0] = percent;
                    HomeSettings.UpdateState.Status status = percent >= 100
                            ? HomeSettings.UpdateState.Status.VERIFYING : HomeSettings.UpdateState.Status.DOWNLOADING;
                    main.post(() -> showUpdate(u.with(status, percent, 0)));
                });
                downloaded = true;
                Updater.install(this, apk);
                main.post(() -> showUpdate(u.with(HomeSettings.UpdateState.Status.INSTALLING, 100, 0)));
            } catch (Updater.Failure f) {
                main.post(() -> showUpdate(u.with(HomeSettings.UpdateState.Status.FAILED, 0, f.message)));
            } catch (IOException e) {
                int why = downloaded ? R.string.su_install_failed : R.string.su_download_failed;
                main.post(() -> showUpdate(u.with(HomeSettings.UpdateState.Status.FAILED, 0, why)));
            }
        });
    }

    @Override
    public void allowInstalls() {
        Intent i = Updater.allowInstalls(this);
        if (i == null) return;
        try {
            startActivity(i);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, R.string.su_allow_adb, Toast.LENGTH_LONG).show();
        }
    }

    /**
     * The latest release's notes in a glass panel over the page, formatted: headings, bullets, bold and code. Up and
     * Down scroll them; OK or Back closes them.
     */
    @Override
    public void showReleaseNotes() {
        Updates.Release r = state != null ? state.update.latest : null;
        if (r == null || notesOpen) return;
        List<ReleaseNotes.Block> blocks = ReleaseNotes.parse(r.notes);
        if (blocks.isEmpty()) return;
        notesRow = focusedIndex();
        notesOpen = true;
        notes.animate().cancel();
        notes.removeAllViews();

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        int pad = m.px(28), width = m.px(600);
        panel.setPadding(pad, m.px(24), pad, m.px(24));
        LiquidGlassDrawable glass = new LiquidGlassDrawable(panel, m.px(28));
        glass.painter.setLarge(true);
        glass.painter.setFrosted(true);
        panel.setBackground(glass);
        panel.setElevation(m.px(12));

        TextView heading = HomeText.line(this, HomeText.Role.PAGE_TITLE, m);
        heading.setText(getString(R.string.su_notes_title, r.version));
        LinearLayout.LayoutParams hl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        hl.bottomMargin = m.px(16);
        panel.addView(heading, hl);

        TextView body = HomeText.make(this, HomeText.Role.ROW, m);
        body.setTypeface(HomeText.font(this, R.font.inter_regular));
        body.setLineSpacing(0, 1.25f);
        body.setText(formatNotes(blocks));
        ScrollView text = new ScrollView(this);
        text.setVerticalScrollBarEnabled(false);
        text.setFocusable(true);
        text.addView(body, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        body.measure(View.MeasureSpec.makeMeasureSpec(width - 2 * pad, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int most = m.screenH - m.px(200);
        panel.addView(text, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                Math.min(body.getMeasuredHeight(), most)));
        int step = m.px(60);
        text.setOnKeyListener((v, code, e) -> {
            boolean down = e.getAction() == KeyEvent.ACTION_DOWN;
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_UP:
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    if (down) text.smoothScrollBy(0, code == KeyEvent.KEYCODE_DPAD_UP ? -step : step);
                    return true;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                    if (!down) closeReleaseNotes();
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    return true;
                default:
                    return false;
            }
        });

        notes.addView(panel, new FrameLayout.LayoutParams(width, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        notes.setAlpha(0f);
        notes.setVisibility(View.VISIBLE);
        Motion.fade(notes, 1f, 200);
        panel.post(glass::adaptShadow);
        text.requestFocus();
    }

    private void closeReleaseNotes() {
        if (!notesOpen) return;
        notesOpen = false;
        View row = list.getChildAt(Math.max(0, Math.min(list.getChildCount() - 1, notesRow)));
        if (row != null) row.requestFocus();
        Motion.fade(notes, 0f, 160, () -> {
            if (notesOpen) return;
            notes.removeAllViews();
            notes.setVisibility(View.GONE);
        });
    }

    /** The notes as styled text: a heading bold and larger, a bullet with its dot, bold and code runs. */
    private CharSequence formatNotes(List<ReleaseNotes.Block> blocks) {
        SpannableStringBuilder b = new SpannableStringBuilder();
        Typeface semibold = HomeText.font(this, R.font.inter_semibold);
        int headingPx = Math.round(HomeText.size(HomeText.Role.ROW, m) * 1.2f);
        ReleaseNotes.Kind last = null;
        for (ReleaseNotes.Block block : blocks) {
            if (last != null) {
                b.append(last == ReleaseNotes.Kind.BULLET && block.kind == ReleaseNotes.Kind.BULLET ? "\n" : "\n\n");
            }
            int start = b.length();
            for (ReleaseNotes.Run run : block.runs) {
                int s = b.length();
                b.append(run.text);
                if (run.code) b.setSpan(new TypefaceSpan("monospace"), s, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                else if (run.bold) b.setSpan(new FontSpan(semibold), s, b.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            int end = b.length();
            if (block.kind == ReleaseNotes.Kind.HEADING) {
                b.setSpan(new FontSpan(semibold), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                b.setSpan(new AbsoluteSizeSpan(headingPx), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            } else if (block.kind == ReleaseNotes.Kind.BULLET) {
                b.setSpan(new BulletSpan(m.px(10), HomeStyle.TEXT), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            }
            last = block.kind;
        }
        return b;
    }

    /** One of the app's fonts for a stretch of text; {@code TypefaceSpan} takes a Typeface only from SDK 28. */
    private static final class FontSpan extends MetricAffectingSpan {
        private final Typeface font;

        FontSpan(Typeface font) {
            this.font = font;
        }

        @Override
        public void updateDrawState(TextPaint p) {
            p.setTypeface(font);
        }

        @Override
        public void updateMeasureState(TextPaint p) {
            p.setTypeface(font);
        }
    }

    /** What Android's installer says: show its confirmation, or how the install ended. */
    @SuppressWarnings("deprecation")
    private void installerStatus(Intent intent) {
        if (intent == null || !Updater.ACTION_STATUS.equals(intent.getAction()) || state == null) return;
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        HomeSettings.UpdateState u = state.update;
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = Build.VERSION.SDK_INT >= 33 ? intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class)
                    : intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm == null) {
                showUpdate(u.with(HomeSettings.UpdateState.Status.FAILED, 0, R.string.su_install_failed));
                return;
            }
            try {
                startActivity(confirm);
                showUpdate(u.with(HomeSettings.UpdateState.Status.INSTALLING, 100, 0));
            } catch (ActivityNotFoundException | SecurityException e) {
                showUpdate(u.with(HomeSettings.UpdateState.Status.FAILED, 0, R.string.su_install_failed));
            }
        } else if (status == PackageInstaller.STATUS_SUCCESS) {
            showUpdate(u.with(HomeSettings.UpdateState.Status.IDLE, 0, 0));
        } else {
            int why = status == PackageInstaller.STATUS_FAILURE_ABORTED ? R.string.su_install_cancelled
                    : R.string.su_install_failed;
            showUpdate(u.with(HomeSettings.UpdateState.Status.FAILED, 0, why));
        }
    }

    private void showUpdate(HomeSettings.UpdateState u) {
        if (isDestroyed() || state == null) return;
        state = state.withUpdate(u);
        String top = top();
        boolean shows = top.equals(HomeSettings.UPDATE) || top.equals(HomeSettings.ABOUT)
                || top.equals(HomeSettings.ROOT);
        if (shows && field == null) render(0, focusedIndex());
    }

    /** Software Update as storage and the TV have it, at {@code now}'s status. Off the main thread. */
    private HomeSettings.UpdateState updateState(HomeSettings.UpdateState now) {
        long at = UpdateCheck.checkedAt(this);
        String checked = at > 0 ? DateUtils.formatDateTime(this, at,
                DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_ABBREV_MONTH) : null;
        return new HomeSettings.UpdateState(UpdateCheck.installed(this), UpdateCheck.installedCode(this),
                UpdateCheck.latest(this), checked, Updater.canInstall(this), Updater.allowInstalls(this) != null,
                githubQr(), now.status, now.percent, now.error);
    }

    /** The project page's QR code as a picture in the cache, made once; null when it can't be written. */
    private File githubQr() {
        File dir = new File(getCacheDir(), "qr");
        File png = new File(dir, "github.png");
        if (png.isFile()) return png;
        if (!dir.isDirectory() && !dir.mkdirs()) return null;
        QrCode q = QrCode.encode(Updates.PROJECT);
        int scale = 8, side = q.side(scale);
        Bitmap b = Bitmap.createBitmap(q.pixels(scale), side, side, Bitmap.Config.ARGB_8888);
        File part = new File(dir, "github.png.part");
        try (FileOutputStream out = new FileOutputStream(part)) {
            if (!b.compress(Bitmap.CompressFormat.PNG, 100, out)) return null;
        } catch (IOException e) {
            return null;
        } finally {
            b.recycle();
        }
        return part.renameTo(png) ? png : null;
    }

    /** The photo sources with an access key. Off the main thread. */
    private Set<String> keyed() {
        Set<String> out = new HashSet<>();
        for (PhotoSource s : PhotoSources.ALL) if (s.needsKey() && PhotoSources.key(this, s) != null) out.add(s.id());
        return out;
    }

    /** The connectors signed in to their account, each with the account's name. Off the main thread. */
    private Map<String, String> accounts() {
        Map<String, String> out = new HashMap<>();
        for (ShelfConnector c : Connectors.ALL) {
            ShelfAccount a = c.account();
            if (a == null || !a.signedIn(this)) continue;
            String user = a.user(this);
            out.put(c.id(), user != null ? user : "");
        }
        return out;
    }

    private static ShelfAccount account(String id) {
        ShelfConnector c = Connectors.byId(Connectors.ALL, id);
        return c != null ? c.account() : null;
    }

    // ---- sign-in --------------------------------------------------------------------------------

    /** Starts a sign-in when its page is on top and none runs for it, and stops one whose page is gone. */
    private void syncSignIn() {
        String top = top();
        String id = top.startsWith(HomeSettings.SIGN_IN) ? top.substring(HomeSettings.SIGN_IN.length()) : null;
        HomeSettings.SignIn si = state.signIn;
        if (id != null && !state.accounts.containsKey(id)) {
            if (si == null || !si.connector.equals(id)) beginSignIn(id);
        } else if (si != null) {
            stopSignIn();
        }
    }

    /** Asks for a new code and its QR code; the page shows Getting a Code until they come. */
    private void beginSignIn(String id) {
        stopSignIn();
        ShelfAccount a = account(id);
        if (a == null || state == null) return;
        int generation = signInGeneration;
        state = state.withSignIn(new HomeSettings.SignIn(id, HomeSettings.SignIn.Status.STARTING, null, null, null));
        File dir = new File(getCacheDir(), "signin");
        net.execute(() -> {
            Http http = new Http(this);
            ShelfAccount.Code code;
            try {
                code = a.start(this, http);
            } catch (IOException e) {
                main.post(() -> showSignIn(generation, id, HomeSettings.SignIn.Status.FAILED, null));
                return;
            }
            File qr = null;
            File[] old = dir.listFiles();
            if (old != null) for (File f : old) if (!f.delete()) f.deleteOnExit();
            if (dir.isDirectory() || dir.mkdirs()) {
                File to = new File(dir, "qr-" + generation + ".png");
                try {
                    http.download(code.qrUrl, to);
                    qr = to;
                } catch (IOException ignored) {
                    // The code is still there to type.
                }
            }
            File picture = qr;
            main.post(() -> {
                if (generation != signInGeneration || isDestroyed()) return;
                signInCode = code;
                signInStarted = SystemClock.elapsedRealtime();
                signInFailures = 0;
                state = state.withSignIn(new HomeSettings.SignIn(id, HomeSettings.SignIn.Status.WAITING, code.code,
                        code.link, picture));
                renderSignIn(id);
                main.postDelayed(checkSignIn, SIGN_IN_CHECK_MS);
            });
        });
    }

    /** Asks once whether the code was approved, then again in a few seconds until it gives up. */
    private void checkSignIn() {
        HomeSettings.SignIn si = state != null ? state.signIn : null;
        ShelfAccount.Code code = signInCode;
        if (si == null || code == null) return;
        String id = si.connector;
        if (SystemClock.elapsedRealtime() - signInStarted > SIGN_IN_MAX_MS) {
            showSignIn(signInGeneration, id, HomeSettings.SignIn.Status.EXPIRED, null);
            return;
        }
        ShelfAccount a = account(id);
        if (a == null) return;
        int generation = signInGeneration;
        net.execute(() -> {
            boolean done;
            try {
                done = a.check(this, new Http(this), code);
            } catch (ShelfAccount.CodeRefused e) {
                main.post(() -> showSignIn(generation, id, HomeSettings.SignIn.Status.EXPIRED, null));
                return;
            } catch (IOException e) {
                main.post(() -> {
                    if (generation != signInGeneration || isDestroyed()) return;
                    if (++signInFailures >= SIGN_IN_FAILURES) {
                        showSignIn(generation, id, HomeSettings.SignIn.Status.FAILED, null);
                    } else {
                        main.postDelayed(checkSignIn, SIGN_IN_CHECK_MS);
                    }
                });
                return;
            }
            main.post(() -> {
                if (generation != signInGeneration || isDestroyed()) return;
                signInFailures = 0;
                if (!done) {
                    main.postDelayed(checkSignIn, SIGN_IN_CHECK_MS);
                    return;
                }
                stopSignIn();
                // Signed in: reading the account again closes the sign-in page, back to the account's.
                write(() -> true);
            });
        });
    }

    /** Ends the sign-in at {@code status}, keeping no code to check. */
    private void showSignIn(int generation, String id, HomeSettings.SignIn.Status status, File qr) {
        if (generation != signInGeneration || isDestroyed() || state == null) return;
        main.removeCallbacks(checkSignIn);
        signInCode = null;
        state = state.withSignIn(new HomeSettings.SignIn(id, status, null, null, qr));
        renderSignIn(id);
    }

    private void renderSignIn(String id) {
        if (top().equals(HomeSettings.SIGN_IN + id) && field == null) render(0, focusedIndex());
    }

    private void stopSignIn() {
        signInGeneration++;
        main.removeCallbacks(checkSignIn);
        signInCode = null;
        if (state != null && state.signIn != null) state = state.withSignIn(null);
    }

    @Override
    public void startScreensaver() {
        SystemIntents.startScreensaver(this);
    }

    @Override
    public void back() {
        if (stack.size() <= 1) {
            if (Setup.isSetup(top())) Setup.markDone(this);
            finish();
            Motion.fade(this);
            return;
        }
        stack.remove(stack.size() - 1);
        render(-1, focusStack.remove(focusStack.size() - 1));
    }

    /** Opened from Home, back to Home; from Set Up Again, back to the page it was chosen on. */
    @Override
    public void finishSetup() {
        Setup.markDone(this);
        int at = 0;
        while (at < stack.size() && !Setup.isSetup(stack.get(at))) at++;
        if (at == 0 || at == stack.size()) {
            finish();
            Motion.fade(this);
            return;
        }
        int focus = focusStack.get(at - 1);
        stack.subList(at, stack.size()).clear();
        focusStack.subList(at - 1, focusStack.size()).clear();
        render(-1, focus);
    }

    /** Runs a change on the writer thread, then shows the page again with what was saved. */
    private void write(BooleanSupplier change) {
        HomeSettings.IO.execute(() -> {
            boolean ok = change.getAsBoolean();
            Config cfg = Config.load(this);
            Set<String> hidden = Apps.hidden(this, cfg);
            Set<String> keyed = keyed();
            Map<String, String> accounts = accounts();
            HomeSettings.UpdateState update = updateState(HomeSettings.UpdateState.NONE);
            boolean askedListings = asked(ASKED_TV_LISTINGS), askedLocation = asked(ASKED_LOCATION);
            HomeSettings.LiveTvState.Access nowPlaying = nowPlayingAccess();
            main.post(() -> {
                if (isDestroyed()) return;
                Performance.apply(this, cfg);
                HomeSettings.UpdateState now = state != null ? state.update : HomeSettings.UpdateState.NONE;
                HomeSettings.LiveTvState liveTv = state != null ? state.liveTv : HomeSettings.LiveTvState.NONE;
                state = new HomeSettings.State(cfg, names, hidden, keyed, Performance.device(this), accounts,
                        state != null ? state.signIn : null, update.with(now.status, now.percent, now.error),
                        liveTv.withAccess(access(TvGuide.PERMISSION, askedListings)), access(LOCATION, askedLocation),
                        nowPlaying);
                if (!ok) Toast.makeText(this, R.string.hs_save_failed, Toast.LENGTH_SHORT).show();
                if (field == null) render(0, focusedIndex());
            });
        });
    }

    // ---- HomeSettings.Strings -------------------------------------------------------------------

    @Override
    public String get(int res, Object... args) {
        return args.length == 0 ? getString(res) : getString(res, args);
    }

    @Override
    public String plural(int res, int count) {
        return getResources().getQuantityString(res, count, count);
    }
}

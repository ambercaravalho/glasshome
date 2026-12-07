package io.github.ambercaravalho.glasshome;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.util.AtomicFile;
import android.util.TypedValue;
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

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * Home Settings, full screen like tvOS Settings: the page's picture and the focused row's description on the left,
 * its rows on the right. Pages come from {@link HomeSettings}; each opens on top of the last and Back returns.
 */
public class SettingsActivity extends Activity implements HomeSettings.Host, HomeSettings.Strings {
    /** A package: open straight on that app's page. */
    static final String EXTRA_APP = "app";
    private static final int SCRIM = 0x99000000, ABOUT = 0xB3FFFFFF, HINT = 0xFF8E8E93;
    private static final long SLIDE_MS = 320;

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

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        m = new HomeMetrics(getResources());
        setContentView(build(this));
        stack.add(HomeSettings.ROOT);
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
            main.post(() -> {
                if (isDestroyed()) return;
                names = n;
                state = new HomeSettings.State(cfg, names, hidden, keyed);
                if (app != null) focusStack.set(1, Math.max(0, appIndex(app)));
                render(0, -1);
            });
        });
    }

    @Override
    protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        back();
    }

    // ---- layout ---------------------------------------------------------------------------------

    private View build(Context ctx) {
        FrameLayout root = new FrameLayout(ctx);
        ImageView backdrop = new ImageView(ctx);
        backdrop.setScaleType(ImageView.ScaleType.FIT_XY);
        GlassBackdrop.Layers layers = GlassBackdrop.get(GlassBackdrop.WALLPAPER);
        Bitmap blurred = layers != null ? layers.blurred : null;
        if (blurred != null) backdrop.setImageBitmap(blurred);
        root.addView(backdrop, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        View scrim = new View(ctx);
        scrim.setBackgroundColor(SCRIM);
        root.addView(scrim, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        title = text(ctx, 26, R.font.inter_semibold, 0xFFFFFFFF);
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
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
        about = text(ctx, 13, R.font.inter_regular, ABOUT);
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
        return root;
    }

    private TextView text(Context ctx, float size, int font, int color) {
        TextView t = new TextView(ctx);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, m.px(size));
        t.setTypeface(font(font));
        t.setTextColor(color);
        t.setIncludeFontPadding(false);
        return t;
    }

    private Typeface font(int res) {
        return getResources().getFont(res);
    }

    // ---- pages ----------------------------------------------------------------------------------

    /**
     * Shows the top page: sliding in from the right ({@code direction} 1), the left (-1) or in place (0), with
     * row {@code focus} focused, or with -1 the checked or first one.
     */
    private void render(int direction, int focus) {
        if (state == null) return;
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
        if (!samePage) showPicture(p);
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

        int n = list.getChildCount();
        if (n == 0) return;
        if (focus < 0) {
            focus = 0;
            for (int i = 0; i < p.items.size(); i++) {
                if (p.items.get(i).checked) focus = first + i;
            }
        }
        View target = list.getChildAt(Math.max(0, Math.min(n - 1, focus)));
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
            v.animate().translationX(0).alpha(1f).setDuration(SLIDE_MS).setInterpolator(MainActivity.EASE).start();
        }
    }

    private void showPicture(SettingsPage p) {
        int generation = ++pictureGeneration;
        if (p.icon != 0) {
            picture.setImageResource(p.icon);
            picture.setImageTintList(ColorStateList.valueOf(0xFFFFFFFF));
            return;
        }
        picture.setImageDrawable(null);
        picture.setImageTintList(null);
        if (p.appIcon == null) return;
        String pkg = p.appIcon;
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
        LinearLayout row = rowFrame();
        ColorStateList ink = getColorStateList(R.color.glass_ink);
        TextView t = text(this, 15, R.font.inter_medium, 0);
        t.setTextColor(ink);
        t.setText(item.title);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setDuplicateParentStateEnabled(true);
        row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (item.value != null) {
            TextView v = text(this, 15, R.font.inter_regular, 0);
            v.setTextColor(ink);
            v.setAlpha(0.7f);
            v.setText(item.value);
            v.setSingleLine(true);
            v.setEllipsize(TextUtils.TruncateAt.END);
            v.setMaxWidth(m.px(170));
            v.setDuplicateParentStateEnabled(true);
            LinearLayout.LayoutParams vl = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            vl.leftMargin = m.px(16);
            row.addView(v, vl);
        }
        if (item.checked) {
            ImageView check = new ImageView(this);
            check.setImageResource(R.drawable.ic_check);
            check.setImageTintList(ink);
            check.setDuplicateParentStateEnabled(true);
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(m.px(16), m.px(16));
            cl.leftMargin = m.px(16);
            row.addView(check, cl);
        }
        row.setOnFocusChangeListener((v, has) -> {
            if (has) about.setText(item.description != null ? item.description : page.description);
        });
        row.setOnClickListener(v -> {
            switch (item.kind) {
                case LINK:
                case CHOICE:
                case TEXT:
                    open(item.target);
                    break;
                default:
                    if (item.action != null) item.action.run();
                    break;
            }
        });
        return row;
    }

    private LinearLayout rowFrame() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(m.px(18), 0, m.px(18), 0);
        row.setMinimumHeight(m.px(40));
        row.setFocusable(true);
        row.setClickable(true);
        row.setBackground(new VibrantFill(m.px(10), 0, ControlCenter.FILL_FOCUSED));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, m.px(40));
        lp.bottomMargin = m.px(4);
        row.setLayoutParams(lp);
        return row;
    }

    private View field(SettingsPage.TextField f) {
        EditText e = new EditText(this);
        e.setTextSize(TypedValue.COMPLEX_UNIT_PX, m.px(15));
        e.setTypeface(font(R.font.inter_medium));
        e.setTextColor(getColorStateList(R.color.glass_ink));
        e.setHintTextColor(HINT);
        e.setHint(f.hint);
        e.setText(f.initial);
        e.setSelection(e.getText().length());
        e.setSingleLine(true);
        e.setInputType(f.code
                ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        e.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        e.setPadding(m.px(18), 0, m.px(18), 0);
        e.setGravity(Gravity.CENTER_VERTICAL);
        e.setBackground(new VibrantFill(m.px(10), ControlCenter.FILL, ControlCenter.FILL_FOCUSED));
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
            return PhotoSources.clearKeys(this);
        });
    }

    /** The photo sources with an access key. Off the main thread. */
    private Set<String> keyed() {
        Set<String> out = new HashSet<>();
        for (PhotoSource s : PhotoSources.ALL) if (s.needsKey() && PhotoSources.key(this, s) != null) out.add(s.id());
        return out;
    }

    @Override
    public void startScreensaver() {
        try {
            startActivity(new Intent(this, AerialActivity.class));
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        } catch (RuntimeException e) {
            Toast.makeText(this, R.string.not_available, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void back() {
        if (stack.size() <= 1) {
            finish();
            if (Motion.on()) overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            return;
        }
        stack.remove(stack.size() - 1);
        render(-1, focusStack.remove(focusStack.size() - 1));
    }

    /** Runs a change on the writer thread, then shows the page again with what was saved. */
    private void write(BooleanSupplier change) {
        HomeSettings.IO.execute(() -> {
            boolean ok = change.getAsBoolean();
            Config cfg = Config.load(this);
            Set<String> hidden = Apps.hidden(this, cfg);
            Set<String> keyed = keyed();
            main.post(() -> {
                if (isDestroyed()) return;
                state = new HomeSettings.State(cfg, names, hidden, keyed);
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

package io.github.ambercaravalho.glasshome;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.dynamicanimation.animation.DynamicAnimation;
import androidx.dynamicanimation.animation.SpringAnimation;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The Top Shelf's row of content above the platter, tvOS's sectioned shelf: each section's cards one after another,
 * its title over the first. Cards are {@link AppCardView}s, so they focus as the apps do; the focused one is named
 * under it, and its neighbours slide apart to make room for it. Sizes come from {@link ShelfLayout}. Up, Down and
 * Back leave the row through {@link Host}.
 */
final class ShelfRow {
    /** How long the row takes to open or close. */
    static final long OPEN_MS = 420;
    /** How long the cards take to fade out once focus moves to an app without them. */
    private static final long CLEAR_MS = 300;

    interface Host {
        void itemFocused(ShelfItem item);

        void itemChosen(ShelfItem item);

        /** Up or Down out of the row; {@code rightHalf} is where the focused card sits. */
        void leave(int keyCode, boolean rightHalf);
    }

    private final RecyclerView view;
    private final HomeMetrics m;
    private final Host host;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService decoder = Executors.newSingleThreadExecutor();
    /** Card pictures, as much as a sixteenth of the app's memory holds. */
    private final LruCache<String, Bitmap> pictures;
    private final Adapter adapter = new Adapter();
    private List<ShelfItem> items = Collections.emptyList();
    /** The section title shown over each item, or null where the item doesn't start a section. */
    private List<String> labels = Collections.emptyList();
    private String pkg;
    private ShelfContent content;
    private int current;
    private boolean released;
    private final LinearLayoutManager layout;
    /** How tall the row is now, a poster's height: {@link HomeMetrics#shelfCardH}, its open height, or between. */
    private int cardH;
    /** The share of the row's height its tallest card takes, which sets how far it is lowered. */
    private float tallest = ShelfLayout.POSTER;
    /** How far the row is moved from its closed place, before it is lowered for its tallest card. */
    private float baseY;
    private boolean open;
    private ValueAnimator sizing;
    /** The widest a section title runs before it is cut short. */
    private final int titleW;

    ShelfRow(RecyclerView view, HomeMetrics m, Host host) {
        this.view = view;
        this.m = m;
        this.titleW = m.px(320);
        this.host = host;
        this.cardH = m.shelfCardH;
        int budget = Performance.cacheBytes(Performance.device(view.getContext()).memoryClassMb, 16);
        this.pictures = new LruCache<String, Bitmap>(budget) {
            @Override
            protected int sizeOf(String key, Bitmap b) {
                return b.getAllocationByteCount();
            }
        };
        layout = new LinearLayoutManager(view.getContext(), RecyclerView.HORIZONTAL, false) {
            @Override
            public boolean requestChildRectangleOnScreen(@NonNull RecyclerView parent, @NonNull View child,
                    @NonNull Rect rect, boolean immediate, boolean focusedChildVisible) {
                int pos = parent.getChildAdapterPosition(child);
                if (!child.isFocused() || pos == RecyclerView.NO_POSITION || pos >= items.size()) {
                    return super.requestChildRectangleOnScreen(parent, child, rect, immediate, focusedChildVisible);
                }
                int dx = keep(pos, child.getLeft() + m.shelfGap / 2);
                if (dx == 0) return false;
                if (immediate || !Motion.on()) parent.scrollBy(dx, 0);
                else parent.smoothScrollBy(dx, 0);
                return true;
            }
        };
        view.setLayoutManager(layout);
        view.setItemAnimator(null);
        view.setHasFixedSize(true);
        view.addOnChildAttachStateChangeListener(new RecyclerView.OnChildAttachStateChangeListener() {
            @Override
            public void onChildViewAttachedToWindow(@NonNull View child) {
                RecyclerView.ViewHolder h = view.getChildViewHolder(child);
                if (!(h instanceof Cell)) return;
                Cell c = (Cell) h;
                // A cell back from the view cache or a prefetch isn't bound again, so it may be sized for another
                // row height.
                if (c.item != null) c.size(c.item);
                c.part(partFor(view.getChildAdapterPosition(child)), false);
                c.placeTitle(focusedCell(), false);
            }

            @Override
            public void onChildViewDetachedFromWindow(@NonNull View child) {
            }
        });
        view.setPadding(m.sideMargin + m.platterPad - m.shelfGap / 2, 0, m.sideMargin + m.platterPad, 0);
        view.setAdapter(adapter);
        view.setVisibility(View.GONE);
    }

    /** The package the row shows content for, or null when it is empty. */
    String pkg() {
        return pkg;
    }

    boolean showing() {
        return pkg != null && !items.isEmpty();
    }

    /** The card focused last, whose picture fills the screen; null when the row is empty. */
    ShelfItem current() {
        return showing() ? items.get(current) : null;
    }

    boolean hasFocus() {
        return view.hasFocus();
    }

    /**
     * {@code pkg}'s content, from its first card; the same content again keeps the card focused last. A row that
     * wasn't showing {@code pkg} fades in with the backdrop behind it, after {@link TopShelf#SETTLE_MS} over
     * {@link TopShelf#FADE_MS}.
     */
    void show(String pkg, ShelfContent content) {
        if (pkg.equals(this.pkg) && content == this.content) return;
        boolean focused = view.hasFocus();
        boolean fresh = !pkg.equals(this.pkg) || view.getVisibility() != View.VISIBLE;
        int before = items.size();
        this.pkg = pkg;
        this.content = content;
        items = content.items();
        List<String> l = new ArrayList<>();
        for (ShelfSection s : content.sections) {
            for (int i = 0; i < s.items.size(); i++) l.add(i == 0 ? s.title : null);
        }
        labels = l;
        current = 0;
        tallest = ShelfLayout.tallest(items);
        view.setTranslationY(baseY + ShelfLayout.drop(tallest, cardH));
        replaced(before);
        view.scrollToPosition(0);
        view.setVisibility(View.VISIBLE);
        if (fresh && !focused) {
            view.animate().cancel();
            view.setAlpha(0f);
            if (Motion.on()) {
                view.animate().alpha(1f).setStartDelay(TopShelf.SETTLE_MS).setDuration(TopShelf.FADE_MS)
                        .withLayer().start();
            } else {
                view.setAlpha(1f);
            }
        }
        if (focused) view.post(this::focus);
    }

    /** Empties the row: at once while it has focus, else its cards fade out first. */
    void clear() {
        if (open) {
            open = false;
            if (sizing != null) sizing.cancel();
            size(m.shelfCardH, 0f, -1f);
        }
        pkg = null;
        content = null;
        current = 0;
        if (view.hasFocus() || view.getVisibility() != View.VISIBLE) {
            empty();
            return;
        }
        Motion.fadeLayer(view, 0f, CLEAR_MS, () -> {
            if (pkg == null) empty();
        });
    }

    private void empty() {
        int before = items.size();
        items = Collections.emptyList();
        labels = Collections.emptyList();
        replaced(before);
        view.setVisibility(View.GONE);
    }

    /** The items changed from {@code before} of them: the cards there are bound again, the rest added or removed. */
    private void replaced(int before) {
        int after = items.size(), same = Math.min(before, after);
        if (same > 0) adapter.notifyItemRangeChanged(0, same);
        if (after > before) adapter.notifyItemRangeInserted(before, after - before);
        else if (before > after) adapter.notifyItemRangeRemoved(after, before - after);
    }

    /** Focuses the card focused last; false when there is nothing to focus. */
    boolean focus() {
        if (!showing()) return false;
        RecyclerView.ViewHolder h = view.findViewHolderForAdapterPosition(current);
        if (h != null) return h.itemView.requestFocus();
        view.scrollToPosition(current);
        view.post(() -> {
            RecyclerView.ViewHolder later = view.findViewHolderForAdapterPosition(current);
            if (later != null) later.itemView.requestFocus();
        });
        return true;
    }

    /** Shown while the grid is on its top row, like the Top Shelf title; gone under the lower rows. */
    void setAlphaFor(int gridRow) {
        view.animate().cancel();
        if (pkg == null) empty();
        view.setAlpha(gridRow == 0 ? 1f : 0f);
    }

    void animateAlphaFor(int gridRow, long durationMs) {
        if (pkg == null) {
            view.animate().cancel();
            empty();
        }
        Motion.fadeLayer(view, gridRow == 0 ? 1f : 0f, durationMs, null);
    }

    /**
     * Opens the row, tvOS's Top Shelf once focus moves up into it: the row grows to
     * {@link HomeMetrics#shelfCardHOpen} and moves up to {@link HomeMetrics#shelfLabelTopOpen}, over
     * {@link #OPEN_MS}, the focused card staying where it is across the screen. Closed, it goes back.
     */
    void setOpen(boolean open) {
        if (open == this.open) return;
        this.open = open;
        if (sizing != null) sizing.cancel();
        int fromH = cardH, toH = open ? m.shelfCardHOpen : m.shelfCardH;
        float fromY = baseY, toY = open ? m.shelfLabelTopOpen - m.shelfLabelTop : 0f;
        RecyclerView.ViewHolder h = showing() ? view.findViewHolderForAdapterPosition(current) : null;
        float anchor = h == null ? -1f : h.itemView.getLeft() + h.itemView.getWidth() / 2f;
        if (!Motion.on() || h == null) {
            size(toH, toY, anchor);
            return;
        }
        sizing = ValueAnimator.ofFloat(0f, 1f);
        sizing.setDuration(OPEN_MS);
        sizing.setInterpolator(Motion.EASE);
        sizing.addUpdateListener(a -> {
            float t = (float) a.getAnimatedValue();
            size(Math.round(fromH + (toH - fromH) * t), fromY + (toY - fromY) * t, anchor);
        });
        sizing.start();
    }

    /**
     * The row {@code h} tall and moved {@code y} from its closed place, the focused card centred on {@code anchor} as
     * nearly as {@link #keep} allows.
     */
    private void size(int h, float y, float anchor) {
        cardH = h;
        baseY = y;
        view.setTranslationY(y + ShelfLayout.drop(tallest, h));
        for (int i = 0; i < view.getChildCount(); i++) {
            Cell c = (Cell) view.getChildViewHolder(view.getChildAt(i));
            if (c.item != null) c.size(c.item);
        }
        arrange();
        if (anchor < 0 || !showing()) return;
        int frameW = ShelfLayout.cardW(items.get(current).shape, h) + m.shelfGap;
        int frameLeft = Math.round(anchor - frameW / 2f);
        frameLeft -= keep(current, frameLeft + m.shelfGap / 2);
        view.stopScroll();
        layout.scrollToPositionWithOffset(current, current == 0 ? 0 : frameLeft - view.getPaddingLeft());
    }

    /**
     * How far to scroll so the card at {@code pos}, its left edge at {@code cardLeft}, stays inside the platter's
     * edges once grown, with {@link HomeMetrics#shelfPeek} of each neighbour it has past the gap beside it.
     */
    private int keep(int pos, int cardLeft) {
        int cardW = ShelfLayout.cardW(items.get(pos).shape, cardH), grow = ShelfLayout.growth(cardW);
        int peek = m.shelfGap + m.shelfPeek;
        return ShelfLayout.scrollBy(cardLeft - grow, cardLeft + cardW + grow, pos > 0 ? peek : 0,
                pos < items.size() - 1 ? peek : 0, m.sideMargin, view.getWidth() - m.sideMargin);
    }

    /** The focused card's cell, or null when focus isn't on a bound card. */
    private Cell focusedCell() {
        for (int i = 0; i < view.getChildCount(); i++) {
            if (!view.getChildAt(i).isFocused()) continue;
            Cell c = (Cell) view.getChildViewHolder(view.getChildAt(i));
            return c.item == null || c.getBindingAdapterPosition() == RecyclerView.NO_POSITION ? null : c;
        }
        return null;
    }

    /** How far the card at {@code pos} slides aside for the focused card: away from it by its growth, else 0. */
    private float partFor(int pos) {
        Cell f = focusedCell();
        if (f == null || pos == RecyclerView.NO_POSITION) return 0f;
        int at = f.getBindingAdapterPosition(), part = ShelfLayout.part(ShelfLayout.cardW(f.item.shape, cardH));
        return pos < at ? -part : pos > at ? part : 0f;
    }

    /**
     * Slides every card aside for the focused one, and moves every section title to rest above its card, or to rise
     * clear of the focused card while it is under it.
     */
    private void arrange() {
        Cell focused = focusedCell();
        for (int i = 0; i < view.getChildCount(); i++) {
            Cell c = (Cell) view.getChildViewHolder(view.getChildAt(i));
            c.part(partFor(c.getBindingAdapterPosition()), true);
            c.placeTitle(focused, true);
        }
    }

    /** Home is going away: stops decoding, and drops any picture that finishes afterwards. */
    void release() {
        released = true;
        if (sizing != null) sizing.cancel();
        main.removeCallbacksAndMessages(null);
        decoder.shutdownNow();
        pictures.evictAll();
    }

    /** Decoded for the open row's focused card of its shape, the largest the picture is drawn. */
    private void picture(Cell cell, ShelfItem item) {
        int w = Math.round(ShelfLayout.cardW(item.shape, m.shelfCardHOpen) * HomeMetrics.FOCUS_SCALE);
        int h = Math.round(ShelfLayout.cardH(item.shape, m.shelfCardHOpen) * HomeMetrics.FOCUS_SCALE);
        String key = item.image.key() + "\n" + w + "x" + h;
        Bitmap cached = pictures.get(key);
        if (cached != null) {
            cell.setPicture(cached);
            return;
        }
        Context ctx = view.getContext().getApplicationContext();
        decoder.execute(() -> {
            Bitmap b = Bitmaps.decodeSampled(() -> item.image.open(ctx), w, h);
            main.post(() -> {
                if (b == null || released) return;
                pictures.put(key, b);
                if (cell.item == item) cell.setPicture(b);
            });
        });
    }

    private final class Adapter extends RecyclerView.Adapter<Cell> {
        @Override
        public int getItemCount() {
            return items.size();
        }

        @NonNull
        @Override
        public Cell onCreateViewHolder(@NonNull ViewGroup parent, int type) {
            return new Cell(parent.getContext());
        }

        @Override
        public void onBindViewHolder(@NonNull Cell h, int pos) {
            h.bind(items.get(pos), labels.get(pos));
        }
    }

    private final class Cell extends CardCell {
        final TextView section;
        /** The section title's rise above its card, on the same spring as the card's focus. */
        private final SpringAnimation rise;
        /** The cell's slide aside for the focused card, on the same spring. */
        private final SpringAnimation slide;
        /** Where {@link #slide} is going. */
        private float partTo;
        /** How far below the row's top the card sits, so it ends where the row's tallest card does. */
        private int inset;
        private int radius = -1;
        ShelfItem item;

        Cell(Context ctx) {
            super(ctx, m, m.shelfLabelGap, 0, m.shelfCardH, m.px(300));
            section = HomeText.line(ctx, HomeText.Role.HEADING, m);
            section.setTextColor(HomeStyle.TEXT_SECONDARY);
            HomeText.shadow(section, HomeText.Shadow.SOFT, m);
            FrameLayout.LayoutParams sl = new FrameLayout.LayoutParams(titleW, ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.START);
            sl.leftMargin = m.shelfGap / 2;
            frame.addView(section, sl);
            float rest = m.shelfLabelGap - m.shelfLabelRest;
            section.setTranslationY(rest);
            rise = new SpringAnimation(section, DynamicAnimation.TRANSLATION_Y, rest);
            rise.getSpring().setStiffness(Motion.FOCUS_STIFFNESS).setDampingRatio(Motion.FOCUS_DAMPING);
            slide = new SpringAnimation(frame, DynamicAnimation.TRANSLATION_X, 0f);
            slide.getSpring().setStiffness(Motion.FOCUS_STIFFNESS).setDampingRatio(Motion.FOCUS_DAMPING);

            frame.setOnClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) host.itemChosen(items.get(pos));
            });
            frame.setOnKeyListener((v, code, e) -> e.getAction() == KeyEvent.ACTION_DOWN && onKey(code));
        }

        @Override
        void onFocusChanged(boolean has) {
            int pos = getBindingAdapterPosition();
            if (has && pos != RecyclerView.NO_POSITION) {
                current = pos;
                host.itemFocused(items.get(pos));
            }
            arrange();
        }

        /** Slides the cell {@code x} aside, or back with 0; at once unless {@code animate}. */
        void part(float x, boolean animate) {
            if (animate && Motion.on()) {
                if (x != partTo) slide.animateToFinalPosition(x);
            } else {
                slide.cancel();
                frame.setTranslationX(x);
            }
            partTo = x;
        }

        /**
         * The section title rests {@link HomeMetrics#shelfLabelRest} above the highest card under its text, its own
         * or a taller neighbour it runs over, and rises by the focused card's growth while that card is under it.
         */
        void placeTitle(Cell focused, boolean animate) {
            float y = m.shelfLabelGap - m.shelfLabelRest + clearance(focused);
            if (animate && Motion.on()) {
                rise.animateToFinalPosition(y);
            } else {
                rise.cancel();
                section.setTranslationY(y);
            }
        }

        /** How far below the row's top the title may rest: see {@link ShelfLayout#titleClearance}. */
        private int clearance(Cell focused) {
            if (section.getVisibility() != View.VISIBLE || item == null) return inset;
            float left = frame.getLeft() + partTo + m.shelfGap / 2f;
            float right = left + Math.min(section.getPaint().measureText(section.getText().toString()), titleW);
            List<int[]> under = new ArrayList<>();
            under.add(new int[] {inset, this == focused ? lift(this) : 0});
            for (int i = 0; i < view.getChildCount(); i++) {
                Cell c = (Cell) view.getChildViewHolder(view.getChildAt(i));
                if (c == this || c.item == null) continue;
                int cardW = ShelfLayout.cardW(c.item.shape, cardH);
                int grow = c == focused ? ShelfLayout.growth(cardW) : 0;
                float cardLeft = c.frame.getLeft() + c.partTo + m.shelfGap / 2f;
                if (right > cardLeft - grow && left < cardLeft + cardW + grow) {
                    under.add(new int[] {c.inset, c == focused ? lift(c) : 0});
                }
            }
            int[] insets = new int[under.size()], lifts = new int[under.size()];
            for (int i = 0; i < under.size(); i++) {
                insets[i] = under.get(i)[0];
                lifts[i] = under.get(i)[1];
            }
            return ShelfLayout.titleClearance(insets, lifts);
        }

        /** How far the focused {@code c}'s top rises as it grows. */
        private int lift(Cell c) {
            return ShelfLayout.growth(ShelfLayout.cardH(c.item.shape, cardH));
        }

        /** Sizes the card for {@code item}'s shape at the row's height now. */
        void size(ShelfItem item) {
            int w = ShelfLayout.cardW(item.shape, cardH), h = ShelfLayout.cardH(item.shape, cardH);
            inset = ShelfLayout.inset(item.shape, tallest, cardH);
            ViewGroup.LayoutParams fl = frame.getLayoutParams();
            if (fl instanceof RecyclerView.LayoutParams) {
                if (fl.width != w + m.shelfGap) {
                    fl.width = w + m.shelfGap;
                    frame.setLayoutParams(fl);
                }
            } else {
                frame.setLayoutParams(new RecyclerView.LayoutParams(w + m.shelfGap,
                        ViewGroup.LayoutParams.MATCH_PARENT));
            }
            resize(w, h, Math.max(m.px(200), Math.round(w * HomeMetrics.FOCUS_SCALE) + m.shelfGap), inset);
            int r = ShelfLayout.radius(w, h);
            if (r != radius) {
                radius = r;
                card.setRadius(r);
            }
        }

        void bind(ShelfItem item, String sectionTitle) {
            this.item = item;
            size(item);
            card.bind(null, null, item.title);
            section.setText(sectionTitle);
            section.setVisibility(sectionTitle == null ? View.INVISIBLE : View.VISIBLE);
            name.setText(item.subtitle == null ? item.title : item.title + "  \u00B7  " + item.subtitle);
            frame.setContentDescription(item.subtitle == null ? item.title : item.title + ", " + item.subtitle);
            settle();
            placeTitle(focusedCell(), false);
            picture(this, item);
        }

        void setPicture(Bitmap b) {
            card.bind(new BitmapDrawable(frame.getResources(), b), null, item.title);
        }

        private boolean onKey(int code) {
            int pos = getBindingAdapterPosition();
            if (pos == RecyclerView.NO_POSITION) return false;
            switch (code) {
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    return pos == 0;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    return pos == items.size() - 1;
                case KeyEvent.KEYCODE_DPAD_UP:
                case KeyEvent.KEYCODE_DPAD_DOWN: {
                    int[] at = new int[2];
                    frame.getLocationOnScreen(at);
                    host.leave(code, at[0] + frame.getWidth() / 2 > m.screenW / 2);
                    return true;
                }
                default:
                    return false;
            }
        }
    }
}

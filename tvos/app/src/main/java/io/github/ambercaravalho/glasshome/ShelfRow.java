package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.graphics.Bitmap;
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
 * under it. Up, Down and Back leave the row through {@link Host}.
 */
final class ShelfRow {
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

    ShelfRow(RecyclerView view, HomeMetrics m, Host host) {
        this.view = view;
        this.m = m;
        this.host = host;
        int budget = Performance.cacheBytes(Performance.device(view.getContext()).memoryClassMb, 16);
        this.pictures = new LruCache<String, Bitmap>(budget) {
            @Override
            protected int sizeOf(String key, Bitmap b) {
                return b.getAllocationByteCount();
            }
        };
        view.setLayoutManager(new LinearLayoutManager(view.getContext(), RecyclerView.HORIZONTAL, false));
        view.setItemAnimator(null);
        view.setHasFixedSize(true);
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

    /** {@code pkg}'s content, from its first card; the same content again keeps the card focused last. */
    void show(String pkg, ShelfContent content) {
        if (pkg.equals(this.pkg) && content == this.content) return;
        boolean focused = view.hasFocus();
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
        replaced(before);
        view.scrollToPosition(0);
        view.setVisibility(View.VISIBLE);
        if (focused) view.post(this::focus);
    }

    void clear() {
        int before = items.size();
        pkg = null;
        content = null;
        items = Collections.emptyList();
        labels = Collections.emptyList();
        current = 0;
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
        view.setAlpha(gridRow == 0 ? 1f : 0f);
    }

    void animateAlphaFor(int gridRow, long durationMs) {
        Motion.fadeLayer(view, gridRow == 0 ? 1f : 0f, durationMs, null);
    }

    /** Home is going away: stops decoding, and drops any picture that finishes afterwards. */
    void release() {
        released = true;
        main.removeCallbacksAndMessages(null);
        decoder.shutdownNow();
        pictures.evictAll();
    }

    private void picture(Cell cell, ShelfItem item) {
        int w = Math.round(m.shelfCardW(item.shape) * HomeMetrics.FOCUS_SCALE);
        int h = Math.round(m.shelfCardH * HomeMetrics.FOCUS_SCALE);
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
        ShelfItem item;

        Cell(Context ctx) {
            super(ctx, m, m.shelfRowTop - m.shelfLabelTop, 0, m.shelfCardH, m.px(300));
            section = HomeText.line(ctx, HomeText.Role.HEADING, m);
            section.setTextColor(HomeStyle.TEXT_SECONDARY);
            HomeText.shadow(section, HomeText.Shadow.SOFT, m);
            FrameLayout.LayoutParams sl = new FrameLayout.LayoutParams(m.px(320), ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.START);
            sl.leftMargin = m.shelfGap / 2;
            frame.addView(section, sl);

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
        }

        void bind(ShelfItem item, String sectionTitle) {
            this.item = item;
            int w = m.shelfCardW(item.shape);
            frame.setLayoutParams(new RecyclerView.LayoutParams(w + m.shelfGap, ViewGroup.LayoutParams.MATCH_PARENT));
            ViewGroup.LayoutParams cl = card.getLayoutParams();
            cl.width = w;
            card.setLayoutParams(cl);
            card.bind(null, null, item.title);
            section.setText(sectionTitle);
            section.setVisibility(sectionTitle == null ? View.INVISIBLE : View.VISIBLE);
            name.setText(item.subtitle == null ? item.title : item.title + "  \u00B7  " + item.subtitle);
            frame.setContentDescription(item.subtitle == null ? item.title : item.title + ", " + item.subtitle);
            settle();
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

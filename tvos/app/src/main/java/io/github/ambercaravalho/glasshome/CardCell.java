package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.recyclerview.widget.RecyclerView;

/**
 * One card in a row of cards, the app grid's or the Top Shelf's: the {@link AppCardView} and the name under it.
 * Focused, the card springs up and lifts above its neighbours, and the name fades in where {@link #showsName} says
 * so. Subclasses add what happens on focus, click and keys.
 */
class CardCell extends RecyclerView.ViewHolder {
    final FrameLayout frame;
    final AppCardView card;
    final TextView name;
    private final HomeMetrics m;
    private final int cardTop;

    /** A card {@code cardW} x {@code cardH} at {@code cardTop}, named in a {@code nameW} wide line under it. */
    CardCell(Context ctx, HomeMetrics m, int cardTop, int cardW, int cardH, int nameW) {
        super(new FrameLayout(ctx));
        this.m = m;
        this.cardTop = cardTop;
        frame = (FrameLayout) itemView;
        frame.setClipChildren(false);
        frame.setFocusable(true);

        card = new AppCardView(ctx, m);
        card.setRadius(m.iconRadius);
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(cardW, cardH, Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        cl.topMargin = cardTop;
        frame.addView(card, cl);

        name = HomeText.line(ctx, HomeText.Role.SMALL, m);
        name.setTextColor(HomeStyle.TEXT_LABEL);
        HomeText.shadow(name, HomeText.Shadow.SOFT, m);
        name.setGravity(Gravity.CENTER_HORIZONTAL);
        name.setAlpha(0f);
        FrameLayout.LayoutParams nl = new FrameLayout.LayoutParams(nameW, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        nl.topMargin = cardTop + m.labelTop(cardH);
        frame.addView(name, nl);

        frame.setOnFocusChangeListener((v, has) -> {
            card.setLifted(has, true);
            frame.setTranslationZ(has ? 1f : 0f);
            updateName(true);
            onFocusChanged(has);
        });
    }

    /** Makes the card {@code cardW} x {@code cardH}, with its name, {@code nameW} wide, moved to stay under it. */
    void resize(int cardW, int cardH, int nameW) {
        resize(cardW, cardH, nameW, 0);
    }

    /** As {@link #resize(int, int, int)}, with the card and its name {@code inset} lower than the cell's card top. */
    void resize(int cardW, int cardH, int nameW, int inset) {
        FrameLayout.LayoutParams cl = (FrameLayout.LayoutParams) card.getLayoutParams();
        FrameLayout.LayoutParams nl = (FrameLayout.LayoutParams) name.getLayoutParams();
        int top = cardTop + inset, nameTop = top + m.labelTop(cardH);
        if (cl.width == cardW && cl.height == cardH && cl.topMargin == top && nl.width == nameW
                && nl.topMargin == nameTop) {
            return;
        }
        cl.width = cardW;
        cl.height = cardH;
        cl.topMargin = top;
        card.setLayoutParams(cl);
        nl.width = nameW;
        nl.topMargin = nameTop;
        name.setLayoutParams(nl);
    }

    /** Whether the name shows now; by default whenever the card is focused. */
    boolean showsName() {
        return frame.isFocused();
    }

    void onFocusChanged(boolean has) {
    }

    /** Settles the card and its name after binding, without animating. */
    void settle() {
        card.setLifted(frame.isFocused(), false);
        updateName(false);
    }

    void updateName(boolean animate) {
        boolean show = showsName();
        Motion.fade(name, show ? 1f : 0f, !animate ? 0 : show ? Motion.NAME_IN_MS : Motion.NAME_OUT_MS);
    }
}

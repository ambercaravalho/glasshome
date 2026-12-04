package io.github.ambercaravalho.glasshome;

import android.content.Context;
import android.util.AttributeSet;
import android.view.FocusFinder;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;

/** Home's overlay layer for menus and Control Center: D-pad focus never leaves it, and Back closes what is open. */
public final class FocusTrap extends FrameLayout {
    private Runnable onBack;

    public FocusTrap(Context ctx) {
        super(ctx);
    }

    public FocusTrap(Context ctx, AttributeSet attrs) {
        super(ctx, attrs);
    }

    void setOnBack(Runnable r) {
        onBack = r;
    }

    Runnable getOnBack() {
        return onBack;
    }

    boolean isOpen() {
        return getVisibility() == VISIBLE && getChildCount() > 0;
    }

    @Override
    public View focusSearch(View focused, int direction) {
        View next = FocusFinder.getInstance().findNextFocus(this, focused, direction);
        return next != null ? next : focused;
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        if (code == KeyEvent.KEYCODE_BACK || code == KeyEvent.KEYCODE_ESCAPE) {
            if (event.getAction() == KeyEvent.ACTION_UP && onBack != null) onBack.run();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }
}

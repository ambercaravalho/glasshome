package io.github.ambercaravalho.glasshome;

import android.graphics.Canvas;
import android.graphics.RectF;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

/**
 * The smoky Liquid Glass platter behind the top row, full width less the side margins, scrolling away with the row.
 * Drawn under the cards, so a focused card grows out over its edge as on tvOS.
 */
final class PlatterDecoration extends RecyclerView.ItemDecoration {
    private final HomeMetrics m;
    private final LiquidGlassDrawable.Painter painter;
    private final RectF rect = new RectF();
    private final int[] location = new int[2];

    PlatterDecoration(HomeMetrics m, float density) {
        this.m = m;
        this.painter = new LiquidGlassDrawable.Painter(density, LiquidGlassDrawable.CLEAR);
    }

    @Override
    public void onDraw(@NonNull Canvas c, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        View first = null;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            int pos = parent.getChildAdapterPosition(child);
            if (pos >= 0 && pos < HomeMetrics.COLUMNS) {
                first = child;
                break;
            }
        }
        if (first == null) return;
        float top = first.getTop() + first.getTranslationY() - m.platterInsetV;
        if (top + m.rowPitch < 0) return;
        rect.set(m.sideMargin, top, parent.getWidth() - m.sideMargin, top + m.rowPitch);
        parent.getLocationOnScreen(location);
        float lum = painter.luminance(rect, location[0], location[1]);
        painter.drawShadow(c, rect, m.platterRadius, GlassRecipe.shadowAlpha(lum));
        painter.paint(c, rect, m.platterRadius, location[0], location[1], false);
    }
}

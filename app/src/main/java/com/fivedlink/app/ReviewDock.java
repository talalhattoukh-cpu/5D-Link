package com.fivedlink.app;

import static com.fivedlink.app.UiStyle.*;
import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** A centered action tray which keeps readable labels when font size increases. */
final class ReviewDock extends LinearLayout {
    private int columns = 1;
    private int actionWidth;
    private int actionHeight;
    private final int gap;

    ReviewDock(Context context) {
        super(context);
        gap = pixels(context, SPACE);
    }

    private List<View> actions() {
        List<View> visible = new ArrayList<>();
        for (int i = 0; i < getChildCount(); i++) {
            View child = getChildAt(i);
            if (child.getVisibility() != GONE) visible.add(child);
        }
        return visible;
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = Math.min(MeasureSpec.getSize(widthSpec), pixels(getContext(), 480));
        int inner = Math.max(1, width - getPaddingLeft() - getPaddingRight());
        List<View> visible = actions();
        int minimumWidth = pixels(getContext(), BUTTON_HEIGHT);
        actionHeight = pixels(getContext(), REVIEW_HEIGHT);
        for (View child : visible) {
            actionHeight = Math.max(actionHeight, child.getLayoutParams().height);
            if (child instanceof TextView) {
                TextView text = (TextView) child;
                for (String word : text.getText().toString().split("\\s+")) {
                    minimumWidth = Math.max(minimumWidth, (int) Math.ceil(text.getPaint().measureText(word))
                            + text.getPaddingLeft() + text.getPaddingRight());
                }
            }
        }
        columns = Math.max(1, Math.min(visible.size(), (inner + gap) / (minimumWidth + gap)));
        if (columns < visible.size() && visible.size() > 3) columns = Math.min(columns, 3);
        actionWidth = Math.max(1, (inner - (columns - 1) * gap) / columns);
        for (View child : visible) child.measure(MeasureSpec.makeMeasureSpec(actionWidth, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(actionHeight, MeasureSpec.EXACTLY));
        int rows = (visible.size() + columns - 1) / columns;
        int height = getPaddingTop() + getPaddingBottom() + rows * actionHeight + Math.max(0, rows - 1) * gap;
        setMeasuredDimension(width, resolveSize(height, heightSpec));
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        List<View> visible = actions();
        int inner = getWidth() - getPaddingLeft() - getPaddingRight();
        for (int index = 0; index < visible.size(); index += columns) {
            int count = Math.min(columns, visible.size() - index);
            int rowWidth = count * actionWidth + (count - 1) * gap;
            int x = getPaddingLeft() + (inner - rowWidth) / 2;
            int y = getPaddingTop() + (index / columns) * (actionHeight + gap);
            for (int column = 0; column < count; column++) {
                int position = getLayoutDirection() == LAYOUT_DIRECTION_RTL
                        ? getWidth() - getPaddingRight() - (x - getPaddingLeft()) - actionWidth : x;
                visible.get(index + column).layout(position, y, position + actionWidth, y + actionHeight);
                x += actionWidth + gap;
            }
        }
    }
}

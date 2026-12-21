package com.fivedlink.app;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.widget.Button;

/** Center compound icons together with their label, including icon-only arrows. */
final class CenteredButton extends Button {
    CenteredButton(Context context) { super(context); }

    @Override public void setText(CharSequence text, BufferType type) { super.setText(AppText.ui(getContext(),text),type); }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        Drawable[] icons = getCompoundDrawablesRelative();
        if (icons[1] != null && getLayout() != null) {
            int textHeight = TextUtils.isEmpty(getText()) ? 0 : getLayout().getHeight();
            int gap = textHeight == 0 ? 0 : getCompoundDrawablePadding();
            int content = icons[1].getBounds().height() + gap + textHeight;
            int padding = Math.max(0, (getHeight() - content) / 2);
            if (getPaddingTop() != padding || getPaddingBottom() != padding) {
                setPadding(getPaddingLeft(), padding, getPaddingRight(), padding);
            }
        } else if (TextUtils.isEmpty(getText()) && icons[0] != null) {
            int padding = Math.max(0, (getWidth() - icons[0].getBounds().width()) / 2);
            if (getPaddingLeft() != padding || getPaddingRight() != padding) {
                setPadding(padding, getPaddingTop(), padding, getPaddingBottom());
            }
        }
    }
}

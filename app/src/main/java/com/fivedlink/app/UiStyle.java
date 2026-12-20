package com.fivedlink.app;

import android.graphics.Typeface;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

final class UiStyle {
    static final int BLACK = 0xff101216;
    static final int GRAPHITE = 0xff191c22;
    static final int CONTROL = 0xff22262e;
    static final int BORDER = 0xff353b45;
    static final int WHITE = 0xfff4f5f7;
    static final int MUTED = 0xffb1b8c5;
    static final int DISABLED = 0xff858e9d;
    static final int RED = 0xffff6876;
    static final int RED_SURFACE = 0xff8e2637;
    static final int RED_BORDER = 0xffc44d5e;
    static final int GREEN = 0xff82d9b0;

    static final int SPACE_SMALL = 4;
    static final int SPACE = 8;
    static final int SECTION_GAP = 16;
    static final int PAGE_INSET = 16;
    static final int CARD_RADIUS = 16;
    static final int DOCK_RADIUS = 20;
    static final int CHIP_HEIGHT = 32;
    static final int REVIEW_HEIGHT = 72;
    static final int BODY_TEXT = 14;
    static final int SUBTITLE_TEXT = 16;
    static final int HERO_TEXT = 28;
    static final int BUTTON_HEIGHT = 48;
    static final int BUTTON_RADIUS = 12;
    static final int ACTION_TEXT = 14;
    static final int SMALL_TEXT = 12;
    static final int TITLE_TEXT = 20;
    static final Typeface BODY_FACE = Typeface.create("sans-serif", Typeface.NORMAL);
    static final Typeface MEDIUM_FACE = Typeface.create("sans-serif-medium", Typeface.NORMAL);

    static int pixels(Context context, float dp) {
        return Math.round(dp * context.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable shape(Context context, int fill, int border, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setStroke(pixels(context, 1), border);
        shape.setCornerRadius(pixels(context, radius));
        return shape;
    }

    static void text(TextView view, int size, int color, boolean medium) {
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(medium ? MEDIUM_FACE : BODY_FACE);
        view.setLineSpacing(pixels(view.getContext(), 2), 1f);
    }

    static void button(Button view, boolean primary) {
        Context context = view.getContext();
        text(view, ACTION_TEXT, WHITE, true);
        view.setAllCaps(false);
        view.setLetterSpacing(0);
        view.setIncludeFontPadding(false);
        view.setGravity(Gravity.CENTER);
        view.setMinWidth(pixels(context, BUTTON_HEIGHT));
        view.setMinimumWidth(pixels(context, BUTTON_HEIGHT));
        view.setMinimumHeight(pixels(context, BUTTON_HEIGHT));
        view.setPadding(pixels(context, 12), pixels(context, SPACE), pixels(context, 12), pixels(context, SPACE));
        view.setStateListAnimator(null);
        view.setTextColor(new ColorStateList(new int[][]{{-android.R.attr.state_enabled}, {}}, new int[]{DISABLED, WHITE}));
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x28ffffff),
                shape(context, primary ? RED_SURFACE : CONTROL, primary ? RED_BORDER : BORDER, BUTTON_RADIUS), null));
    }

    static void input(EditText view) {
        Context context = view.getContext();
        text(view, BODY_TEXT, WHITE, false);
        view.setHintTextColor(MUTED);
        view.setMinimumHeight(pixels(context, BUTTON_HEIGHT));
        view.setPadding(pixels(context, 12), pixels(context, SPACE), pixels(context, 12), pixels(context, SPACE));
        StateListDrawable background = new StateListDrawable();
        background.addState(new int[]{android.R.attr.state_focused}, shape(context, CONTROL, RED_BORDER, BUTTON_RADIUS));
        background.addState(new int[]{}, shape(context, CONTROL, BORDER, BUTTON_RADIUS));
        view.setBackground(background);
    }

    private UiStyle() { }
}

package com.fivedlink.app;

import static com.fivedlink.app.UiStyle.*;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public final class WelcomeActivity extends Activity {
    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        buildWelcome();
    }

    @Override
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        buildWelcome();
    }

    private void buildWelcome() {
        Configuration configuration = getResources().getConfiguration();
        boolean landscape = configuration.screenWidthDp >= 600
                && configuration.screenWidthDp > configuration.screenHeightDp;
        int alignment = landscape ? Gravity.START : Gravity.CENTER_HORIZONTAL;

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        root.setPadding(dp(24), dp(24), dp(24), dp(24));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        root.addView(scroll, new FrameLayout.LayoutParams(
                dp(Math.min(760, Math.max(1, configuration.screenWidthDp - 48))), -1, Gravity.CENTER));
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER);
        scroll.addView(content, new ScrollView.LayoutParams(-1, -2));

        int logoSize = landscape ? Math.min(280, configuration.screenHeightDp - 80)
                : Math.min(300, Math.min(configuration.screenWidthDp - 48,
                        Math.round(configuration.screenHeightDp * 0.42f)));
        logoSize = Math.max(96, logoSize);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.brand_logo);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setContentDescription("5D Link");
        content.addView(logo, new LinearLayout.LayoutParams(dp(logoSize), dp(logoSize)));

        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setGravity(alignment);
        LinearLayout.LayoutParams detailsLayout = new LinearLayout.LayoutParams(
                landscape ? 0 : -1, -2, landscape ? 1 : 0);
        detailsLayout.setMarginStart(landscape ? dp(32) : 0);
        detailsLayout.topMargin = landscape ? 0 : dp(24);
        content.addView(details, detailsLayout);

        TextView title = new TextView(this);
        title.setText("Welcome to 5D Link");
        title.setTextColor(WHITE);
        title.setTextSize(26);
        title.setTypeface(MEDIUM_FACE);
        title.setGravity(alignment);
        if (Build.VERSION.SDK_INT >= 28) {
            title.setAccessibilityHeading(true);
        }
        details.addView(title, new LinearLayout.LayoutParams(-1, -2));

        TextView description = new TextView(this);
        description.setText("Connect your EOS 5D to review and save your photographs.");
        description.setTextColor(MUTED);
        description.setTextSize(ACTION_TEXT);
        description.setTypeface(BODY_FACE);
        description.setGravity(alignment);
        description.setLineSpacing(dp(3), 1);
        LinearLayout.LayoutParams descriptionLayout = new LinearLayout.LayoutParams(-1, -2);
        descriptionLayout.topMargin = dp(12);
        details.addView(description, descriptionLayout);

        Button enter = new Button(this);
        enter.setText("Open dashboard");
        enter.setAllCaps(false);
        enter.setTextColor(WHITE);
        enter.setTextSize(ACTION_TEXT);
        enter.setTypeface(MEDIUM_FACE);
        enter.setMinimumHeight(dp(52));
        enter.setPadding(dp(16), dp(10), dp(16), dp(10));
        enter.setStateListAnimator(null);
        GradientDrawable background = new GradientDrawable();
        background.setColor(RED_SURFACE);
        background.setStroke(dp(1), RED_BORDER);
        background.setCornerRadius(dp(BUTTON_RADIUS));
        enter.setBackground(new RippleDrawable(ColorStateList.valueOf(0x28ffffff), background, null));
        enter.setOnClickListener(view -> {
            enter.setEnabled(false);
            startActivity(new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            finish();
        });
        LinearLayout.LayoutParams enterLayout = new LinearLayout.LayoutParams(-1, -2);
        enterLayout.topMargin = dp(28);
        details.addView(enter, enterLayout);
        setContentView(root);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}

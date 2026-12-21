package com.fivedlink.app;

import static com.fivedlink.app.UiStyle.*;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.List;

/** Offline photography starting points. This view never sends settings to the camera. */
final class QuickReferenceView extends ScrollView {
    private static final String[] FIELDS = {"Mode", "Aperture", "Shutter target", "ISO starting range", "Focus", "Use"};
    private static final String[][] DATA = {
        {"Portrait", "Av · Aperture priority", "f/2–f/4, if your lens supports it", "1/125 s or faster for a still subject", "100–400 in good daylight", "One Shot · focus on the nearer eye", "Daylight portraits",
            "A wide aperture softens the background. Increase ISO or open the aperture if the shutter becomes too slow. Use a faster shutter for moving people; keep both eyes within the depth of field."},
        {"Landscape", "Av · Aperture priority", "f/8–f/11", "1/125 s or faster handheld; slower on a tripod", "100–200 in good daylight", "One Shot · choose a point within the scene", "Daylight, mostly static scenes",
            "A moderate aperture gives useful depth of field. Check foreground and distant detail. Use a tripod for slower exposures; foliage and water may still move. Very small apertures can reduce fine detail through diffraction."},
        {"Action", "Tv · Shutter priority", "Set by the camera; watch for a blinking value", "1/500–1/2000 s", "400–1600 as light requires", "AI Servo · keep the AF point on the subject", "Outdoor movement",
            "Start with a fast shutter to freeze motion. Raise ISO if the lens cannot open far enough for the available light. Faster subjects may need a faster shutter; intentional panning uses a slower one. Continuous drive can help timing."},
        {"Street", "Tv · Shutter priority", "Set by the camera", "Around 1/250 s for walking subjects", "200–800 in daylight; raise as needed", "One Shot for still scenes; AI Servo for movement", "Daylight street photography",
            "Prioritize a shutter fast enough for people and hand movement. Adjust ISO as the light changes. A stationary subject can permit a slower shutter. Check the histogram and highlights after the shot."},
        {"Night / tripod", "M · Manual", "f/5.6–f/8 as a starting point", "1–15 s; adjust after a test exposure", "100–400", "One Shot on a bright detail, or manual focus", "Stationary city/night scenes on a tripod",
            "Use a stable tripod and the camera self-timer or a remote release. Check highlights and focus after a test shot. Long exposures blur moving objects. These settings are for static night scenes, not handheld photography or a general recipe for stars."},
        {"Close-up / product", "Av · Aperture priority", "f/8–f/11", "1/125 s or faster handheld; slower for a still setup on a tripod", "100–400 with adequate light", "One Shot or careful manual focus", "Static objects with controlled lighting",
            "Depth of field becomes shallow at close distances. Keep the important detail in focus, add light where possible, and use a tripod for slower exposures. Respect your lens’s minimum focus distance."}
    };
    private final LinearLayout details;
    private final List<Button> categories = new ArrayList<>();
    private int selected;

    QuickReferenceView(Context context) {
        super(context);
        setFillViewport(true);
        LinearLayout page = column();
        page.setPadding(dp(PAGE_INSET), dp(SECTION_GAP), dp(PAGE_INSET), dp(SECTION_GAP));
        addView(page);
        page.addView(text("Quick reference", TITLE_TEXT, WHITE, true));
        add(page, text("Choose a category for practical EOS 5D starting points. Available light, subject movement and your lens determine the final exposure.", BODY_TEXT, MUTED, false));
        HorizontalScrollView choices = new HorizontalScrollView(context);
        choices.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(context);
        choices.addView(row);
        String[] shortNames = {"Portrait", "Landscape", "Action", "Street", "Night", "Close-up"};
        for (int i = 0; i < shortNames.length; i++) {
            int category = i;
            Button button = new CenteredButton(context);
            UiStyle.button(button, false);
            button.setText(shortNames[i]);
            button.setOnClickListener(v -> select(category));
            LinearLayout.LayoutParams item = new LinearLayout.LayoutParams(-2, -2);
            item.setMarginEnd(dp(SPACE));
            row.addView(button, item);
            categories.add(button);
        }
        add(page, choices);
        details = column();
        details.setPadding(dp(SECTION_GAP), dp(SECTION_GAP), dp(SECTION_GAP), dp(SECTION_GAP));
        details.setBackground(UiStyle.shape(context, GRAPHITE, BORDER, CARD_RADIUS));
        add(page, details);
        add(page, text("Guide only · Set these controls on your camera. Copying does not apply settings or change your photograph.", SMALL_TEXT, MUTED, false));
        select(0);
    }

    private void select(int category) {
        selected = category;
        for (int i = 0; i < categories.size(); i++) {
            Button button = categories.get(i);
            button.setSelected(i == selected);
            button.setBackground(new RippleDrawable(ColorStateList.valueOf(0x28ffffff),
                    UiStyle.shape(getContext(), i == selected ? RED_SURFACE : CONTROL,
                            i == selected ? RED_BORDER : BORDER, BUTTON_RADIUS), null));
        }
        details.removeAllViews();
        String[] scenario = DATA[selected];
        details.addView(text(scenario[0], TITLE_TEXT, WHITE, true));
        for (int i = 0; i < FIELDS.length; i++) {
            LinearLayout line = new LinearLayout(getContext());
            line.setGravity(Gravity.TOP);
            line.setPadding(0, dp(SPACE), 0, dp(SPACE));
            TextView label = text(FIELDS[i], BODY_TEXT, MUTED, false);
            label.setPadding(0, 0, dp(SPACE), 0);
            line.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
            TextView value = text(scenario[i + 1], BODY_TEXT, WHITE, false);
            value.setTextIsSelectable(true);
            line.addView(value, new LinearLayout.LayoutParams(0, -2, 1.65f));
            add(details, line);
        }
        add(details, text("Why these settings", SUBTITLE_TEXT, WHITE, true));
        add(details, text(scenario[7], BODY_TEXT, MUTED, false));
        Button copy = new CenteredButton(getContext());
        UiStyle.button(copy, false);
        copy.setText("Copy settings");
        copy.setOnClickListener(v -> {
            ClipboardManager clipboard = getContext().getSystemService(ClipboardManager.class);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText("5D Link quick reference", settingsText()));
                Toast.makeText(getContext(), "Guide settings copied", Toast.LENGTH_SHORT).show();
            }
        });
        add(details, copy);
    }

    String settingsText() {
        String[] scenario = DATA[selected];
        StringBuilder text = new StringBuilder("5D Link · ").append(scenario[0]).append("\nStarting points, not a fixed exposure.\n");
        for (int i = 0; i < FIELDS.length; i++) text.append(FIELDS[i]).append(": ").append(scenario[i + 1]).append('\n');
        return text.append('\n').append(scenario[7]).toString();
    }

    private LinearLayout column() { LinearLayout view = new LinearLayout(getContext()); view.setOrientation(LinearLayout.VERTICAL); return view; }
    private TextView text(String value, int size, int color, boolean medium) { TextView view = new TextView(getContext());view.setText(value);UiStyle.text(view,size,color,medium);return view; }
    private void add(LinearLayout parent, android.view.View child) { LinearLayout.LayoutParams item = new LinearLayout.LayoutParams(-1,-2);item.topMargin=dp(SECTION_GAP);parent.addView(child,item); }
    private int dp(float value) { return UiStyle.pixels(getContext(), value); }
}

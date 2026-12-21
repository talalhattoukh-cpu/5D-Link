package com.fivedlink.app;

import static com.fivedlink.app.UiStyle.*;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

/** Steady when idle; pulses only for actual camera operations or received events. */
final class ConnectionPulse extends View {
    enum State { DISCONNECTED, CONNECTING, CONNECTED }
    private State state = State.DISCONNECTED;
    private int operations;
    private float phase;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Handler main = new Handler(Looper.getMainLooper());
    private ValueAnimator pulse;
    private final Runnable settle = this::stopPulse;

    ConnectionPulse(Context context) {
        super(context);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    void state(State value) {
        state = value;
        if (value == State.DISCONNECTED) { operations = 0; main.removeCallbacks(settle);stopPulse(); }
        invalidate();
    }
    void activity(boolean starting) {
        if (state == State.DISCONNECTED) return;
        main.removeCallbacks(settle);
        operations = Math.max(0, operations + (starting ? 1 : -1));
        if (starting && pulse == null) {
            pulse = ValueAnimator.ofFloat(0f,1f);
            pulse.setDuration(650);
            pulse.setRepeatCount(ValueAnimator.INFINITE);
            pulse.addUpdateListener(animation -> { phase=(float)animation.getAnimatedValue();invalidate(); });
            pulse.start();
        }
        if (operations == 0) main.postDelayed(settle,180); // Brief tail after a real completion/event.
    }
    private void stopPulse() {
        if (pulse != null) { pulse.cancel();pulse=null; }
        phase=0;invalidate();
    }
    boolean isPulsing() { return pulse != null; }
    State connectionState() { return state; }
    @Override protected void onDetachedFromWindow() { main.removeCallbacks(settle);stopPulse();super.onDetachedFromWindow(); }
    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float unit=getResources().getDisplayMetrics().density;
        int color=state==State.CONNECTED?GREEN:state==State.CONNECTING?WHITE:MUTED;
        float x=getWidth()/2f,y=getHeight()/2f;
        if (pulse!=null) {
            paint.setColor(color);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(unit);
            paint.setAlpha(Math.round((1-phase)*150));canvas.drawCircle(x,y,(4+5*phase)*unit,paint);
        }
        paint.setStyle(Paint.Style.FILL);paint.setColor(color);paint.setAlpha(255);
        canvas.drawCircle(x,y,3*unit,paint);
    }
}

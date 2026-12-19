package com.fivedlink.app;

import android.content.Context;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.ScrollView;

final class DashboardScrollView extends ScrollView {
    private final Runnable refresh;
    private final int touchSlop;
    private final float refreshDistance;
    private float startX;
    private float startY;
    private boolean tracking;
    private boolean pulling;

    DashboardScrollView(Context context, Runnable refresh) {
        super(context);
        this.refresh = refresh;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        refreshDistance = 72 * getResources().getDisplayMetrics().density;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            tracking = !canScrollVertically(-1);
            pulling = false;
            startX = event.getX();
            startY = event.getY();
        }
        if (!pulling && tracking && action == MotionEvent.ACTION_MOVE) {
            float dx = event.getX() - startX;
            float dy = event.getY() - startY;
            if (dy < -touchSlop || Math.abs(dx) > Math.max(touchSlop, dy)) {
                tracking = false;
            } else if (dy > touchSlop) {
                pulling = true;
                MotionEvent cancel = MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
            }
        }
        if (action == MotionEvent.ACTION_POINTER_DOWN) {
            tracking = false;
        }
        if (!pulling) {
            return super.dispatchTouchEvent(event);
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            boolean shouldRefresh = tracking && action == MotionEvent.ACTION_UP
                    && event.getY() - startY >= refreshDistance;
            tracking = false;
            pulling = false;
            if (shouldRefresh) {
                refresh.run();
            }
        }
        return true;
    }
}

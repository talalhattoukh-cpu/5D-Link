package com.fivedlink.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.ViewConfiguration;
import android.widget.ImageView;

import java.util.function.IntConsumer;

final class ZoomImageView extends ImageView {
    private final Matrix transform = new Matrix();
    private final RectF bounds = new RectF();
    private final ScaleGestureDetector pinch;
    private final GestureDetector gestures;
    private final IntConsumer browse;
    private final Runnable zoomChanged;
    private final float swipeThreshold;
    private float startX;
    private float startY;
    private boolean canSwipe;
    private float fitScale = 1;
    private boolean upscaleToFit;
    private float zoom = 1;

    ZoomImageView(Context context, IntConsumer browse, Runnable zoomChanged) {
        super(context);
        this.browse = browse;
        this.zoomChanged = zoomChanged;
        swipeThreshold = ViewConfiguration.get(context).getScaledTouchSlop() * 4f;
        setScaleType(ScaleType.MATRIX);
        setContentDescription("Camera monitor. Tap for controls. Swipe left for older photos, right for newer at Fit. Pinch or double-tap to zoom.");
        pinch = new ScaleGestureDetector(context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
            @Override
            public boolean onScale(ScaleGestureDetector detector) {
                zoomTo(zoom * detector.getScaleFactor(), detector.getFocusX(), detector.getFocusY());
                return true;
            }
        });
        pinch.setQuickScaleEnabled(false);
        gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent event) {
                return true;
            }

            @Override
            public boolean onSingleTapConfirmed(MotionEvent event) {
                return performClick();
            }

            @Override
            public boolean onDoubleTap(MotionEvent event) {
                zoomTo(zoom > 1.05f ? 1 : 2.5f, event.getX(), event.getY());
                return true;
            }

            @Override
            public boolean onScroll(MotionEvent start, MotionEvent end, float dx, float dy) {
                if (zoom > 1 && end.getPointerCount() == 1 && !pinch.isInProgress()) {
                    transform.postTranslate(-dx, -dy);
                    constrain();
                }
                return true;
            }
        });
    }

    void setPhoto(Bitmap bitmap, boolean upscaleToFit) {
        // Use bitmap pixels as drawable units, independent of phone display density.
        this.upscaleToFit = upscaleToFit;
        bitmap.setDensity(Bitmap.DENSITY_NONE);
        setImageBitmap(bitmap);
        fit();
    }

    boolean isFit() {
        return zoom == 1;
    }

    void toggleActualPixels() {
        if (isFit()) {
            zoomTo(1 / fitScale, getWidth() / 2f, getHeight() / 2f);
        } else {
            fit();
        }
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        fit();
    }

    private void fit() {
        if (getDrawable() == null || getWidth() == 0 || getHeight() == 0) {
            return;
        }
        float width = getDrawable().getIntrinsicWidth();
        float height = getDrawable().getIntrinsicHeight();
        fitScale = Math.min(getWidth() / width, getHeight() / height);
        if (!upscaleToFit) {
            fitScale = Math.min(1, fitScale);
        }
        zoom = 1;
        transform.setScale(fitScale, fitScale);
        constrain();
        zoomChanged.run();
    }

    private void zoomTo(float requested, float x, float y) {
        if (getDrawable() == null) {
            return;
        }
        float next = Math.max(1, Math.min(Math.max(6, 1 / fitScale), requested));
        transform.postScale(next / zoom, next / zoom, x, y);
        zoom = next;
        constrain();
        zoomChanged.run();
    }

    private void constrain() {
        bounds.set(0, 0, getDrawable().getIntrinsicWidth(), getDrawable().getIntrinsicHeight());
        transform.mapRect(bounds);
        float dx = constrainAxis(bounds.left, bounds.right, getWidth());
        float dy = constrainAxis(bounds.top, bounds.bottom, getHeight());
        transform.postTranslate(dx, dy);
        setImageMatrix(transform);
    }

    private static float constrainAxis(float start, float end, float viewport) {
        if (end - start <= viewport) {
            return (viewport - start - end) / 2;
        }
        if (start > 0) {
            return -start;
        }
        return Math.max(0, viewport - end);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            canSwipe = isFit();
            startX = event.getX();
            startY = event.getY();
        } else if (action == MotionEvent.ACTION_POINTER_DOWN || action == MotionEvent.ACTION_CANCEL) {
            canSwipe = false;
        }
        pinch.onTouchEvent(event);
        gestures.onTouchEvent(event);
        if (action == MotionEvent.ACTION_UP && canSwipe && isFit()) {
            float dx = event.getX() - startX;
            float dy = event.getY() - startY;
            if (Math.abs(dx) >= swipeThreshold && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                browse.accept(dx < 0 ? -1 : 1);
            }
            canSwipe = false;
        }
        return true;
    }
}

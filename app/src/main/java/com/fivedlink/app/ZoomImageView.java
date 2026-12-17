package com.fivedlink.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Matrix;
import android.graphics.RectF;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.widget.ImageView;

final class ZoomImageView extends ImageView {
    private final Matrix transform = new Matrix();
    private final RectF bounds = new RectF();
    private final ScaleGestureDetector pinch;
    private final GestureDetector gestures;
    private float zoom = 1;

    ZoomImageView(Context context) {
        super(context);
        setScaleType(ScaleType.MATRIX);
        setContentDescription("Camera monitor. Tap for controls. Pinch or double-tap to zoom.");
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

    void setPhoto(Bitmap bitmap) {
        setImageBitmap(bitmap);
        fit();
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
        float fit = Math.min(getWidth() / width, getHeight() / height);
        zoom = 1;
        transform.setScale(fit, fit);
        constrain();
    }

    private void zoomTo(float requested, float x, float y) {
        if (getDrawable() == null) {
            return;
        }
        float next = Math.max(1, Math.min(6, requested));
        transform.postScale(next / zoom, next / zoom, x, y);
        zoom = next;
        constrain();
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
        pinch.onTouchEvent(event);
        gestures.onTouchEvent(event);
        return true;
    }
}

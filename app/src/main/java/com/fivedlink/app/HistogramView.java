package com.fivedlink.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

final class HistogramView extends View {
    private static final int[] RGB = {0xfff77883, 0xff7ce0a5, 0xff83adff};
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final PhotoHistogram histogram;
    private boolean showRgb;

    HistogramView(Context context, PhotoHistogram histogram) {
        super(context);
        this.histogram = histogram;
        setContentDescription("Luminance histogram");
    }

    void showRgb(boolean enabled) {
        showRgb = enabled;
        setContentDescription(enabled ? "Red, green and blue histogram" : "Luminance histogram");
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float width = getWidth() - 1;
        float height = getHeight() - 1;
        paint.setColor(0xff363941);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1);
        for (int i = 0; i <= 4; i++) {
            canvas.drawLine(width * i / 4, 0, width * i / 4, height, paint);
            canvas.drawLine(0, height * i / 4, width, height * i / 4, paint);
        }
        if (showRgb) {
            int scale = 1;
            for (int[] channel : histogram.rgb) {
                scale = Math.max(scale, peak(channel));
            }
            for (int channel = 0; channel < RGB.length; channel++) {
                drawCurve(canvas, histogram.rgb[channel], scale, RGB[channel], width, height);
            }
        } else {
            drawCurve(canvas, histogram.luminance, peak(histogram.luminance), 0xffeeeeef, width, height);
        }
    }

    private int peak(int[] bins) {
        int peak = 1;
        for (int bin : bins) {
            peak = Math.max(peak, bin);
        }
        return peak;
    }

    private void drawCurve(Canvas canvas, int[] bins, int peak, int color, float width, float height) {
        paint.setColor(color);
        paint.setStrokeWidth(2);
        path.reset();
        path.moveTo(0, height - height * bins[0] / peak);
        for (int i = 1; i < bins.length; i++) {
            path.lineTo(width * i / (bins.length - 1), height - height * bins[i] / peak);
        }
        canvas.drawPath(path, paint);
    }
}

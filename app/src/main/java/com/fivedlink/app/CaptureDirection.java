package com.fivedlink.app;

import android.content.Context;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.os.SystemClock;

import java.util.concurrent.TimeUnit;

final class CaptureDirection implements SensorEventListener {
    private final SensorManager manager;
    private final Sensor sensor;
    private volatile double magneticHeading = Double.NaN;
    private volatile long sampledAt;

    CaptureDirection(Context context) {
        manager = context.getSystemService(SensorManager.class);
        sensor = manager == null ? null : manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
    }

    void start() {
        stop();
        if (sensor != null) {
            manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI);
        }
    }

    void stop() {
        if (manager != null) {
            manager.unregisterListener(this);
        }
        sampledAt = 0;
        magneticHeading = Double.NaN;
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE
                || (event.values.length >= 5 && event.values[4] >= 0
                    && event.values[4] > Math.toRadians(25))) {
            magneticHeading = Double.NaN;
            return;
        }
        float[] matrix = new float[9];
        SensorManager.getRotationMatrixFromVector(matrix, event.values);
        magneticHeading = rearCameraHeading(matrix);
        sampledAt = event.timestamp;
    }

    static double rearCameraHeading(float[] matrix) {
        double east = -matrix[2];
        double north = -matrix[5];
        if (Math.hypot(east, north) < 0.2) {
            return Double.NaN;
        }
        return (Math.toDegrees(Math.atan2(east, north)) + 360) % 360;
    }

    double snapshot(Location location, long captureTime) {
        long age = SystemClock.elapsedRealtimeNanos() - sampledAt;
        double heading = magneticHeading;
        if (sampledAt == 0 || age < 0 || age > TimeUnit.SECONDS.toNanos(5)
                || !Double.isFinite(heading)) {
            return Double.NaN;
        }
        if (location != null) {
            GeomagneticField field = new GeomagneticField((float)location.getLatitude(),
                    (float)location.getLongitude(), (float)location.getAltitude(), captureTime);
            heading += field.getDeclination();
        }
        return (heading + 360) % 360;
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        if (accuracy == SensorManager.SENSOR_STATUS_UNRELIABLE) {
            magneticHeading = Double.NaN;
        }
    }
}

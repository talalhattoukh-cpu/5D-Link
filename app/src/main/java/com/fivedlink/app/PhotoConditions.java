package com.fivedlink.app;

import android.location.Location;

import org.json.JSONException;
import org.json.JSONObject;

import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

final class PhotoConditions {
    final long captureTime;
    final Location location;
    final double direction;
    final SunPosition sun;
    volatile CompletableFuture<CaptureWeather.Reading> weather;

    PhotoConditions(long captureTime, Location location, double direction,
                    CompletableFuture<CaptureWeather.Reading> weather) {
        this.captureTime = captureTime;
        this.location = location == null ? null : new Location(location);
        this.direction = direction;
        this.weather = weather;
        sun = location == null ? null : SunPosition.at(captureTime, location.getLatitude(), location.getLongitude());
    }

    CaptureWeather.Reading weatherForSave() {
        try {
            return weather.get(2, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return null;
        } catch (ExecutionException | TimeoutException failure) {
            return null;
        }
    }

    String toJson(CaptureWeather.Reading reading) throws JSONException {
        JSONObject data = new JSONObject();
        data.put("version", 1);
        data.put("capture_time_utc", Instant.ofEpochMilli(captureTime).toString());
        data.put("time_source", "Phone time at capture notification or remote shutter command");
        if (location != null) {
            data.put("latitude", location.getLatitude());
            data.put("longitude", location.getLongitude());
            if (location.hasAccuracy()) {
                data.put("location_accuracy_m", location.getAccuracy());
            }
        }
        if (sun != null) {
            data.put("sun_elevation_deg", sun.elevation);
            data.put("sun_azimuth_true_deg", sun.azimuth);
            data.put("sun_method", "NOAA solar equations, geometric elevation");
        }
        if (Double.isFinite(direction)) {
            data.put("phone_direction_deg", direction);
            data.put("direction_reference", location == null ? "Magnetic north" : "True north");
            data.put("direction_source", "Phone rear-camera axis; align phone with EOS lens");
        }
        if (reading == null) {
            data.put("weather_status", "Unavailable when saved");
        } else {
            data.put("weather_source", "Open-Meteo, CC BY 4.0, https://open-meteo.com/");
            data.put("weather_type", "Hourly model estimate for capture location");
            data.put("weather_time_utc", Instant.ofEpochMilli(reading.timeMillis).toString());
            if (reading.temperature != null) data.put("temperature_c", reading.temperature);
            if (reading.humidity != null) data.put("relative_humidity_percent", reading.humidity);
            if (reading.windSpeed != null) data.put("wind_speed_kmh", reading.windSpeed);
            if (reading.description != null) data.put("weather_description", reading.description);
        }
        return data.toString();
    }

    String directionText() {
        String[] points = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        int point = (int)Math.round(direction / 45) % points.length;
        return String.format(Locale.getDefault(), "%.0f° %s · %s north", direction, points[point],
                location == null ? "magnetic" : "true");
    }
}

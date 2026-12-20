package com.fivedlink.app;

import android.location.Location;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

final class CaptureWeather {
    static final class Reading {
        final long timeMillis;
        final Double temperature;
        final Double humidity;
        final Double windSpeed;
        final String description;

        Reading(long timeMillis, Double temperature, Double humidity, Double windSpeed, String description) {
            this.timeMillis = timeMillis;
            this.temperature = temperature;
            this.humidity = humidity;
            this.windSpeed = windSpeed;
            this.description = description;
        }
    }

    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(8));
    private final Map<String, CompletableFuture<Reading>> cache = new LinkedHashMap<String, CompletableFuture<Reading>>(32, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, CompletableFuture<Reading>> entry) {
            return size() > 32;
        }
    };

    synchronized CompletableFuture<Reading> request(Location location, long captureTime, boolean retry) {
        if (location == null) {
            return CompletableFuture.completedFuture(null);
        }
        // Weather models resolve areas, so send coordinates rounded to about one kilometre.
        double latitude = Math.round(location.getLatitude() * 100) / 100.0;
        double longitude = Math.round(location.getLongitude() * 100) / 100.0;
        long hour = Math.floorDiv(captureTime, 3600000L) * 3600000L;
        String key = String.format(Locale.US, "%.2f,%.2f,%d", latitude, longitude, hour);
        CompletableFuture<Reading> existing = cache.get(key);
        if (existing != null && (!retry || !existing.isDone())) {
            return existing;
        }
        CompletableFuture<Reading> result = new CompletableFuture<>();
        cache.put(key, result);
        result.thenAccept(reading -> {
            if (reading == null) {
                synchronized (CaptureWeather.this) {
                    cache.remove(key, result);
                }
            }
        });
        try {
            worker.execute(() -> {
                try {
                    result.complete(fetch(latitude, longitude, hour));
                } catch (IOException | JSONException | RuntimeException failure) {
                    result.complete(null);
                }
            });
        } catch (RejectedExecutionException failure) {
            result.complete(null);
        }
        return result;
    }

    private static Reading fetch(double latitude, double longitude, long hour) throws IOException, JSONException {
        String date = Instant.ofEpochMilli(hour).atOffset(ZoneOffset.UTC).toLocalDate().toString();
        URL url = new URL(String.format(Locale.US,
                "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f"
                        + "&hourly=temperature_2m,relative_humidity_2m,wind_speed_10m,weather_code"
                        + "&temperature_unit=celsius&wind_speed_unit=kmh&timezone=GMT&timeformat=unixtime"
                        + "&start_date=%s&end_date=%s", latitude, longitude, date, date));
        HttpURLConnection connection = (HttpURLConnection)url.openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        connection.setInstanceFollowRedirects(false);
        try {
            if (connection.getResponseCode() != 200) {
                throw new IOException("Weather service unavailable");
            }
            try (InputStream input = connection.getInputStream();
                 ByteArrayOutputStream output = new ByteArrayOutputStream()) {
                byte[] chunk = new byte[4096];
                int size;
                while ((size = input.read(chunk)) != -1) {
                    if (output.size() + size > 256 * 1024) {
                        throw new IOException("Weather response too large");
                    }
                    output.write(chunk, 0, size);
                }
                return parse(new JSONObject(new String(output.toByteArray(), StandardCharsets.UTF_8)), hour);
            }
        } finally {
            connection.disconnect();
        }
    }

    static Reading parse(JSONObject response, long hour) throws JSONException {
        JSONObject units = response.getJSONObject("hourly_units");
        if (!"unixtime".equals(units.optString("time")) || !"°C".equals(units.optString("temperature_2m"))
                || !"%".equals(units.optString("relative_humidity_2m"))
                || !"km/h".equals(units.optString("wind_speed_10m"))) {
            throw new JSONException("Unexpected weather units");
        }
        JSONObject data = response.getJSONObject("hourly");
        JSONArray times = data.getJSONArray("time");
        for (int i = 0; i < times.length(); i++) {
            if (!times.isNull(i) && times.getLong(i) == hour / 1000) {
                Double temperature = number(data, "temperature_2m", i, -100, 70);
                Double humidity = number(data, "relative_humidity_2m", i, 0, 100);
                Double wind = number(data, "wind_speed_10m", i, 0, 500);
                Double code = number(data, "weather_code", i, 0, 99);
                String description = code == null || code != Math.rint(code) ? null : describe(code.intValue());
                if (temperature == null && humidity == null && wind == null && description == null) {
                    return null;
                }
                return new Reading(hour, temperature, humidity, wind, description);
            }
        }
        return null;
    }

    private static Double number(JSONObject data, String field, int index, double minimum, double maximum) {
        JSONArray values = data.optJSONArray(field);
        Object value = values == null ? null : values.opt(index);
        if (!(value instanceof Number)) {
            return null;
        }
        double number = ((Number)value).doubleValue();
        return Double.isFinite(number) && number >= minimum && number <= maximum ? number : null;
    }

    private static String describe(int code) {
        switch (code) {
            case 0: return "Clear sky";
            case 1: return "Mainly clear";
            case 2: return "Partly cloudy";
            case 3: return "Overcast";
            case 45: case 48: return "Fog";
            case 51: return "Light drizzle";
            case 53: return "Moderate drizzle";
            case 55: return "Dense drizzle";
            case 56: case 57: return "Freezing drizzle";
            case 61: return "Light rain";
            case 63: return "Moderate rain";
            case 65: return "Heavy rain";
            case 66: case 67: return "Freezing rain";
            case 71: return "Light snow";
            case 73: return "Moderate snow";
            case 75: return "Heavy snow";
            case 77: return "Snow grains";
            case 80: return "Light rain showers";
            case 81: return "Moderate rain showers";
            case 82: return "Violent rain showers";
            case 85: case 86: return "Snow showers";
            case 95: return "Thunderstorm";
            case 96: case 99: return "Thunderstorm with hail";
            default: return null;
        }
    }

    synchronized void close() {
        worker.shutdownNow();
        java.util.List<CompletableFuture<Reading>> pending = new java.util.ArrayList<>(cache.values());
        cache.clear();
        for (CompletableFuture<Reading> request : pending) {
            request.complete(null);
        }
    }
}

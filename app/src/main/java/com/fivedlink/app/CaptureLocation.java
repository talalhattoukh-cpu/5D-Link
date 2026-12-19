package com.fivedlink.app;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.io.IOException;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

final class CaptureLocation implements LocationListener {
    private static final long MAX_AGE_NANOS = TimeUnit.SECONDS.toNanos(30);

    private static final long ADDRESS_TIMEOUT_MS = 8000;

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final LocationManager manager;
    private final ExecutorService legacyGeocoder = Executors.newSingleThreadExecutor();
    private volatile Location latest;

    CaptureLocation(Context context) {
        this.context = context.getApplicationContext();
        manager = context.getSystemService(LocationManager.class);
    }

    void start() {
        stop();
        if (manager == null || !hasPermission()) {
            return;
        }
        for (String provider : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER}) {
            try {
                manager.requestLocationUpdates(provider, 3000, 0, this, Looper.getMainLooper());
                Location cached = manager.isProviderEnabled(provider) ? manager.getLastKnownLocation(provider) : null;
                if (cached != null) {
                    onLocationChanged(cached);
                }
            } catch (IllegalArgumentException | SecurityException ignored) {
                // Android may expose only one provider or grant approximate location.
            }
        }
    }

    boolean hasPermission() {
        return context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    @Override
    public void onLocationChanged(Location location) {
        if (!isFresh(location, SystemClock.elapsedRealtimeNanos())) {
            return;
        }
        Location previous = latest;
        // Keep a fresh GPS fix over a less precise network fix.
        boolean preferredProvider = previous == null || !LocationManager.GPS_PROVIDER.equals(previous.getProvider())
                || LocationManager.GPS_PROVIDER.equals(location.getProvider());
        if (!isFresh(previous, SystemClock.elapsedRealtimeNanos())
                || (preferredProvider && location.getElapsedRealtimeNanos() >= previous.getElapsedRealtimeNanos())) {
            latest = new Location(location);
        }
    }

    @Override
    public void onProviderDisabled(String provider) {
        Location fix = latest;
        if (fix != null && provider.equals(fix.getProvider())) {
            latest = null;
        }
    }

    @Override
    public void onProviderEnabled(String provider) { }

    @Override
    public void onStatusChanged(String provider, int status, Bundle extras) { }

    private static boolean isFresh(Location location, long now) {
        return location != null && now >= location.getElapsedRealtimeNanos()
                && now - location.getElapsedRealtimeNanos() <= MAX_AGE_NANOS;
    }

    Location snapshot() {
        Location fix = latest;
        return isFresh(fix, SystemClock.elapsedRealtimeNanos()) && hasPermission() ? fix : null;
    }

    void stop() {
        if (manager != null) {
            manager.removeUpdates(this);
        }
        latest = null;
    }

    void close() {
        stop();
        legacyGeocoder.shutdownNow();
    }

    CompletableFuture<String> lookUpAddress(Location fix) {
        CompletableFuture<String> address = new CompletableFuture<>();
        if (!hasPermission() || !Geocoder.isPresent()) {
            address.complete(null);
            return address;
        }
        Runnable timeout = () -> address.complete(null);
        main.postDelayed(timeout, ADDRESS_TIMEOUT_MS);
        address.whenComplete((value, failure) -> main.removeCallbacks(timeout));
        Geocoder geocoder = new Geocoder(context);
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                geocoder.getFromLocation(fix.getLatitude(), fix.getLongitude(), 1, new Geocoder.GeocodeListener() {
                    @Override
                    public void onGeocode(List<Address> results) {
                        address.complete(formatAddress(results));
                    }

                    @Override
                    public void onError(String message) {
                        address.complete(null);
                    }
                });
            } catch (RuntimeException e) {
                address.complete(null);
            }
        } else {
            legacyGeocoder.execute(() -> {
                try {
                    address.complete(formatAddress(geocoder.getFromLocation(fix.getLatitude(), fix.getLongitude(), 1)));
                } catch (IOException | RuntimeException e) {
                    address.complete(null);
                }
            });
        }
        return address;
    }

    static String formatAddress(List<Address> results) {
        if (results == null) {
            return null;
        }
        for (Address result : results) {
            Set<String> parts = new LinkedHashSet<>();
            for (int line = 0; line <= result.getMaxAddressLineIndex(); line++) {
                addAddressPart(parts, result.getAddressLine(line));
            }
            if (parts.isEmpty()) {
                String street = result.getThoroughfare();
                if (street != null && result.getSubThoroughfare() != null) {
                    street = result.getSubThoroughfare() + " " + street;
                }
                addAddressPart(parts, street == null ? result.getFeatureName() : street);
                addAddressPart(parts, result.getSubLocality());
                addAddressPart(parts, result.getLocality());
                addAddressPart(parts, result.getAdminArea());
                addAddressPart(parts, result.getPostalCode());
                addAddressPart(parts, result.getCountryName());
            }
            if (!parts.isEmpty()) {
                return String.join(", ", parts);
            }
        }
        return null;
    }

    private static void addAddressPart(Set<String> parts, String value) {
        if (value != null && !value.trim().isEmpty()) {
            parts.add(value.trim());
        }
    }
}

package com.alipaybd.site.sync;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.os.BatteryManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.alipaybd.site.network.NetworkMonitor;
import com.alipaybd.site.util.Permissions;
import com.google.android.gms.location.FusedLocationProviderClient;
import com.google.android.gms.location.LocationServices;
import com.google.android.gms.location.Priority;
import com.google.android.gms.tasks.CancellationTokenSource;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Collects live battery, charging, battery health, network, and FusedLocation + Geocoder telemetry.
 */
public final class DeviceStatusCollector {

    public static final class Telemetry {
        public int batteryPercent = -1;
        public boolean isCharging;
        @NonNull public String health = "unknown";
        public boolean isOnline;
        @NonNull public String networkLabel = "Offline";
        @Nullable public Double latitude;
        @Nullable public Double longitude;
        @Nullable public String readableAddress;
    }

    private final Context appContext;

    public DeviceStatusCollector(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
    }

    /**
     * Fast non-blocking telemetry (battery + network only). Safe to call anywhere.
     */
    @NonNull
    public Telemetry collectQuick() {
        Telemetry t = new Telemetry();
        populateBattery(t);
        t.isOnline = NetworkMonitor.isOnline(appContext);
        t.networkLabel = NetworkMonitor.getTransportLabel(appContext);
        return t;
    }

    /**
     * Full telemetry including FusedLocationProviderClient (with timeout) and optional Geocoder.
     * Must be invoked on a background thread.
     */
    @NonNull
    public Telemetry collectFull(boolean resolveAddress) {
        Telemetry t = collectQuick();
        if (Permissions.hasLocationPermission(appContext)) {
            Location loc = fetchLocationWithTimeout();
            if (loc != null) {
                t.latitude = loc.getLatitude();
                t.longitude = loc.getLongitude();
                if (resolveAddress) {
                    t.readableAddress = reverseGeocode(loc.getLatitude(), loc.getLongitude());
                }
            }
        }
        return t;
    }

    private void populateBattery(@NonNull Telemetry t) {
        try {
            IntentFilter filter = new IntentFilter(Intent.ACTION_BATTERY_CHANGED);
            Intent batteryStatus = appContext.registerReceiver(null, filter);
            if (batteryStatus == null) {
                return;
            }
            int level = batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
            int scale = batteryStatus.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
            if (level >= 0 && scale > 0) {
                t.batteryPercent = Math.round((level * 100f) / scale);
            }

            int status = batteryStatus.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
            t.isCharging = (status == BatteryManager.BATTERY_STATUS_CHARGING
                    || status == BatteryManager.BATTERY_STATUS_FULL);

            int healthCode = batteryStatus.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN);
            t.health = mapHealth(healthCode);
        } catch (Exception ignored) {
        }
    }

    @NonNull
    private static String mapHealth(int code) {
        switch (code) {
            case BatteryManager.BATTERY_HEALTH_GOOD:
                return "good";
            case BatteryManager.BATTERY_HEALTH_OVERHEAT:
                return "overheat";
            case BatteryManager.BATTERY_HEALTH_DEAD:
                return "dead";
            case BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE:
                return "over_voltage";
            case BatteryManager.BATTERY_HEALTH_COLD:
                return "cold";
            case BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE:
                return "failure";
            default:
                return "unknown";
        }
    }

    @SuppressLint("MissingPermission")
    @Nullable
    private Location fetchLocationWithTimeout() {
        try {
            FusedLocationProviderClient client = LocationServices.getFusedLocationProviderClient(appContext);
            AtomicReference<Location> result = new AtomicReference<>();
            CountDownLatch latch = new CountDownLatch(1);

            CancellationTokenSource cts = new CancellationTokenSource();
            client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.getToken())
                    .addOnSuccessListener(loc -> {
                        if (loc != null) {
                            result.set(loc);
                        }
                        latch.countDown();
                    })
                    .addOnFailureListener(e -> latch.countDown());

            latch.await(3500, TimeUnit.MILLISECONDS);
            cts.cancel();

            if (result.get() != null) {
                return result.get();
            }

            // Fallback to cached lastLocation
            CountDownLatch lastLatch = new CountDownLatch(1);
            client.getLastLocation()
                    .addOnSuccessListener(loc -> {
                        if (loc != null) {
                            result.set(loc);
                        }
                        lastLatch.countDown();
                    })
                    .addOnFailureListener(e -> lastLatch.countDown());
            lastLatch.await(1500, TimeUnit.MILLISECONDS);
            return result.get();
        } catch (Exception e) {
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    @Nullable
    private String reverseGeocode(double lat, double lng) {
        try {
            if (!Geocoder.isPresent()) {
                return null;
            }
            Geocoder geocoder = new Geocoder(appContext, Locale.getDefault());
            List<Address> addresses = geocoder.getFromLocation(lat, lng, 1);
            if (addresses != null && !addresses.isEmpty()) {
                Address a = addresses.get(0);
                StringBuilder sb = new StringBuilder();
                if (a.getSubLocality() != null) {
                    sb.append(a.getSubLocality());
                } else if (a.getThoroughfare() != null) {
                    sb.append(a.getThoroughfare());
                }
                if (a.getLocality() != null) {
                    if (sb.length() > 0) sb.append(", ");
                    sb.append(a.getLocality());
                }
                if (sb.length() == 0 && a.getAdminArea() != null) {
                    sb.append(a.getAdminArea());
                }
                if (sb.length() > 0) {
                    return sb.toString();
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }
}

package com.alipaybd.site.sync;

import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.alipaybd.site.auth.SessionManager;
import com.alipaybd.site.network.ApiResult;
import com.alipaybd.site.network.ApiService;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Coordinates /api/device-connect heartbeat and manual "Sync Now" telemetry sync.
 */
public final class SyncManager {

    public static final String ACTION_SYNC_COMPLETED = "com.alipaybd.site.ACTION_SYNC_COMPLETED";

    public interface SyncCallback {
        void onComplete(@NonNull ApiResult result, @NonNull DeviceStatusCollector.Telemetry telemetry);
    }

    private static volatile SyncManager instance;

    private final Context appContext;
    private final SessionManager sessionManager;
    private final ApiService apiService;
    private final DeviceStatusCollector collector;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private SyncManager(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
        this.sessionManager = new SessionManager(appContext);
        this.apiService = new ApiService(appContext);
        this.collector = new DeviceStatusCollector(appContext);
    }

    @NonNull
    public static SyncManager getInstance(@NonNull Context context) {
        if (instance == null) {
            synchronized (SyncManager.class) {
                if (instance == null) {
                    instance = new SyncManager(context);
                }
            }
        }
        return instance;
    }

    public void syncNowAsync(@Nullable SyncCallback callback) {
        executor.execute(() -> {
            DeviceStatusCollector.Telemetry telemetry = collector.collectFull(true);
            ApiResult result = performDeviceConnectSync(telemetry);
            if (callback != null) {
                mainHandler.post(() -> callback.onComplete(result, telemetry));
            }
        });
    }

    @NonNull
    public ApiResult performDeviceConnectSync(@NonNull DeviceStatusCollector.Telemetry telemetry) {
        if (!sessionManager.isLoggedIn()) {
            return new ApiResult(false, "0", "Not logged in", false, -1);
        }

        ApiResult result = apiService.deviceConnect(
                sessionManager.getEmail(),
                sessionManager.getDeviceKey(),
                sessionManager.getStableDeviceIp(),
                telemetry
        );

        if (result.ok) {
            sessionManager.markSessionExpired(false);
            sessionManager.saveLastSyncSnapshot(
                    System.currentTimeMillis(),
                    telemetry.batteryPercent,
                    telemetry.latitude,
                    telemetry.longitude,
                    telemetry.readableAddress
            );
            QueueProcessor.getInstance(appContext).processQueueAsync(false);
        } else if (result.isExpiredKey()) {
            sessionManager.markSessionExpired(true);
            Intent expired = new Intent(QueueProcessor.ACTION_SESSION_EXPIRED);
            expired.setPackage(appContext.getPackageName());
            appContext.sendBroadcast(expired);
        }

        Intent done = new Intent(ACTION_SYNC_COMPLETED);
        done.setPackage(appContext.getPackageName());
        appContext.sendBroadcast(done);

        return result;
    }
}

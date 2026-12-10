package com.alipaybd.site.sync;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.IBinder;
import android.os.PowerManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;

import com.alipaybd.site.AliPayApplication;
import com.alipaybd.site.R;
import com.alipaybd.site.auth.SessionManager;
import com.alipaybd.site.network.NetworkMonitor;
import com.alipaybd.site.ui.MainActivity;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * Foreground Service (dataSync) keeping the device online on the portal via a 4-minute
 * heartbeat and flushing queued payment/SMS items whenever connectivity is available.
 */
public final class PaySmsService extends Service implements NetworkMonitor.Listener {

    public static final String ACTION_START = "com.alipaybd.site.ACTION_START_SERVICE";
    public static final String ACTION_HEARTBEAT = "com.alipaybd.site.ACTION_HEARTBEAT";
    public static final String ACTION_RESCHEDULE = "com.alipaybd.site.ACTION_RESCHEDULE";
    public static final String ACTION_STOP = "com.alipaybd.site.ACTION_STOP_SERVICE";

    private static final int NOTIFICATION_ID = 1001;

    private SessionManager sessionManager;
    private NetworkMonitor networkMonitor;
    private ScheduledExecutorService scheduler;
    private ScheduledFuture<?> heartbeatTask;
    private int currentIntervalMinutes = SessionManager.DEFAULT_INTERVAL_MINUTES;

    public static void start(@NonNull Context context) {
        SessionManager sm = new SessionManager(context);
        if (!sm.isLoggedIn()) {
            return;
        }
        Intent intent = new Intent(context, PaySmsService.class);
        intent.setAction(ACTION_START);
        ContextCompat.startForegroundService(context, intent);
    }

    public static void reschedule(@NonNull Context context) {
        SessionManager sm = new SessionManager(context);
        if (!sm.isLoggedIn()) {
            return;
        }
        Intent intent = new Intent(context, PaySmsService.class);
        intent.setAction(ACTION_RESCHEDULE);
        ContextCompat.startForegroundService(context, intent);
    }

    public static void stop(@NonNull Context context) {
        HeartbeatScheduler.cancel(context);
        Intent intent = new Intent(context, PaySmsService.class);
        context.stopService(intent);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        sessionManager = new SessionManager(this);
        scheduler = Executors.newSingleThreadScheduledExecutor();
        networkMonitor = new NetworkMonitor(this);
        networkMonitor.start();
        networkMonitor.addListener(this);
    }

    @Override
    public int onStartCommand(@Nullable Intent intent, int flags, int startId) {
        startForegroundSafely();

        if (!sessionManager.isLoggedIn()) {
            stopSelf();
            return START_NOT_STICKY;
        }

        String action = intent != null ? intent.getAction() : ACTION_START;
        if (ACTION_STOP.equals(action)) {
            HeartbeatScheduler.cancel(this);
            stopSelf();
            return START_NOT_STICKY;
        }

        if (ACTION_HEARTBEAT.equals(action)) {
            runHeartbeatOnce();
            HeartbeatScheduler.scheduleNext(this, sessionManager.getSyncIntervalMinutes());
            return START_STICKY;
        }

        int desiredInterval = sessionManager.getSyncIntervalMinutes();
        if (heartbeatTask == null || ACTION_RESCHEDULE.equals(action) || desiredInterval != currentIntervalMinutes) {
            schedulePeriodicHeartbeat(desiredInterval);
        }

        return START_STICKY;
    }

    private void startForegroundSafely() {
        Notification notification = buildServiceNotification();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        } else {
            startForeground(NOTIFICATION_ID, notification);
        }
    }

    @NonNull
    private Notification buildServiceNotification() {
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            flags |= PendingIntent.FLAG_IMMUTABLE;
        }
        PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, openIntent, flags);

        return new NotificationCompat.Builder(this, AliPayApplication.CHANNEL_SERVICE)
                .setSmallIcon(R.drawable.ic_notification_status)
                .setContentTitle(getString(R.string.service_notification_title))
                .setContentText(getString(R.string.service_notification_text))
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setOngoing(true)
                .setContentIntent(pendingIntent)
                .build();
    }

    private synchronized void schedulePeriodicHeartbeat(int intervalMinutes) {
        if (heartbeatTask != null) {
            heartbeatTask.cancel(false);
        }
        currentIntervalMinutes = intervalMinutes;
        heartbeatTask = scheduler.scheduleAtFixedRate(
                this::runHeartbeatOnce,
                0L,
                intervalMinutes,
                TimeUnit.MINUTES
        );
        HeartbeatScheduler.scheduleNext(this, intervalMinutes);
    }

    private void runHeartbeatOnce() {
        if (!sessionManager.isLoggedIn() || sessionManager.isSessionExpired()) {
            return;
        }
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        PowerManager.WakeLock wakeLock = null;
        try {
            if (pm != null) {
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AliPayBD:SyncWakeLock");
                wakeLock.acquire(30_000L);
            }
            DeviceStatusCollector collector = new DeviceStatusCollector(this);
            DeviceStatusCollector.Telemetry telemetry = collector.collectFull(true);
            SyncManager.getInstance(this).performDeviceConnectSync(telemetry);
            QueueProcessor.getInstance(this).processQueueSync(false);
        } catch (Throwable ignored) {
        } finally {
            if (wakeLock != null && wakeLock.isHeld()) {
                try {
                    wakeLock.release();
                } catch (Exception ignored) {
                }
            }
        }
    }

    @Override
    public void onNetworkChanged(boolean isOnline, @NonNull String transportLabel) {
        if (isOnline && sessionManager != null && sessionManager.isLoggedIn()) {
            QueueProcessor.getInstance(this).processQueueAsync(true);
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (heartbeatTask != null) {
            heartbeatTask.cancel(false);
        }
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
        if (networkMonitor != null) {
            networkMonitor.removeListener(this);
            networkMonitor.stop();
        }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}

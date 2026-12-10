package com.alipaybd.site.sync;

import android.content.Context;
import android.content.Intent;

import androidx.annotation.NonNull;

import com.alipaybd.site.auth.SessionManager;
import com.alipaybd.site.data.MessageDao;
import com.alipaybd.site.data.MessageModel;
import com.alipaybd.site.network.ApiResult;
import com.alipaybd.site.network.ApiService;
import com.alipaybd.site.network.NetworkMonitor;
import com.alipaybd.site.util.PaymentMethods;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Processes the offline upload queue with exponential backoff (5s -> 15s -> 60s -> 5m -> 15m cap, max 8 attempts).
 * Uploads both known payment messages and raw unknown SMS rows to /api/add-data.
 */
public final class QueueProcessor {

    public static final String ACTION_DATA_UPDATED = "com.alipaybd.site.ACTION_DATA_UPDATED";
    public static final String ACTION_SESSION_EXPIRED = "com.alipaybd.site.ACTION_SESSION_EXPIRED";

    public static final int MAX_ATTEMPTS = 8;
    private static final long[] BACKOFF_SECONDS = {5L, 15L, 60L, 300L, 900L};

    private static volatile QueueProcessor instance;

    private final Context appContext;
    private final MessageDao messageDao;
    private final SessionManager sessionManager;
    private final ApiService apiService;
    private final DeviceStatusCollector statusCollector;
    private final ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor();
    private final AtomicBoolean isProcessing = new AtomicBoolean(false);
    private final AtomicBoolean pendingRescan = new AtomicBoolean(false);
    private final Map<Long, Long> nextRetryAtMap = new ConcurrentHashMap<>();

    private QueueProcessor(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
        this.messageDao = new MessageDao(appContext);
        this.sessionManager = new SessionManager(appContext);
        this.apiService = new ApiService(appContext);
        this.statusCollector = new DeviceStatusCollector(appContext);
    }

    @NonNull
    public static QueueProcessor getInstance(@NonNull Context context) {
        if (instance == null) {
            synchronized (QueueProcessor.class) {
                if (instance == null) {
                    instance = new QueueProcessor(context);
                }
            }
        }
        return instance;
    }

    public void processQueueAsync(boolean forceIgnoreBackoff) {
        executor.execute(() -> processQueueSync(forceIgnoreBackoff));
    }

    public int processQueueSync(boolean forceIgnoreBackoff) {
        if (!sessionManager.isLoggedIn() || sessionManager.isSessionExpired()) {
            return 0;
        }
        if (!NetworkMonitor.isOnline(appContext)) {
            return 0;
        }
        if (!isProcessing.compareAndSet(false, true)) {
            pendingRescan.set(true);
            return 0;
        }

        int totalUploaded = 0;
        try {
            boolean force = forceIgnoreBackoff;
            do {
                pendingRescan.set(false);
                totalUploaded += runQueuePass(force);
                force = false;
            } while (pendingRescan.get() && NetworkMonitor.isOnline(appContext)
                    && sessionManager.isLoggedIn() && !sessionManager.isSessionExpired());
        } finally {
            isProcessing.set(false);
        }
        return totalUploaded;
    }

    private int runQueuePass(boolean forceIgnoreBackoff) {
        int uploadedCount = 0;
        List<MessageModel> unsent = messageDao.getUnsentMessages(MAX_ATTEMPTS);
        if (unsent.isEmpty()) {
            return 0;
        }

        DeviceStatusCollector.Telemetry telemetry = statusCollector.collectFull(false);
        long now = System.currentTimeMillis();
        long earliestNextRetryDelaySec = -1L;

        for (MessageModel item : unsent) {
            if (!forceIgnoreBackoff) {
                Long scheduledTime = nextRetryAtMap.get(item.id);
                if (scheduledTime != null && now < scheduledTime) {
                    continue;
                }
            }

            String address;
            if (item.isKnownMethod && !PaymentMethods.METHOD_OTHER.equals(item.method)) {
                address = PaymentMethods.resolveAddress(item.method, item.sender);
            } else {
                address = item.sender;
            }

            ApiResult result = apiService.addData(
                    sessionManager.getEmail(),
                    sessionManager.getDeviceKey(),
                    sessionManager.getStableDeviceIp(),
                    telemetry,
                    address,
                    item.body
            );

            if (result.ok) {
                messageDao.markSyncSuccess(item.id);
                nextRetryAtMap.remove(item.id);
                uploadedCount++;
                sessionManager.saveLastSyncSnapshot(
                        System.currentTimeMillis(),
                        telemetry.batteryPercent,
                        telemetry.latitude,
                        telemetry.longitude,
                        null
                );
            } else if (result.isExpiredKey()) {
                sessionManager.markSessionExpired(true);
                messageDao.markSyncFailed(item.id, result.message, MAX_ATTEMPTS, true);
                sendBroadcast(ACTION_SESSION_EXPIRED);
                break;
            } else if (result.isDefinitiveRejection()) {
                messageDao.markSyncFailed(item.id, result.message, MAX_ATTEMPTS, true);
                nextRetryAtMap.remove(item.id);
            } else {
                messageDao.markSyncFailed(item.id, result.message, MAX_ATTEMPTS, false);
                int nextAttemptIndex = Math.min(item.attempts, BACKOFF_SECONDS.length - 1);
                long delaySec = BACKOFF_SECONDS[nextAttemptIndex];
                nextRetryAtMap.put(item.id, System.currentTimeMillis() + (delaySec * 1000L));
                if (earliestNextRetryDelaySec < 0 || delaySec < earliestNextRetryDelaySec) {
                    earliestNextRetryDelaySec = delaySec;
                }
            }
        }

        sendBroadcast(ACTION_DATA_UPDATED);

        if (earliestNextRetryDelaySec > 0 && NetworkMonitor.isOnline(appContext)) {
            executor.schedule(() -> processQueueSync(false), earliestNextRetryDelaySec, TimeUnit.SECONDS);
        }
        return uploadedCount;
    }

    private void sendBroadcast(@NonNull String action) {
        Intent intent = new Intent(action);
        intent.setPackage(appContext.getPackageName());
        appContext.sendBroadcast(intent);
    }
}

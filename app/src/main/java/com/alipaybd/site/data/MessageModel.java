package com.alipaybd.site.data;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Domain model representing a captured SMS or manually entered payment transaction.
 */
public final class MessageModel {

    public static final String STATUS_PENDING = "pending";
    public static final String STATUS_COMPLETED = "completed";

    public static final String SOURCE_SMS = "sms";
    public static final String SOURCE_MANUAL = "manual";

    public static final int SYNC_NOT_SENT = 0;
    public static final int SYNC_SENT = 1;
    public static final int SYNC_FAILED = 2;

    public long id;
    @NonNull public String sender = "";
    @NonNull public String body = "";
    @NonNull public String status = STATUS_PENDING;
    @NonNull public String method = "";
    public boolean isKnownMethod;
    @NonNull public String trxId = "";
    public double amount;
    @NonNull public String source = SOURCE_SMS;
    @NonNull public String phone = "";
    @NonNull public String note = "";
    public int syncStatus = SYNC_NOT_SENT;
    public int attempts;
    @Nullable public String lastError;
    public long createdAt;
    public long completedAt;

    public MessageModel() {
    }

    public boolean isCompleted() {
        return STATUS_COMPLETED.equals(status);
    }

    public boolean isPending() {
        return STATUS_PENDING.equals(status);
    }

    public boolean isSynced() {
        return syncStatus == SYNC_SENT;
    }

    public boolean isQueuedOrFailed() {
        return syncStatus != SYNC_SENT;
    }
}

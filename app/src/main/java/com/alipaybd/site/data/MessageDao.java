package com.alipaybd.site.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.alipaybd.site.util.TimeUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Thread-safe Data Access Object for payment and raw SMS messages.
 * All user-facing queries filter strictly by is_known_method = 1, while queue/sync
 * queries include all captured rows so nothing is lost server-side.
 */
public final class MessageDao {

    public static final class MethodSummary {
        @NonNull public final String method;
        public final int count;
        public final double totalAmount;

        public MethodSummary(@NonNull String method, int count, double totalAmount) {
            this.method = method;
            this.count = count;
            this.totalAmount = totalAmount;
        }
    }

    public static final class DashboardStats {
        public int pendingCount;
        public int completedTodayCount;
        public double totalTodayAmount;
        public int queuedCount;
        @NonNull public final List<MethodSummary> dailyBreakdown = new ArrayList<>();
    }

    private final DbHelper dbHelper;

    public MessageDao(@NonNull Context context) {
        this.dbHelper = DbHelper.getInstance(context);
    }

    /**
     * Inserts an incoming SMS row unless an identical body or matching non-empty TrxID
     * already exists. Returns the inserted row ID, or -1 if duplicate.
     */
    public synchronized long insertSmsIfNotDuplicate(@NonNull MessageModel model) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();

        if (!model.trxId.isEmpty() && existsTrxIdInternal(db, model.trxId)) {
            return -1L;
        }

        // Check identical sender + body within last 24 hours to prevent multipart/duplicate spam
        long since = System.currentTimeMillis() - (24L * 60L * 60L * 1000L);
        try (Cursor c = db.rawQuery(
                "SELECT " + DbHelper.COL_ID + " FROM " + DbHelper.TABLE_MESSAGES
                        + " WHERE " + DbHelper.COL_SENDER + " = ? AND " + DbHelper.COL_BODY + " = ?"
                        + " AND " + DbHelper.COL_CREATED_AT + " >= ? LIMIT 1",
                new String[]{model.sender, model.body, String.valueOf(since)}
        )) {
            if (c.moveToFirst()) {
                return -1L;
            }
        }

        ContentValues cv = toContentValues(model);
        return db.insert(DbHelper.TABLE_MESSAGES, null, cv);
    }

    public synchronized boolean existsTrxId(@NonNull String trxId) {
        if (trxId.trim().isEmpty()) {
            return false;
        }
        return existsTrxIdInternal(dbHelper.getReadableDatabase(), trxId.trim());
    }

    private boolean existsTrxIdInternal(@NonNull SQLiteDatabase db, @NonNull String trxId) {
        try (Cursor c = db.rawQuery(
                "SELECT 1 FROM " + DbHelper.TABLE_MESSAGES
                        + " WHERE UPPER(" + DbHelper.COL_TRX_ID + ") = UPPER(?) LIMIT 1",
                new String[]{trxId}
        )) {
            return c.moveToFirst();
        }
    }

    public synchronized long insertManual(@NonNull MessageModel model) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = toContentValues(model);
        return db.insert(DbHelper.TABLE_MESSAGES, null, cv);
    }

    /**
     * Restores a deleted message (for Swipe-to-Delete Undo).
     */
    public synchronized long restoreMessage(@NonNull MessageModel model) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = toContentValues(model);
        if (model.id > 0) {
            cv.put(DbHelper.COL_ID, model.id);
        }
        return db.insertWithOnConflict(DbHelper.TABLE_MESSAGES, null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public synchronized boolean deleteMessage(long id) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        return db.delete(DbHelper.TABLE_MESSAGES, DbHelper.COL_ID + " = ?", new String[]{String.valueOf(id)}) > 0;
    }

    @Nullable
    public synchronized MessageModel getById(long id) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT * FROM " + DbHelper.TABLE_MESSAGES + " WHERE " + DbHelper.COL_ID + " = ? LIMIT 1",
                new String[]{String.valueOf(id)}
        )) {
            if (c.moveToFirst()) {
                return fromCursor(c);
            }
        }
        return null;
    }

    /**
     * Queries user-visible messages (WHERE is_known_method = 1) with paging, search, and method filter.
     */
    @NonNull
    public synchronized List<MessageModel> getMessagesPaged(
            @NonNull String status,
            @Nullable String methodFilter,
            @Nullable String searchQuery,
            int limit,
            int offset
    ) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        StringBuilder sql = new StringBuilder();
        List<String> args = new ArrayList<>();

        sql.append("SELECT * FROM ").append(DbHelper.TABLE_MESSAGES)
                .append(" WHERE ").append(DbHelper.COL_IS_KNOWN_METHOD).append(" = 1")
                .append(" AND ").append(DbHelper.COL_STATUS).append(" = ?");
        args.add(status);

        if (methodFilter != null && !methodFilter.trim().isEmpty() && !"All".equalsIgnoreCase(methodFilter)) {
            sql.append(" AND ").append(DbHelper.COL_METHOD).append(" = ?");
            args.add(methodFilter.trim());
        }

        if (searchQuery != null && !searchQuery.trim().isEmpty()) {
            String like = "%" + searchQuery.trim() + "%";
            sql.append(" AND (")
                    .append(DbHelper.COL_TRX_ID).append(" LIKE ? OR ")
                    .append(DbHelper.COL_SENDER).append(" LIKE ? OR ")
                    .append(DbHelper.COL_BODY).append(" LIKE ? OR ")
                    .append(DbHelper.COL_PHONE).append(" LIKE ? OR ")
                    .append("CAST(").append(DbHelper.COL_AMOUNT).append(" AS TEXT) LIKE ?)");
            args.add(like);
            args.add(like);
            args.add(like);
            args.add(like);
            args.add(like);
        }

        sql.append(" ORDER BY ").append(DbHelper.COL_CREATED_AT).append(" DESC LIMIT ? OFFSET ?");
        args.add(String.valueOf(limit));
        args.add(String.valueOf(offset));

        List<MessageModel> result = new ArrayList<>();
        try (Cursor c = db.rawQuery(sql.toString(), args.toArray(new String[0]))) {
            while (c.moveToNext()) {
                result.add(fromCursor(c));
            }
        }
        return result;
    }

    public synchronized int getKnownCountByStatus(@NonNull String status) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT COUNT(*) FROM " + DbHelper.TABLE_MESSAGES
                        + " WHERE " + DbHelper.COL_IS_KNOWN_METHOD + " = 1 AND " + DbHelper.COL_STATUS + " = ?",
                new String[]{status}
        )) {
            if (c.moveToFirst()) {
                return c.getInt(0);
            }
        }
        return 0;
    }

    @NonNull
    public synchronized List<MessageModel> getRecentKnownMessages(int limit) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        List<MessageModel> list = new ArrayList<>();
        try (Cursor c = db.rawQuery(
                "SELECT * FROM " + DbHelper.TABLE_MESSAGES
                        + " WHERE " + DbHelper.COL_IS_KNOWN_METHOD + " = 1"
                        + " ORDER BY " + DbHelper.COL_CREATED_AT + " DESC LIMIT ?",
                new String[]{String.valueOf(limit)}
        )) {
            while (c.moveToNext()) {
                list.add(fromCursor(c));
            }
        }
        return list;
    }

    /**
     * Computes Dashboard statistics strictly over known payment methods (is_known_method = 1).
     */
    @NonNull
    public synchronized DashboardStats getDashboardStats() {
        DashboardStats stats = new DashboardStats();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        long startOfToday = TimeUtils.getStartOfTodayMillis();

        stats.pendingCount = getKnownCountByStatus(MessageModel.STATUS_PENDING);

        try (Cursor c = db.rawQuery(
                "SELECT COUNT(*), COALESCE(SUM(" + DbHelper.COL_AMOUNT + "), 0) FROM " + DbHelper.TABLE_MESSAGES
                        + " WHERE " + DbHelper.COL_IS_KNOWN_METHOD + " = 1"
                        + " AND " + DbHelper.COL_STATUS + " = ?"
                        + " AND COALESCE(NULLIF(" + DbHelper.COL_COMPLETED_AT + ", 0), " + DbHelper.COL_CREATED_AT + ") >= ?",
                new String[]{MessageModel.STATUS_COMPLETED, String.valueOf(startOfToday)}
        )) {
            if (c.moveToFirst()) {
                stats.completedTodayCount = c.getInt(0);
                stats.totalTodayAmount = c.getDouble(1);
            }
        }

        try (Cursor c = db.rawQuery(
                "SELECT COUNT(*) FROM " + DbHelper.TABLE_MESSAGES
                        + " WHERE " + DbHelper.COL_IS_KNOWN_METHOD + " = 1"
                        + " AND " + DbHelper.COL_SYNC_STATUS + " != ?",
                new String[]{String.valueOf(MessageModel.SYNC_SENT)}
        )) {
            if (c.moveToFirst()) {
                stats.queuedCount = c.getInt(0);
            }
        }

        // Daily summary per payment method
        Map<String, MethodSummary> summaryMap = new LinkedHashMap<>();
        try (Cursor c = db.rawQuery(
                "SELECT " + DbHelper.COL_METHOD + ", COUNT(*), COALESCE(SUM(" + DbHelper.COL_AMOUNT + "), 0)"
                        + " FROM " + DbHelper.TABLE_MESSAGES
                        + " WHERE " + DbHelper.COL_IS_KNOWN_METHOD + " = 1"
                        + " AND " + DbHelper.COL_STATUS + " = ?"
                        + " AND COALESCE(NULLIF(" + DbHelper.COL_COMPLETED_AT + ", 0), " + DbHelper.COL_CREATED_AT + ") >= ?"
                        + " GROUP BY " + DbHelper.COL_METHOD
                        + " ORDER BY SUM(" + DbHelper.COL_AMOUNT + ") DESC",
                new String[]{MessageModel.STATUS_COMPLETED, String.valueOf(startOfToday)}
        )) {
            while (c.moveToNext()) {
                String method = c.getString(0);
                int count = c.getInt(1);
                double sum = c.getDouble(2);
                summaryMap.put(method, new MethodSummary(method, count, sum));
            }
        }
        stats.dailyBreakdown.addAll(summaryMap.values());
        return stats;
    }

    /**
     * Marks a pending message as completed locally and resets sync status so QueueProcessor uploads it.
     */
    public synchronized void confirmPendingMessage(
            long id,
            @NonNull String method,
            @NonNull String trxId,
            double amount,
            boolean isKnownMethod
    ) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put(DbHelper.COL_STATUS, MessageModel.STATUS_COMPLETED);
        cv.put(DbHelper.COL_METHOD, method);
        cv.put(DbHelper.COL_IS_KNOWN_METHOD, isKnownMethod ? 1 : 0);
        cv.put(DbHelper.COL_TRX_ID, trxId);
        cv.put(DbHelper.COL_AMOUNT, amount);
        cv.put(DbHelper.COL_COMPLETED_AT, System.currentTimeMillis());
        cv.put(DbHelper.COL_SYNC_STATUS, MessageModel.SYNC_NOT_SENT);
        cv.put(DbHelper.COL_ATTEMPTS, 0);
        cv.putNull(DbHelper.COL_LAST_ERROR);
        db.update(DbHelper.TABLE_MESSAGES, cv, DbHelper.COL_ID + " = ?", new String[]{String.valueOf(id)});
    }

    /**
     * Returns ALL unsent or retryable rows (including unknown-sender raw SMS rows) for upload to /api/add-data.
     */
    @NonNull
    public synchronized List<MessageModel> getUnsentMessages(int maxAttempts) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        List<MessageModel> list = new ArrayList<>();
        try (Cursor c = db.rawQuery(
                "SELECT * FROM " + DbHelper.TABLE_MESSAGES
                        + " WHERE " + DbHelper.COL_SYNC_STATUS + " = ?"
                        + " OR (" + DbHelper.COL_SYNC_STATUS + " = ? AND " + DbHelper.COL_ATTEMPTS + " < ?)"
                        + " ORDER BY " + DbHelper.COL_CREATED_AT + " ASC LIMIT 50",
                new String[]{
                        String.valueOf(MessageModel.SYNC_NOT_SENT),
                        String.valueOf(MessageModel.SYNC_FAILED),
                        String.valueOf(maxAttempts)
                }
        )) {
            while (c.moveToNext()) {
                list.add(fromCursor(c));
            }
        }
        return list;
    }

    public synchronized int getTotalQueuedCountAll() {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT COUNT(*) FROM " + DbHelper.TABLE_MESSAGES
                        + " WHERE " + DbHelper.COL_SYNC_STATUS + " != ?",
                new String[]{String.valueOf(MessageModel.SYNC_SENT)}
        )) {
            if (c.moveToFirst()) {
                return c.getInt(0);
            }
        }
        return 0;
    }

    /**
     * Marks a row as synced with /api/add-data and transitions any pending payment to completed
     * so verified SMS transactions move automatically from Pending to Completed.
     */
    public synchronized void markSyncSuccess(long id) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        long now = System.currentTimeMillis();
        db.execSQL(
                "UPDATE " + DbHelper.TABLE_MESSAGES
                        + " SET " + DbHelper.COL_SYNC_STATUS + " = ?, "
                        + DbHelper.COL_LAST_ERROR + " = NULL, "
                        + DbHelper.COL_STATUS + " = ?, "
                        + DbHelper.COL_COMPLETED_AT + " = CASE WHEN " + DbHelper.COL_COMPLETED_AT + " > 0 THEN "
                        + DbHelper.COL_COMPLETED_AT + " ELSE ? END"
                        + " WHERE " + DbHelper.COL_ID + " = ?",
                new Object[]{MessageModel.SYNC_SENT, MessageModel.STATUS_COMPLETED, now, id}
        );
    }

    public synchronized void markSyncFailed(long id, @NonNull String error, int maxAttempts, boolean definitiveRejection) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        int nextAttempts = maxAttempts;
        if (!definitiveRejection) {
            try (Cursor c = db.rawQuery(
                    "SELECT " + DbHelper.COL_ATTEMPTS + " FROM " + DbHelper.TABLE_MESSAGES + " WHERE " + DbHelper.COL_ID + " = ?",
                    new String[]{String.valueOf(id)}
            )) {
                if (c.moveToFirst()) {
                    nextAttempts = c.getInt(0) + 1;
                }
            }
        }
        ContentValues cv = new ContentValues();
        cv.put(DbHelper.COL_SYNC_STATUS, MessageModel.SYNC_FAILED);
        cv.put(DbHelper.COL_ATTEMPTS, nextAttempts);
        cv.put(DbHelper.COL_LAST_ERROR, error);
        db.update(DbHelper.TABLE_MESSAGES, cv, DbHelper.COL_ID + " = ?", new String[]{String.valueOf(id)});
    }

    public synchronized int clearCompletedHistory() {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        return db.delete(
                DbHelper.TABLE_MESSAGES,
                DbHelper.COL_STATUS + " = ? AND " + DbHelper.COL_SYNC_STATUS + " = ?",
                new String[]{MessageModel.STATUS_COMPLETED, String.valueOf(MessageModel.SYNC_SENT)}
        );
    }

    @NonNull
    private static ContentValues toContentValues(@NonNull MessageModel m) {
        ContentValues cv = new ContentValues();
        cv.put(DbHelper.COL_SENDER, m.sender);
        cv.put(DbHelper.COL_BODY, m.body);
        cv.put(DbHelper.COL_STATUS, m.status);
        cv.put(DbHelper.COL_METHOD, m.method);
        cv.put(DbHelper.COL_IS_KNOWN_METHOD, m.isKnownMethod ? 1 : 0);
        cv.put(DbHelper.COL_TRX_ID, m.trxId);
        cv.put(DbHelper.COL_AMOUNT, m.amount);
        cv.put(DbHelper.COL_SOURCE, m.source);
        cv.put(DbHelper.COL_PHONE, m.phone);
        cv.put(DbHelper.COL_NOTE, m.note);
        cv.put(DbHelper.COL_SYNC_STATUS, m.syncStatus);
        cv.put(DbHelper.COL_ATTEMPTS, m.attempts);
        if (m.lastError != null) {
            cv.put(DbHelper.COL_LAST_ERROR, m.lastError);
        } else {
            cv.putNull(DbHelper.COL_LAST_ERROR);
        }
        cv.put(DbHelper.COL_CREATED_AT, m.createdAt);
        cv.put(DbHelper.COL_COMPLETED_AT, m.completedAt);
        return cv;
    }

    @NonNull
    private static MessageModel fromCursor(@NonNull Cursor c) {
        MessageModel m = new MessageModel();
        m.id = c.getLong(c.getColumnIndexOrThrow(DbHelper.COL_ID));
        m.sender = nonNull(c.getString(c.getColumnIndexOrThrow(DbHelper.COL_SENDER)));
        m.body = nonNull(c.getString(c.getColumnIndexOrThrow(DbHelper.COL_BODY)));
        m.status = nonNull(c.getString(c.getColumnIndexOrThrow(DbHelper.COL_STATUS)));
        m.method = nonNull(c.getString(c.getColumnIndexOrThrow(DbHelper.COL_METHOD)));
        m.isKnownMethod = c.getInt(c.getColumnIndexOrThrow(DbHelper.COL_IS_KNOWN_METHOD)) == 1;
        m.trxId = nonNull(c.getString(c.getColumnIndexOrThrow(DbHelper.COL_TRX_ID)));
        m.amount = c.getDouble(c.getColumnIndexOrThrow(DbHelper.COL_AMOUNT));
        m.source = nonNull(c.getString(c.getColumnIndexOrThrow(DbHelper.COL_SOURCE)));
        m.phone = nonNull(c.getString(c.getColumnIndexOrThrow(DbHelper.COL_PHONE)));
        m.note = nonNull(c.getString(c.getColumnIndexOrThrow(DbHelper.COL_NOTE)));
        m.syncStatus = c.getInt(c.getColumnIndexOrThrow(DbHelper.COL_SYNC_STATUS));
        m.attempts = c.getInt(c.getColumnIndexOrThrow(DbHelper.COL_ATTEMPTS));
        m.lastError = c.getString(c.getColumnIndexOrThrow(DbHelper.COL_LAST_ERROR));
        m.createdAt = c.getLong(c.getColumnIndexOrThrow(DbHelper.COL_CREATED_AT));
        m.completedAt = c.getLong(c.getColumnIndexOrThrow(DbHelper.COL_COMPLETED_AT));
        return m;
    }

    @NonNull
    private static String nonNull(@Nullable String s) {
        return s != null ? s : "";
    }
}

package com.alipaybd.site.data;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import androidx.annotation.NonNull;

/**
 * Versioned SQLiteOpenHelper managing the local messages table and indexes.
 */
public final class DbHelper extends SQLiteOpenHelper {

    public static final String DATABASE_NAME = "alipaybd.db";
    public static final int DATABASE_VERSION = 1;

    public static final String TABLE_MESSAGES = "messages";

    public static final String COL_ID = "id";
    public static final String COL_SENDER = "sender";
    public static final String COL_BODY = "body";
    public static final String COL_STATUS = "status";
    public static final String COL_METHOD = "method";
    public static final String COL_IS_KNOWN_METHOD = "is_known_method";
    public static final String COL_TRX_ID = "trx_id";
    public static final String COL_AMOUNT = "amount";
    public static final String COL_SOURCE = "source";
    public static final String COL_PHONE = "phone";
    public static final String COL_NOTE = "note";
    public static final String COL_SYNC_STATUS = "sync_status";
    public static final String COL_ATTEMPTS = "attempts";
    public static final String COL_LAST_ERROR = "last_error";
    public static final String COL_CREATED_AT = "created_at";
    public static final String COL_COMPLETED_AT = "completed_at";

    private static volatile DbHelper instance;

    private DbHelper(@NonNull Context context) {
        super(context.getApplicationContext(), DATABASE_NAME, null, DATABASE_VERSION);
    }

    @NonNull
    public static DbHelper getInstance(@NonNull Context context) {
        if (instance == null) {
            synchronized (DbHelper.class) {
                if (instance == null) {
                    instance = new DbHelper(context);
                }
            }
        }
        return instance;
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        String createTable = "CREATE TABLE IF NOT EXISTS " + TABLE_MESSAGES + " ("
                + COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, "
                + COL_SENDER + " TEXT NOT NULL, "
                + COL_BODY + " TEXT NOT NULL, "
                + COL_STATUS + " TEXT NOT NULL, "
                + COL_METHOD + " TEXT NOT NULL, "
                + COL_IS_KNOWN_METHOD + " INTEGER NOT NULL DEFAULT 0, "
                + COL_TRX_ID + " TEXT, "
                + COL_AMOUNT + " REAL NOT NULL DEFAULT 0, "
                + COL_SOURCE + " TEXT NOT NULL, "
                + COL_PHONE + " TEXT, "
                + COL_NOTE + " TEXT, "
                + COL_SYNC_STATUS + " INTEGER NOT NULL DEFAULT 0, "
                + COL_ATTEMPTS + " INTEGER NOT NULL DEFAULT 0, "
                + COL_LAST_ERROR + " TEXT, "
                + COL_CREATED_AT + " INTEGER NOT NULL, "
                + COL_COMPLETED_AT + " INTEGER NOT NULL DEFAULT 0"
                + ")";
        db.execSQL(createTable);

        db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_status ON " + TABLE_MESSAGES + "(" + COL_STATUS + ")");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_created ON " + TABLE_MESSAGES + "(" + COL_CREATED_AT + " DESC)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_trx ON " + TABLE_MESSAGES + "(" + COL_TRX_ID + ")");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_known ON " + TABLE_MESSAGES + "(" + COL_IS_KNOWN_METHOD + ")");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_messages_sync ON " + TABLE_MESSAGES + "(" + COL_SYNC_STATUS + ")");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Versioned migrations go here for future schema upgrades.
    }
}

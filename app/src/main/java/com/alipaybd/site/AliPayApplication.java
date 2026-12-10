package com.alipaybd.site;

import android.app.Application;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.multidex.MultiDex;

import com.alipaybd.site.auth.SessionManager;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Application entry point configuring MultiDex (API 20), crash logging,
 * notification channels, and persisted Day/Night theme mode.
 */
public final class AliPayApplication extends Application {

    public static final String CHANNEL_SERVICE = "paysms_service_channel";
    public static final String CHANNEL_PAYMENT = "paysms_payment_channel";

    private static final String TAG = "AliPayBD";

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        MultiDex.install(this);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        installCrashHandler();
        applySavedTheme();
        createNotificationChannels();
    }

    private void applySavedTheme() {
        SessionManager session = new SessionManager(this);
        AppCompatDelegate.setDefaultNightMode(session.getDarkMode());
    }

    private void installCrashHandler() {
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, throwable) -> {
            logCrashToFile(thread, throwable);
            if (previous != null) {
                previous.uncaughtException(thread, throwable);
            }
        });
    }

    private void logCrashToFile(@NonNull Thread thread, @NonNull Throwable throwable) {
        try {
            File crashFile = new File(getFilesDir(), "crash_log.txt");
            StringWriter sw = new StringWriter();
            throwable.printStackTrace(new PrintWriter(sw));
            String timestamp = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date());
            try (FileWriter fw = new FileWriter(crashFile, true)) {
                fw.write("=== Crash @ " + timestamp + " [" + thread.getName() + "] ===\n");
                fw.write(sw.toString());
                fw.write("\n");
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to log crash", e);
        }
    }

    private void createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = getSystemService(NotificationManager.class);
            if (nm == null) {
                return;
            }
            NotificationChannel serviceChannel = new NotificationChannel(
                    CHANNEL_SERVICE,
                    getString(R.string.channel_service_name),
                    NotificationManager.IMPORTANCE_LOW
            );
            serviceChannel.setDescription(getString(R.string.service_notification_text));
            serviceChannel.setShowBadge(false);
            nm.createNotificationChannel(serviceChannel);

            NotificationChannel paymentChannel = new NotificationChannel(
                    CHANNEL_PAYMENT,
                    getString(R.string.channel_payment_name),
                    NotificationManager.IMPORTANCE_HIGH
            );
            paymentChannel.enableVibration(true);
            nm.createNotificationChannel(paymentChannel);
        }
    }
}

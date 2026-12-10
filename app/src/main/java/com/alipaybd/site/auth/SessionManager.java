package com.alipaybd.site.auth;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;

import java.util.Locale;
import java.util.UUID;

/**
 * Persists user session, display name, stable device_ip (ANDROID_ID), last-sync telemetry snapshot,
 * and theme/color preferences for both Light and Dark modes in SharedPreferences.
 */
public final class SessionManager {

    private static final String PREF_NAME = "alipaybd_prefs";

    private static final String KEY_LOGGED_IN = "logged_in";
    private static final String KEY_EMAIL = "user_email";
    private static final String KEY_DEVICE_KEY = "device_key";
    private static final String KEY_UID = "uid";
    private static final String KEY_DEVICE_IP = "device_ip";
    private static final String KEY_DISPLAY_NAME = "display_name";
    private static final String KEY_SESSION_EXPIRED = "session_expired";

    private static final String KEY_LAST_SYNCED_AT = "last_synced_at";
    private static final String KEY_LAST_BATTERY = "battery_percent_at_last_sync";
    private static final String KEY_LAST_LAT = "last_lat";
    private static final String KEY_LAST_LNG = "last_lng";
    private static final String KEY_LAST_ADDRESS = "last_address";

    private static final String KEY_SYNC_INTERVAL_MIN = "sync_interval_min";
    private static final String KEY_SOUND_ENABLED = "sound_enabled";
    private static final String KEY_DARK_MODE = "dark_mode";
    private static final String KEY_LIGHT_THEME_COLOR = "light_theme_color";
    private static final String KEY_DARK_THEME_COLOR = "dark_theme_color";

    public static final int DEFAULT_INTERVAL_MINUTES = 4;

    public static final String PALETTE_LAVENDER = "lavender";
    public static final String PALETTE_OCEAN = "ocean";
    public static final String PALETTE_INDIGO = "indigo";
    public static final String PALETTE_SUNSET = "sunset";
    public static final String PALETTE_CRIMSON = "crimson";
    public static final String PALETTE_VIOLET = "violet";

    private final SharedPreferences prefs;
    private final Context appContext;

    public SessionManager(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
        this.prefs = appContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    public void saveSession(
            @NonNull String email,
            @NonNull String deviceKey,
            @NonNull String uid,
            @NonNull String deviceIp
    ) {
        saveSession(email, deviceKey, uid, deviceIp, null);
    }

    public void saveSession(
            @NonNull String email,
            @NonNull String deviceKey,
            @NonNull String uid,
            @NonNull String deviceIp,
            @Nullable String userName
    ) {
        String trimmedEmail = email.trim();
        String existingEmail = getEmail();
        String existingName = prefs.getString(KEY_DISPLAY_NAME, "");

        String resolvedName;
        if (userName != null && !userName.trim().isEmpty()) {
            resolvedName = userName.trim();
        } else if (!trimmedEmail.equalsIgnoreCase(existingEmail) || existingName == null || existingName.trim().isEmpty()) {
            resolvedName = deriveNameFromEmail(trimmedEmail);
        } else {
            resolvedName = existingName.trim();
        }

        prefs.edit()
                .putBoolean(KEY_LOGGED_IN, true)
                .putBoolean(KEY_SESSION_EXPIRED, false)
                .putString(KEY_EMAIL, trimmedEmail)
                .putString(KEY_DEVICE_KEY, deviceKey.trim())
                .putString(KEY_UID, uid.trim())
                .putString(KEY_DEVICE_IP, deviceIp)
                .putString(KEY_DISPLAY_NAME, resolvedName)
                .apply();
    }

    public boolean isLoggedIn() {
        return prefs.getBoolean(KEY_LOGGED_IN, false)
                && !getEmail().isEmpty()
                && !getDeviceKey().isEmpty();
    }

    @NonNull
    public String getEmail() {
        String v = prefs.getString(KEY_EMAIL, "");
        return v != null ? v : "";
    }

    @NonNull
    public String getDisplayName() {
        String stored = prefs.getString(KEY_DISPLAY_NAME, "");
        if (stored != null && !stored.trim().isEmpty()) {
            return stored.trim();
        }
        String derived = deriveNameFromEmail(getEmail());
        return derived.isEmpty() ? "Merchant" : derived;
    }

    public void setDisplayName(@NonNull String name) {
        String clean = name.trim();
        if (clean.isEmpty()) {
            clean = deriveNameFromEmail(getEmail());
        }
        prefs.edit().putString(KEY_DISPLAY_NAME, clean).apply();
    }

    @NonNull
    public static String deriveNameFromEmail(@Nullable String email) {
        if (email == null) {
            return "Merchant";
        }
        String clean = email.trim();
        int atIndex = clean.indexOf('@');
        String local = atIndex > 0 ? clean.substring(0, atIndex) : clean;
        if (local.isEmpty()) {
            return "Merchant";
        }
        String[] parts = local.replace('.', ' ').replace('_', ' ').replace('-', ' ').trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String part : parts) {
            if (part.isEmpty()) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append(' ');
            }
            if (part.length() == 1) {
                sb.append(part.toUpperCase(Locale.US));
            } else {
                sb.append(Character.toUpperCase(part.charAt(0)))
                        .append(part.substring(1).toLowerCase(Locale.US));
            }
        }
        String result = sb.toString().trim();
        return result.isEmpty() ? "Merchant" : result;
    }

    @NonNull
    public String getDeviceKey() {
        String v = prefs.getString(KEY_DEVICE_KEY, "");
        return v != null ? v : "";
    }

    @NonNull
    public String getMaskedDeviceKey() {
        String key = getDeviceKey();
        if (key.length() <= 8) {
            return key.isEmpty() ? "—" : "••••";
        }
        return key.substring(0, 4) + " •••• " + key.substring(key.length() - 4);
    }

    @NonNull
    public String getUid() {
        String v = prefs.getString(KEY_UID, "");
        return v != null ? v : "";
    }

    /**
     * Returns a stable lowercase hex ANDROID_ID per install.
     * Cached in SharedPreferences so it never changes between API calls.
     */
    @SuppressLint("HardwareIds")
    @NonNull
    public synchronized String getStableDeviceIp() {
        String cached = prefs.getString(KEY_DEVICE_IP, "");
        if (cached != null && !cached.trim().isEmpty()) {
            return cached.trim().toLowerCase(Locale.US);
        }

        String androidId = null;
        try {
            androidId = Settings.Secure.getString(
                    appContext.getContentResolver(),
                    Settings.Secure.ANDROID_ID
            );
        } catch (Exception ignored) {
        }

        String resolved;
        if (androidId != null && !androidId.trim().isEmpty()
                && !"9774d56d682e549c".equalsIgnoreCase(androidId.trim())) {
            resolved = androidId.trim().toLowerCase(Locale.US);
        } else {
            resolved = UUID.randomUUID().toString().replace("-", "")
                    .substring(0, 16).toLowerCase(Locale.US);
        }
        prefs.edit().putString(KEY_DEVICE_IP, resolved).apply();
        return resolved;
    }

    public void markSessionExpired(boolean expired) {
        prefs.edit().putBoolean(KEY_SESSION_EXPIRED, expired).apply();
    }

    public boolean isSessionExpired() {
        return prefs.getBoolean(KEY_SESSION_EXPIRED, false);
    }

    public void saveLastSyncSnapshot(
            long timestampMillis,
            int batteryPercent,
            @Nullable Double lat,
            @Nullable Double lng,
            @Nullable String address
    ) {
        SharedPreferences.Editor editor = prefs.edit()
                .putLong(KEY_LAST_SYNCED_AT, timestampMillis)
                .putInt(KEY_LAST_BATTERY, batteryPercent);
        if (lat != null && lng != null) {
            editor.putString(KEY_LAST_LAT, String.valueOf(lat))
                    .putString(KEY_LAST_LNG, String.valueOf(lng));
        }
        if (address != null && !address.trim().isEmpty()) {
            editor.putString(KEY_LAST_ADDRESS, address.trim());
        }
        editor.apply();
    }

    public long getLastSyncedAt() {
        return prefs.getLong(KEY_LAST_SYNCED_AT, 0L);
    }

    public int getBatteryAtLastSync() {
        return prefs.getInt(KEY_LAST_BATTERY, -1);
    }

    @Nullable
    public String getLastAddress() {
        String addr = prefs.getString(KEY_LAST_ADDRESS, null);
        return (addr == null || addr.trim().isEmpty()) ? null : addr;
    }

    public int getSyncIntervalMinutes() {
        int val = prefs.getInt(KEY_SYNC_INTERVAL_MIN, DEFAULT_INTERVAL_MINUTES);
        if (val != 4 && val != 15 && val != 30) {
            return DEFAULT_INTERVAL_MINUTES;
        }
        return val;
    }

    public void setSyncIntervalMinutes(int minutes) {
        prefs.edit().putInt(KEY_SYNC_INTERVAL_MIN, minutes).apply();
    }

    public boolean isSoundEnabled() {
        return prefs.getBoolean(KEY_SOUND_ENABLED, true);
    }

    public void setSoundEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_SOUND_ENABLED, enabled).apply();
    }

    public int getDarkMode() {
        return prefs.getInt(KEY_DARK_MODE, AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
    }

    public void setDarkMode(int mode) {
        prefs.edit().putInt(KEY_DARK_MODE, mode).apply();
        AppCompatDelegate.setDefaultNightMode(mode);
    }

    @NonNull
    public String getLightThemeColor() {
        String val = prefs.getString(KEY_LIGHT_THEME_COLOR, PALETTE_LAVENDER);
        return isValidPalette(val) ? val : PALETTE_LAVENDER;
    }

    public void setLightThemeColor(@NonNull String paletteKey) {
        prefs.edit().putString(KEY_LIGHT_THEME_COLOR,
                isValidPalette(paletteKey) ? paletteKey : PALETTE_LAVENDER).apply();
    }

    @NonNull
    public String getDarkThemeColor() {
        String val = prefs.getString(KEY_DARK_THEME_COLOR, PALETTE_LAVENDER);
        return isValidPalette(val) ? val : PALETTE_LAVENDER;
    }

    public void setDarkThemeColor(@NonNull String paletteKey) {
        prefs.edit().putString(KEY_DARK_THEME_COLOR,
                isValidPalette(paletteKey) ? paletteKey : PALETTE_LAVENDER).apply();
    }

    private static boolean isValidPalette(@Nullable String key) {
        return PALETTE_LAVENDER.equals(key)
                || PALETTE_OCEAN.equals(key)
                || PALETTE_INDIGO.equals(key)
                || PALETTE_SUNSET.equals(key)
                || PALETTE_CRIMSON.equals(key)
                || PALETTE_VIOLET.equals(key);
    }

    public void clearSession() {
        // Preserve stable device_ip and user theme/color preferences across logouts
        String deviceIp = getStableDeviceIp();
        int darkMode = getDarkMode();
        String lightColor = getLightThemeColor();
        String darkColor = getDarkThemeColor();
        prefs.edit()
                .clear()
                .putString(KEY_DEVICE_IP, deviceIp)
                .putInt(KEY_DARK_MODE, darkMode)
                .putString(KEY_LIGHT_THEME_COLOR, lightColor)
                .putString(KEY_DARK_THEME_COLOR, darkColor)
                .apply();
    }
}

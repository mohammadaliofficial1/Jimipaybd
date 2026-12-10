package com.alipaybd.site.util;

import androidx.annotation.NonNull;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Relative time, date grouping, and timestamp formatting utilities.
 */
public final class TimeUtils {

    private TimeUtils() {
    }

    @NonNull
    public static String getRelativeTime(long timestampMillis) {
        if (timestampMillis <= 0L) {
            return "Not synced yet";
        }
        long now = System.currentTimeMillis();
        long diff = now - timestampMillis;
        if (diff < 0) {
            diff = 0;
        }

        long seconds = diff / 1000L;
        if (seconds < 60) {
            return "Just now";
        }
        long minutes = seconds / 60L;
        if (minutes < 60) {
            return minutes + " min ago";
        }
        long hours = minutes / 60L;
        if (hours < 24) {
            return hours + (hours == 1 ? " hr ago" : " hrs ago");
        }
        long days = hours / 24L;
        if (days == 1) {
            return "Yesterday";
        }
        if (days < 7) {
            return days + " days ago";
        }
        return new SimpleDateFormat("dd MMM, hh:mm a", Locale.US).format(new Date(timestampMillis));
    }

    @NonNull
    public static String getDateGroupLabel(long timestampMillis) {
        Calendar target = Calendar.getInstance();
        target.setTimeInMillis(timestampMillis);

        Calendar today = Calendar.getInstance();
        if (isSameDay(target, today)) {
            return "Today";
        }

        Calendar yesterday = Calendar.getInstance();
        yesterday.add(Calendar.DAY_OF_YEAR, -1);
        if (isSameDay(target, yesterday)) {
            return "Yesterday";
        }

        return new SimpleDateFormat("dd MMM yyyy", Locale.US).format(new Date(timestampMillis));
    }

    public static long getStartOfTodayMillis() {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        return cal.getTimeInMillis();
    }

    @NonNull
    public static String formatFullTimestamp(long timestampMillis) {
        if (timestampMillis <= 0L) {
            return "—";
        }
        return new SimpleDateFormat("dd MMM yyyy, hh:mm:ss a", Locale.US).format(new Date(timestampMillis));
    }

    private static boolean isSameDay(@NonNull Calendar a, @NonNull Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR)
                && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }
}

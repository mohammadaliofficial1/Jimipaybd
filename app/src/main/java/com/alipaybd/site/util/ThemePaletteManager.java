package com.alipaybd.site.util;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Window;

import androidx.annotation.ColorInt;
import androidx.annotation.NonNull;
import androidx.annotation.StyleRes;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import com.alipaybd.site.R;
import com.alipaybd.site.auth.SessionManager;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Manages user-customizable theme palettes across both Light and Dark modes,
 * applying Material 3 theme overlays and creating light pastel screenshot-matched gradients.
 */
public final class ThemePaletteManager {

    private ThemePaletteManager() {
    }

    public static final class Palette {
        @NonNull public final String key;
        @NonNull public final String label;
        @StyleRes public final int overlayStyleRes;

        @ColorInt public final int lightSwatch;
        @ColorInt public final int darkSwatch;

        // Light mode tokens (airy, screenshot-matched light pastel cards & surfaces)
        @ColorInt public final int lightPrimary;
        @ColorInt public final int lightPrimaryDark;
        @ColorInt public final int lightAccent;
        @ColorInt public final int lightContainer;
        @ColorInt public final int lightScreenBg;
        @ColorInt public final int lightGradStart;
        @ColorInt public final int lightGradCenter;
        @ColorInt public final int lightGradEnd;
        @ColorInt public final int lightCardStroke;

        // Dark mode tokens
        @ColorInt public final int darkPrimary;
        @ColorInt public final int darkPrimaryDark;
        @ColorInt public final int darkAccent;
        @ColorInt public final int darkContainer;
        @ColorInt public final int darkScreenBg;
        @ColorInt public final int darkGradStart;
        @ColorInt public final int darkGradCenter;
        @ColorInt public final int darkGradEnd;
        @ColorInt public final int darkCardStroke;

        private Palette(
                @NonNull String key,
                @NonNull String label,
                @StyleRes int overlayStyleRes,
                @ColorInt int lightPrimary,
                @ColorInt int lightPrimaryDark,
                @ColorInt int lightAccent,
                @ColorInt int lightContainer,
                @ColorInt int lightScreenBg,
                @ColorInt int lightGradStart,
                @ColorInt int lightGradCenter,
                @ColorInt int lightGradEnd,
                @ColorInt int lightCardStroke,
                @ColorInt int darkPrimary,
                @ColorInt int darkPrimaryDark,
                @ColorInt int darkAccent,
                @ColorInt int darkContainer,
                @ColorInt int darkScreenBg,
                @ColorInt int darkGradStart,
                @ColorInt int darkGradCenter,
                @ColorInt int darkGradEnd,
                @ColorInt int darkCardStroke
        ) {
            this.key = key;
            this.label = label;
            this.overlayStyleRes = overlayStyleRes;
            this.lightSwatch = lightPrimary;
            this.darkSwatch = darkPrimary;
            this.lightPrimary = lightPrimary;
            this.lightPrimaryDark = lightPrimaryDark;
            this.lightAccent = lightAccent;
            this.lightContainer = lightContainer;
            this.lightScreenBg = lightScreenBg;
            this.lightGradStart = lightGradStart;
            this.lightGradCenter = lightGradCenter;
            this.lightGradEnd = lightGradEnd;
            this.lightCardStroke = lightCardStroke;
            this.darkPrimary = darkPrimary;
            this.darkPrimaryDark = darkPrimaryDark;
            this.darkAccent = darkAccent;
            this.darkContainer = darkContainer;
            this.darkScreenBg = darkScreenBg;
            this.darkGradStart = darkGradStart;
            this.darkGradCenter = darkGradCenter;
            this.darkGradEnd = darkGradEnd;
            this.darkCardStroke = darkCardStroke;
        }

        @ColorInt
        public int primary(boolean isDark) {
            return isDark ? darkPrimary : lightPrimary;
        }

        @ColorInt
        public int accent(boolean isDark) {
            return isDark ? darkAccent : lightAccent;
        }

        @ColorInt
        public int container(boolean isDark) {
            return isDark ? darkContainer : lightContainer;
        }

        @ColorInt
        public int screenBg(boolean isDark) {
            return isDark ? darkScreenBg : lightScreenBg;
        }

        @ColorInt
        public int cardStroke(boolean isDark) {
            return isDark ? darkCardStroke : lightCardStroke;
        }

        @ColorInt
        public int statusBarColor(boolean isDark) {
            return isDark ? darkScreenBg : lightScreenBg;
        }

        @NonNull
        public int[] gradientColors(boolean isDark) {
            return isDark
                    ? new int[]{darkGradStart, darkGradCenter, darkGradEnd}
                    : new int[]{lightGradStart, lightGradCenter, lightGradEnd};
        }
    }

    private static final List<Palette> ALL_PALETTES = Collections.unmodifiableList(Arrays.asList(
            // #1 Default: Ice Lavender (matches white -> soft lavender screenshot)
            new Palette(
                    SessionManager.PALETTE_LAVENDER, "Lavender",
                    R.style.ThemeOverlay_AliPayBD_Lavender,
                    0xFF5B63F5, 0xFF4338CA, 0xFF6366F1, 0xFFEAEDFF, 0xFFF7F8FD,
                    0xFFFFFFFF, 0xFFF5F7FF, 0xFFE5EAFF, 0xFFDCE2FA,
                    0xFF818CF8, 0xFF312E81, 0xFFA5B4FC, 0xFF23205C, 0xFF0B0D18,
                    0xFF171A33, 0xFF21264D, 0xFF2B3166, 0xFF2D3359
            ),
            // #2 Sky Blue
            new Palette(
                    SessionManager.PALETTE_OCEAN, "Sky Blue",
                    R.style.ThemeOverlay_AliPayBD_Ocean,
                    0xFF0284C7, 0xFF0369A1, 0xFF0EA5E9, 0xFFE0F2FE, 0xFFF5FAFF,
                    0xFFFFFFFF, 0xFFF2F9FF, 0xFFE0F1FF, 0xFFD2E8FA,
                    0xFF38BDF8, 0xFF0C4A6E, 0xFF7DD3FC, 0xFF0C3652, 0xFF081018,
                    0xFF0A2438, 0xFF0E324D, 0xFF134366, 0xFF1B3A54
            ),
            // #3 Royal Indigo
            new Palette(
                    SessionManager.PALETTE_INDIGO, "Indigo",
                    R.style.ThemeOverlay_AliPayBD_Indigo,
                    0xFF4F46E5, 0xFF4338CA, 0xFFEC4899, 0xFFE0E7FF, 0xFFF6F7FF,
                    0xFFFFFFFF, 0xFFF4F4FF, 0xFFE2E6FF, 0xFFD5DCFA,
                    0xFFA5B4FC, 0xFF312E81, 0xFFF472B6, 0xFF23205C, 0xFF0B0C1A,
                    0xFF1A1842, 0xFF26225E, 0xFF332D7A, 0xFF2E2A5E
            ),
            // #4 Soft Peach / Sunset
            new Palette(
                    SessionManager.PALETTE_SUNSET, "Peach",
                    R.style.ThemeOverlay_AliPayBD_Sunset,
                    0xFFEA580C, 0xFFC2410C, 0xFFF59E0B, 0xFFFFEDD5, 0xFFFFF9F5,
                    0xFFFFFFFF, 0xFFFFF7F0, 0xFFFFE8D6, 0xFFFADBC4,
                    0xFFFB923C, 0xFF7C2D12, 0xFFFBBF24, 0xFF4A1D0B, 0xFF140D0A,
                    0xFF33150B, 0xFF4A1D0E, 0xFF632712, 0xFF4F2415
            ),
            // #5 Soft Rose / Crimson
            new Palette(
                    SessionManager.PALETTE_CRIMSON, "Rose",
                    R.style.ThemeOverlay_AliPayBD_Crimson,
                    0xFFE11D48, 0xFFBE123C, 0xFFF43F5E, 0xFFFFE4E6, 0xFFFFF7F9,
                    0xFFFFFFFF, 0xFFFFF4F6, 0xFFFFE3E9, 0xFFFAD2DC,
                    0xFFFB7185, 0xFF881337, 0xFFFDA4AF, 0xFF4C0D21, 0xFF150A0E,
                    0xFF360B1A, 0xFF4F1025, 0xFF691632, 0xFF4F162A
            ),
            // #6 Soft Violet
            new Palette(
                    SessionManager.PALETTE_VIOLET, "Violet",
                    R.style.ThemeOverlay_AliPayBD_Violet,
                    0xFF7C3AED, 0xFF6D28D9, 0xFFA855F7, 0xFFEDE9FE, 0xFFF9F6FF,
                    0xFFFFFFFF, 0xFFF8F4FF, 0xFFECE4FF, 0xFFE0D4FA,
                    0xFFC084FC, 0xFF581C87, 0xFFE879F9, 0xFF3B1563, 0xFF100A18,
                    0xFF280B47, 0xFF3B1066, 0xFF4F1687, 0xFF3F1966
            )
    ));

    @NonNull
    public static List<Palette> getAllPalettes() {
        return ALL_PALETTES;
    }

    @NonNull
    public static Palette findByKey(@NonNull String key) {
        for (Palette p : ALL_PALETTES) {
            if (p.key.equals(key)) {
                return p;
            }
        }
        return ALL_PALETTES.get(0);
    }

    public static boolean isNightModeActive(@NonNull Context context) {
        int uiMode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return uiMode == Configuration.UI_MODE_NIGHT_YES;
    }

    @NonNull
    public static Palette resolveActivePalette(@NonNull Context context) {
        SessionManager sm = new SessionManager(context);
        boolean isDark = isNightModeActive(context);
        String key = isDark ? sm.getDarkThemeColor() : sm.getLightThemeColor();
        return findByKey(key);
    }

    /**
     * Must be called in Activity.onCreate() BEFORE setContentView() to apply the chosen
     * Light or Dark Material 3 color overlay and status bar tint.
     */
    public static void applyActivityTheme(@NonNull Activity activity) {
        boolean isDark = isNightModeActive(activity);
        Palette palette = resolveActivePalette(activity);
        activity.getTheme().applyStyle(palette.overlayStyleRes, true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            Window window = activity.getWindow();
            if (window != null) {
                window.setStatusBarColor(palette.statusBarColor(isDark));
                WindowInsetsControllerCompat controller =
                        WindowCompat.getInsetsController(window, window.getDecorView());
                if (controller != null) {
                    controller.setAppearanceLightStatusBars(!isDark);
                }
            }
        }
    }

    /**
     * Toggles between Light and Dark mode immediately from anywhere in the app.
     */
    public static void toggleLightDark(@NonNull Activity activity) {
        SessionManager sm = new SessionManager(activity);
        boolean currentlyDark = isNightModeActive(activity);
        int targetMode = currentlyDark
                ? AppCompatDelegate.MODE_NIGHT_NO
                : AppCompatDelegate.MODE_NIGHT_YES;
        sm.setDarkMode(targetMode);
    }

    @NonNull
    public static GradientDrawable createHeroGradient(@NonNull Context context, float cornerRadiusDp) {
        boolean isDark = isNightModeActive(context);
        Palette palette = resolveActivePalette(context);
        GradientDrawable gd = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                palette.gradientColors(isDark)
        );
        float density = context.getResources().getDisplayMetrics().density;
        if (cornerRadiusDp > 0f) {
            gd.setCornerRadius(cornerRadiusDp * density);
        }
        gd.setStroke(Math.max(1, Math.round(1f * density)), palette.cardStroke(isDark));
        return gd;
    }

    @NonNull
    public static GradientDrawable createSoftCircle(@NonNull Context context) {
        boolean isDark = isNightModeActive(context);
        Palette palette = resolveActivePalette(context);
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(palette.container(isDark));
        return gd;
    }

    @NonNull
    public static ColorStateList createNavIconColorStateList(@NonNull Context context) {
        boolean isDark = isNightModeActive(context);
        Palette palette = resolveActivePalette(context);
        int activeColor = palette.primary(isDark);
        int inactiveColor = isDark ? 0xFF94A3B8 : 0xFF64748B;
        return new ColorStateList(
                new int[][]{
                        new int[]{android.R.attr.state_checked},
                        new int[]{}
                },
                new int[]{activeColor, inactiveColor}
        );
    }

    @ColorInt
    public static int contrastIconOn(@ColorInt int bgColor) {
        double luminance = (0.299 * Color.red(bgColor)
                + 0.587 * Color.green(bgColor)
                + 0.114 * Color.blue(bgColor)) / 255.0;
        return luminance > 0.6 ? 0xFF0F172A : Color.WHITE;
    }
}

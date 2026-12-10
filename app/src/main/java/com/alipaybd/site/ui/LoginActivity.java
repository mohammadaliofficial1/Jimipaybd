package com.alipaybd.site.ui;

import android.content.Intent;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Patterns;
import android.view.View;
import android.view.inputmethod.EditorInfo;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;

import com.alipaybd.site.R;
import com.alipaybd.site.auth.SessionManager;
import com.alipaybd.site.databinding.ActivityLoginBinding;
import com.alipaybd.site.network.ApiConfig;
import com.alipaybd.site.network.ApiResult;
import com.alipaybd.site.network.ApiService;
import com.alipaybd.site.sync.DeviceStatusCollector;
import com.alipaybd.site.util.Animations;
import com.alipaybd.site.util.ThemePaletteManager;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Merchant login screen calling POST /api/device-connect off the main thread.
 */
public final class LoginActivity extends AppCompatActivity {

    private static final String DEVELOPER_FACEBOOK_URL = "https://facebook.com/mohammadaliofficial11";

    private ActivityLoginBinding binding;
    private SessionManager sessionManager;
    private ApiService apiService;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private boolean isLoading = false;
    private android.animation.ObjectAnimator developedByBounceAnim;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemePaletteManager.applyActivityTheme(this);
        super.onCreate(savedInstanceState);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        sessionManager = new SessionManager(this);
        apiService = new ApiService(this);

        if (!sessionManager.getEmail().isEmpty()) {
            binding.etEmail.setText(sessionManager.getEmail());
        }

        applyThemeStyling();
        setupListeners();
        startDeveloperBounceAnimation();
    }

    private void startDeveloperBounceAnimation() {
        float offsetPx = -5.5f * getResources().getDisplayMetrics().density;
        developedByBounceAnim = android.animation.ObjectAnimator.ofFloat(
                binding.tvDevelopedBy, "translationY", 0f, offsetPx
        );
        developedByBounceAnim.setDuration(1100L);
        developedByBounceAnim.setRepeatMode(android.animation.ValueAnimator.REVERSE);
        developedByBounceAnim.setRepeatCount(android.animation.ValueAnimator.INFINITE);
        developedByBounceAnim.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
        developedByBounceAnim.start();
    }

    private void applyThemeStyling() {
        boolean isDark = ThemePaletteManager.isNightModeActive(this);
        ThemePaletteManager.Palette palette = ThemePaletteManager.resolveActivePalette(this);
        int primaryColor = palette.primary(isDark);

        binding.rootLogin.setBackgroundColor(palette.screenBg(isDark));
        binding.layoutLoginHeader.setBackground(ThemePaletteManager.createHeroGradient(this, 0f));
        binding.btnThemeToggleLogin.setImageResource(isDark ? R.drawable.ic_sun : R.drawable.ic_moon);
        binding.btnThemeToggleLogin.setColorFilter(isDark ? 0xFFFFFFFF : primaryColor);
        binding.viewLoginDecorCircle.setBackground(ThemePaletteManager.createSoftCircle(this));

        binding.tvLoginAppName.setTextColor(isDark ? 0xFFFFFFFF : 0xFF0F172A);
        binding.tvLoginSubtitle.setTextColor(isDark ? 0xFFCBD5E1 : 0xFF475569);

        binding.tvGetKeyLink.setTextColor(primaryColor);
        binding.tvDevelopedBy.setTextColor(primaryColor);
        binding.tvDevelopedBy.setPaintFlags(
                binding.tvDevelopedBy.getPaintFlags() | Paint.UNDERLINE_TEXT_FLAG
        );
    }

    private void setupListeners() {
        TextWatcher clearErrorWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                binding.tilEmail.setError(null);
                binding.tilDeviceKey.setError(null);
                binding.cardError.setVisibility(View.GONE);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        };
        binding.etEmail.addTextChangedListener(clearErrorWatcher);
        binding.etDeviceKey.addTextChangedListener(clearErrorWatcher);

        binding.etDeviceKey.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptLogin();
                return true;
            }
            return false;
        });

        binding.btnThemeToggleLogin.setOnClickListener(v -> ThemePaletteManager.toggleLightDark(this));
        binding.btnConnect.setOnClickListener(v -> attemptLogin());
        binding.tvGetKeyLink.setOnClickListener(v -> openUrlInBrowser(ApiConfig.PORTAL_URL));
        binding.tvDevelopedBy.setOnClickListener(v -> openUrlInBrowser(DEVELOPER_FACEBOOK_URL));
    }

    private void openUrlInBrowser(@NonNull String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
        } catch (Exception ignored) {
        }
    }

    private void attemptLogin() {
        if (isLoading) {
            return;
        }
        String email = textOf(binding.etEmail.getText());
        String key = textOf(binding.etDeviceKey.getText());

        boolean valid = true;
        if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            binding.tilEmail.setError(getString(R.string.error_invalid_email));
            valid = false;
        }
        if (key.isEmpty()) {
            binding.tilDeviceKey.setError(getString(R.string.error_empty_key));
            valid = false;
        }
        if (!valid) {
            Animations.shake(binding.cardLoginForm);
            return;
        }

        setLoadingState(true);
        final String stableDeviceIp = sessionManager.getStableDeviceIp();

        executor.execute(() -> {
            DeviceStatusCollector collector = new DeviceStatusCollector(this);
            DeviceStatusCollector.Telemetry telemetry = collector.collectQuick();
            ApiResult result = apiService.deviceConnect(email, key, stableDeviceIp, telemetry);

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                setLoadingState(false);
                if (result.ok) {
                    String uid = result.message;
                    sessionManager.saveSession(email, key, uid, stableDeviceIp, result.userName);
                    sessionManager.saveLastSyncSnapshot(
                            System.currentTimeMillis(),
                            telemetry.batteryPercent,
                            telemetry.latitude,
                            telemetry.longitude,
                            null
                    );
                    Intent mainIntent = new Intent(LoginActivity.this, MainActivity.class);
                    mainIntent.putExtra(MainActivity.EXTRA_JUST_LOGGED_IN, true);
                    startActivity(mainIntent);
                    overridePendingTransition(R.anim.slide_in_right, R.anim.slide_out_left);
                    finish();
                } else {
                    showInlineError(result.message);
                }
            });
        });
    }

    private void setLoadingState(boolean loading) {
        isLoading = loading;
        binding.btnConnect.setEnabled(!loading);
        binding.btnConnect.setText(loading ? "" : getString(R.string.btn_connect));
        binding.progressConnect.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.etEmail.setEnabled(!loading);
        binding.etDeviceKey.setEnabled(!loading);
    }

    private void showInlineError(@NonNull String message) {
        binding.tvError.setText(message);
        binding.cardError.setVisibility(View.VISIBLE);
        Animations.shake(binding.cardLoginForm);
    }

    @NonNull
    private static String textOf(Editable e) {
        return e != null ? e.toString().trim() : "";
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (developedByBounceAnim != null) {
            developedByBounceAnim.cancel();
        }
        executor.shutdownNow();
    }
}

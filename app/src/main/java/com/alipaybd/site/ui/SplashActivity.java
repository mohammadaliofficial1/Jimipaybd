package com.alipaybd.site.ui;

import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

import androidx.appcompat.app.AppCompatActivity;

import com.alipaybd.site.R;
import com.alipaybd.site.auth.SessionManager;
import com.alipaybd.site.databinding.ActivitySplashBinding;

/**
 * Animated splash screen (~1.0s) routing immediately to LoginActivity or MainActivity.
 */
@SuppressLint("CustomSplashScreen")
public final class SplashActivity extends AppCompatActivity {

    private static final long SPLASH_DELAY_MS = 1000L;
    private ActivitySplashBinding binding;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable routeRunnable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        com.alipaybd.site.util.ThemePaletteManager.applyActivityTheme(this);
        super.onCreate(savedInstanceState);
        binding = ActivitySplashBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        boolean isDark = com.alipaybd.site.util.ThemePaletteManager.isNightModeActive(this);
        binding.getRoot().setBackground(com.alipaybd.site.util.ThemePaletteManager.createHeroGradient(this, 0f));
        binding.tvAppName.setTextColor(isDark ? 0xFFFFFFFF : 0xFF0F172A);
        binding.tvTagline.setTextColor(isDark ? 0xFFCBD5E1 : 0xFF475569);

        playIntroAnimation();

        SessionManager sessionManager = new SessionManager(this);
        routeRunnable = () -> {
            Intent next = sessionManager.isLoggedIn()
                    ? new Intent(SplashActivity.this, MainActivity.class)
                    : new Intent(SplashActivity.this, LoginActivity.class);
            startActivity(next);
            overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
            finish();
        };
        handler.postDelayed(routeRunnable, SPLASH_DELAY_MS);
    }

    private void playIntroAnimation() {
        binding.cardLogo.setScaleX(0.7f);
        binding.cardLogo.setScaleY(0.7f);
        binding.cardLogo.setAlpha(0f);
        binding.tvAppName.setAlpha(0f);
        binding.tvTagline.setAlpha(0f);

        ObjectAnimator sx = ObjectAnimator.ofFloat(binding.cardLogo, "scaleX", 0.7f, 1f);
        ObjectAnimator sy = ObjectAnimator.ofFloat(binding.cardLogo, "scaleY", 0.7f, 1f);
        ObjectAnimator la = ObjectAnimator.ofFloat(binding.cardLogo, "alpha", 0f, 1f);
        sx.setInterpolator(new OvershootInterpolator(1.3f));
        sy.setInterpolator(new OvershootInterpolator(1.3f));

        ObjectAnimator titleAlpha = ObjectAnimator.ofFloat(binding.tvAppName, "alpha", 0f, 1f);
        ObjectAnimator tagAlpha = ObjectAnimator.ofFloat(binding.tvTagline, "alpha", 0f, 1f);
        titleAlpha.setStartDelay(180);
        tagAlpha.setStartDelay(280);

        AnimatorSet set = new AnimatorSet();
        set.setDuration(450);
        set.setInterpolator(new DecelerateInterpolator());
        set.playTogether(sx, sy, la, titleAlpha, tagAlpha);
        set.start();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (routeRunnable != null) {
            handler.removeCallbacks(routeRunnable);
        }
    }
}

package com.alipaybd.site.util;

import android.animation.ValueAnimator;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.animation.Animation;
import android.view.animation.AnimationUtils;
import android.view.animation.DecelerateInterpolator;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;

import com.alipaybd.site.R;

import java.util.Locale;

/**
 * UI animation helpers: count-up numbers, shake on error, pulse dot, and AVD playback.
 */
public final class Animations {

    private Animations() {
    }

    public static void animateIntCounter(@NonNull TextView view, int target) {
        int start = 0;
        try {
            String current = view.getText().toString().replaceAll("[^0-9]", "");
            if (!current.isEmpty()) {
                start = Integer.parseInt(current);
            }
        } catch (Exception ignored) {
            start = 0;
        }
        if (start == target) {
            view.setText(String.valueOf(target));
            return;
        }
        ValueAnimator animator = ValueAnimator.ofInt(start, target);
        animator.setDuration(420);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(a -> view.setText(String.valueOf((int) a.getAnimatedValue())));
        animator.start();
    }

    public static void animateCurrencyCounter(@NonNull TextView view, double target) {
        ValueAnimator animator = ValueAnimator.ofFloat(0f, (float) target);
        animator.setDuration(520);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(a -> {
            float val = (float) a.getAnimatedValue();
            view.setText(String.format(Locale.US, "৳%,.0f", val));
        });
        animator.start();
    }

    public static void shake(@NonNull View view) {
        Animation anim = AnimationUtils.loadAnimation(view.getContext(), R.anim.shake);
        view.startAnimation(anim);
    }

    public static void startPulse(@NonNull View view) {
        if (view.getAnimation() == null) {
            Animation pulse = AnimationUtils.loadAnimation(view.getContext(), R.anim.pulse);
            view.startAnimation(pulse);
        }
    }

    public static void stopPulse(@NonNull View view) {
        view.clearAnimation();
    }

    public static void playAnimatedVector(@NonNull ImageView imageView) {
        Drawable drawable = imageView.getDrawable();
        if (drawable instanceof Animatable) {
            ((Animatable) drawable).start();
        }
    }
}

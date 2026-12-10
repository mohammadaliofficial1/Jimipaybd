package com.alipaybd.site.ui;

import android.Manifest;
import android.os.Build;
import android.view.LayoutInflater;

import androidx.activity.result.ActivityResultLauncher;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

import com.alipaybd.site.R;
import com.alipaybd.site.databinding.BottomSheetPermissionRationaleBinding;
import com.alipaybd.site.util.Permissions;
import com.google.android.material.bottomsheet.BottomSheetDialog;

/**
 * Displays a Material 3 bottom-sheet rationale before invoking runtime system permission dialogs,
 * and deep-links to App Settings if permanently denied ("Don't ask again").
 */
public final class PermissionFlowHelper {

    public interface CompletionCallback {
        void onFlowComplete();
    }

    private final AppCompatActivity activity;
    private final ActivityResultLauncher<String[]> permissionLauncher;
    private CompletionCallback pendingCallback;
    private int currentStep = 0;

    public PermissionFlowHelper(
            @NonNull AppCompatActivity activity,
            @NonNull ActivityResultLauncher<String[]> permissionLauncher
    ) {
        this.activity = activity;
        this.permissionLauncher = permissionLauncher;
    }

    public void startFlowIfNeeded(@NonNull CompletionCallback callback) {
        this.pendingCallback = callback;
        this.currentStep = 0;
        advanceStep();
    }

    public void onPermissionsResult() {
        advanceStep();
    }

    public void showSingleRationale(
            @DrawableRes int iconRes,
            @StringRes int titleRes,
            @StringRes int descRes,
            @NonNull String[] perms,
            @NonNull Runnable onSkip
    ) {
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        boolean permanentlyDenied = isAnyPermanentlyDenied(perms);

        BottomSheetDialog dialog = new BottomSheetDialog(activity);
        BottomSheetPermissionRationaleBinding b =
                BottomSheetPermissionRationaleBinding.inflate(LayoutInflater.from(activity));
        b.ivPermIcon.setImageResource(iconRes);
        b.tvPermTitle.setText(titleRes);
        b.tvPermDesc.setText(descRes);
        b.btnPermAllow.setText(permanentlyDenied ? R.string.perm_open_settings : R.string.perm_allow);

        b.btnPermAllow.setOnClickListener(v -> {
            dialog.dismiss();
            if (permanentlyDenied) {
                Permissions.openAppSettings(activity);
                onSkip.run();
            } else {
                permissionLauncher.launch(perms);
            }
        });

        b.btnPermSkip.setOnClickListener(v -> {
            dialog.dismiss();
            onSkip.run();
        });

        dialog.setCancelable(true);
        dialog.setOnCancelListener(d -> onSkip.run());
        dialog.setContentView(b.getRoot());
        dialog.show();
    }

    private void advanceStep() {
        while (currentStep < 3) {
            int step = currentStep++;
            if (step == 0 && !Permissions.hasSmsPermissions(activity)) {
                showSingleRationale(
                        R.drawable.ic_sms,
                        R.string.perm_sms_title,
                        R.string.perm_sms_desc,
                        new String[]{Manifest.permission.RECEIVE_SMS, Manifest.permission.READ_SMS},
                        this::advanceStep
                );
                return;
            }
            if (step == 1 && !Permissions.hasLocationPermission(activity)) {
                showSingleRationale(
                        R.drawable.ic_location,
                        R.string.perm_location_title,
                        R.string.perm_location_desc,
                        new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION},
                        this::advanceStep
                );
                return;
            }
            if (step == 2 && !Permissions.hasNotificationPermission(activity)
                    && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                showSingleRationale(
                        R.drawable.ic_notifications,
                        R.string.perm_notif_title,
                        R.string.perm_notif_desc,
                        new String[]{Manifest.permission.POST_NOTIFICATIONS},
                        this::advanceStep
                );
                return;
            }
        }
        if (pendingCallback != null) {
            CompletionCallback cb = pendingCallback;
            pendingCallback = null;
            cb.onFlowComplete();
        }
    }

    private boolean isAnyPermanentlyDenied(@NonNull String[] perms) {
        // Note: on first launch shouldShowRequestPermissionRationale returns false before asking;
        // we track whether we already asked once in SharedPreferences.
        android.content.SharedPreferences sp = activity.getSharedPreferences("perm_track", 0);
        for (String p : perms) {
            boolean askedBefore = sp.getBoolean("asked_" + p, false);
            if (askedBefore && !ActivityCompat.shouldShowRequestPermissionRationale(activity, p)) {
                return true;
            }
        }
        android.content.SharedPreferences.Editor ed = sp.edit();
        for (String p : perms) {
            ed.putBoolean("asked_" + p, true);
        }
        ed.apply();
        return false;
    }
}

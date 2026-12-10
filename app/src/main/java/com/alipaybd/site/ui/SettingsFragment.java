package com.alipaybd.site.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.alipaybd.site.BuildConfig;
import com.alipaybd.site.R;
import com.alipaybd.site.auth.SessionManager;
import com.alipaybd.site.data.MessageDao;
import com.alipaybd.site.databinding.FragmentSettingsBinding;
import com.alipaybd.site.sync.PaySmsService;
import com.alipaybd.site.sync.QueueProcessor;
import com.alipaybd.site.util.Permissions;
import com.alipaybd.site.util.ThemePaletteManager;
import com.alipaybd.site.util.TimeUtils;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Settings fragment displaying merchant profile (with editable display name),
 * permissions health check with Fix actions, OEM background tips,
 * Light & Dark mode + per-mode color customization, interval/sound toggles, queue sync, and logout.
 */
public final class SettingsFragment extends Fragment {

    private FragmentSettingsBinding binding;
    private SessionManager sessionManager;
    private MessageDao messageDao;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentSettingsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        sessionManager = new SessionManager(requireContext());
        messageDao = new MessageDao(requireContext());

        applyThemeStyling();
        bindProfile();
        setupPreferences();
        setupColorPickers();
        setupActionButtons();
        refreshPermissionsUi();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (binding != null) {
            binding.tvProfileName.setText(sessionManager.getDisplayName());
        }
        refreshPermissionsUi();
        refreshDynamicCounts();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && isAdded() && binding != null) {
            binding.tvProfileName.setText(sessionManager.getDisplayName());
            refreshDynamicCounts();
        }
    }

    private void applyThemeStyling() {
        Context ctx = requireContext();
        boolean isDark = ThemePaletteManager.isNightModeActive(ctx);
        ThemePaletteManager.Palette palette = ThemePaletteManager.resolveActivePalette(ctx);
        binding.getRoot().setBackgroundColor(palette.screenBg(isDark));
    }

    private void bindProfile() {
        binding.tvProfileName.setText(sessionManager.getDisplayName());
        binding.tvProfileEmail.setText(sessionManager.getEmail());
        binding.tvProfileKey.setText("Key: " + sessionManager.getMaskedDeviceKey());
        binding.tvDeviceModelInfo.setText(
                Build.MANUFACTURER + " " + Build.MODEL + " • Android " + Build.VERSION.RELEASE
        );
        binding.tvAppVersion.setText("v" + BuildConfig.VERSION_NAME);
        binding.btnEditProfileName.setOnClickListener(v -> showEditNameDialog());
        refreshDynamicCounts();
    }

    private void showEditNameDialog() {
        Context ctx = requireContext();
        FrameLayout container = new FrameLayout(ctx);
        int pad = (int) (20 * ctx.getResources().getDisplayMetrics().density);
        container.setPadding(pad, pad / 2, pad, 0);

        final EditText input = new EditText(ctx);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setHint(R.string.hint_display_name);
        input.setText(sessionManager.getDisplayName());
        input.setSelection(input.getText().length());
        container.addView(input);

        new MaterialAlertDialogBuilder(ctx)
                .setTitle(R.string.edit_name_title)
                .setView(container)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.btn_save, (dialog, which) -> {
                    String updated = input.getText() != null ? input.getText().toString().trim() : "";
                    if (!updated.isEmpty()) {
                        sessionManager.setDisplayName(updated);
                        binding.tvProfileName.setText(sessionManager.getDisplayName());
                    }
                })
                .show();
    }

    private void refreshDynamicCounts() {
        if (binding == null || !isAdded()) {
            return;
        }
        long last = sessionManager.getLastSyncedAt();
        binding.tvSettingsLastSync.setText("Last sync: " + TimeUtils.getRelativeTime(last));

        executor.execute(() -> {
            int queued = messageDao.getTotalQueuedCountAll();
            mainHandler.post(() -> {
                if (binding == null || !isAdded()) return;
                String label = getString(R.string.btn_sync_queue) + (queued > 0 ? " (" + queued + ")" : "");
                binding.btnSyncQueueNow.setText(label);
            });
        });
    }

    public void refreshPermissionsUi() {
        if (binding == null || !isAdded()) {
            return;
        }
        setPermRow(Permissions.hasSmsPermissions(requireContext()), binding.tvPermSmsStatus, binding.btnFixSms);
        setPermRow(Permissions.hasLocationPermission(requireContext()), binding.tvPermLocationStatus, binding.btnFixLocation);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            binding.rowPermNotifications.setVisibility(View.VISIBLE);
            setPermRow(Permissions.hasNotificationPermission(requireContext()), binding.tvPermNotifStatus, binding.btnFixNotif);
        } else {
            binding.rowPermNotifications.setVisibility(View.GONE);
        }

        setPermRow(Permissions.isIgnoringBatteryOptimizations(requireContext()),
                binding.tvPermBatteryStatus, binding.btnFixBattery);
    }

    private void setPermRow(boolean granted, @NonNull TextView statusTv, @NonNull View fixBtn) {
        statusTv.setText(granted ? R.string.perm_granted : R.string.perm_missing);
        statusTv.setTextColor(ContextCompat.getColor(
                requireContext(), granted ? R.color.status_online : R.color.status_pending));
        fixBtn.setVisibility(granted ? View.GONE : View.VISIBLE);
    }

    private void setupPreferences() {
        int interval = sessionManager.getSyncIntervalMinutes();
        if (interval == 15) {
            binding.chip15Min.setChecked(true);
        } else if (interval == 30) {
            binding.chip30Min.setChecked(true);
        } else {
            binding.chip4Min.setChecked(true);
        }

        binding.chipGroupInterval.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            int mins = 4;
            if (id == R.id.chip15Min) mins = 15;
            else if (id == R.id.chip30Min) mins = 30;
            sessionManager.setSyncIntervalMinutes(mins);
            PaySmsService.reschedule(requireContext());
        });

        binding.switchSound.setChecked(sessionManager.isSoundEnabled());
        binding.switchSound.setOnCheckedChangeListener((btn, isChecked) -> sessionManager.setSoundEnabled(isChecked));

        int mode = sessionManager.getDarkMode();
        if (mode == AppCompatDelegate.MODE_NIGHT_NO) {
            binding.chipThemeLight.setChecked(true);
        } else if (mode == AppCompatDelegate.MODE_NIGHT_YES) {
            binding.chipThemeDark.setChecked(true);
        } else {
            binding.chipThemeSystem.setChecked(true);
        }

        binding.chipGroupTheme.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            int targetMode = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
            if (id == R.id.chipThemeLight) targetMode = AppCompatDelegate.MODE_NIGHT_NO;
            else if (id == R.id.chipThemeDark) targetMode = AppCompatDelegate.MODE_NIGHT_YES;
            if (targetMode != sessionManager.getDarkMode()) {
                sessionManager.setDarkMode(targetMode);
            }
        });
    }

    private void setupColorPickers() {
        renderSwatchRow(
                binding.layoutLightColorSwatches,
                sessionManager.getLightThemeColor(),
                true
        );
        renderSwatchRow(
                binding.layoutDarkColorSwatches,
                sessionManager.getDarkThemeColor(),
                false
        );
    }

    private void renderSwatchRow(
            @NonNull LinearLayout container,
            @NonNull String selectedKey,
            boolean forLightMode
    ) {
        container.removeAllViews();
        Context ctx = requireContext();
        float density = ctx.getResources().getDisplayMetrics().density;
        int touchSize = (int) (48 * density);
        int circleSize = (int) (36 * density);
        int checkSize = (int) (18 * density);
        int ringStroke = (int) (2.5f * density);

        for (ThemePaletteManager.Palette palette : ThemePaletteManager.getAllPalettes()) {
            boolean isSelected = palette.key.equals(selectedKey);
            int swatchColor = forLightMode ? palette.lightSwatch : palette.darkSwatch;

            FrameLayout touchWrapper = new FrameLayout(ctx);
            LinearLayout.LayoutParams wrapperLp = new LinearLayout.LayoutParams(0, touchSize, 1f);
            touchWrapper.setLayoutParams(wrapperLp);
            touchWrapper.setContentDescription((forLightMode ? "Light " : "Dark ") + palette.label);

            GradientDrawable circle = new GradientDrawable();
            circle.setShape(GradientDrawable.OVAL);
            circle.setColor(swatchColor);
            if (isSelected) {
                int ringColor = ContextCompat.getColor(ctx, R.color.text_primary);
                circle.setStroke(ringStroke, ringColor);
            }

            View colorDot = new View(ctx);
            FrameLayout.LayoutParams dotLp = new FrameLayout.LayoutParams(circleSize, circleSize, Gravity.CENTER);
            colorDot.setLayoutParams(dotLp);
            colorDot.setBackground(circle);
            touchWrapper.addView(colorDot);

            if (isSelected) {
                ImageView check = new ImageView(ctx);
                FrameLayout.LayoutParams checkLp = new FrameLayout.LayoutParams(checkSize, checkSize, Gravity.CENTER);
                check.setLayoutParams(checkLp);
                check.setImageResource(R.drawable.ic_check);
                check.setImageTintList(ColorStateList.valueOf(ThemePaletteManager.contrastIconOn(swatchColor)));
                check.setContentDescription(null);
                touchWrapper.addView(check);
            }

            touchWrapper.setOnClickListener(v -> onColorSelected(palette, forLightMode));
            container.addView(touchWrapper);
        }
    }

    private void onColorSelected(@NonNull ThemePaletteManager.Palette palette, boolean forLightMode) {
        boolean currentlyDark = ThemePaletteManager.isNightModeActive(requireContext());
        if (forLightMode) {
            if (!palette.key.equals(sessionManager.getLightThemeColor())) {
                sessionManager.setLightThemeColor(palette.key);
                if (!currentlyDark && getActivity() != null) {
                    getActivity().recreate();
                } else {
                    renderSwatchRow(binding.layoutLightColorSwatches, palette.key, true);
                    Toast.makeText(requireContext(), R.string.color_saved_for_light, Toast.LENGTH_SHORT).show();
                }
            }
        } else {
            if (!palette.key.equals(sessionManager.getDarkThemeColor())) {
                sessionManager.setDarkThemeColor(palette.key);
                if (currentlyDark && getActivity() != null) {
                    getActivity().recreate();
                } else {
                    renderSwatchRow(binding.layoutDarkColorSwatches, palette.key, false);
                    Toast.makeText(requireContext(), R.string.color_saved_for_dark, Toast.LENGTH_SHORT).show();
                }
            }
        }
    }

    private void setupActionButtons() {
        View.OnClickListener fixRuntimePermListener = v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).requestRuntimePermissionsFlow();
            } else {
                Permissions.openAppSettings(requireContext());
            }
        };
        binding.btnFixSms.setOnClickListener(fixRuntimePermListener);
        binding.btnFixLocation.setOnClickListener(fixRuntimePermListener);
        binding.btnFixNotif.setOnClickListener(fixRuntimePermListener);
        binding.btnFixBattery.setOnClickListener(v -> Permissions.requestIgnoreBatteryOptimization(requireContext()));

        binding.btnSyncQueueNow.setOnClickListener(v -> {
            binding.btnSyncQueueNow.setEnabled(false);
            executor.execute(() -> {
                int uploaded = QueueProcessor.getInstance(requireContext()).processQueueSync(true);
                mainHandler.post(() -> {
                    if (binding == null || !isAdded()) return;
                    binding.btnSyncQueueNow.setEnabled(true);
                    refreshDynamicCounts();
                    Toast.makeText(
                            requireContext(),
                            uploaded > 0 ? "Synced " + uploaded + " queued item(s)" : "Queue is up to date",
                            Toast.LENGTH_SHORT
                    ).show();
                });
            });
        });

        binding.btnClearCompleted.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.clear_confirm_title)
                .setMessage(R.string.clear_confirm_msg)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.confirm, (d, w) -> executor.execute(() -> {
                    int deleted = messageDao.clearCompletedHistory();
                    mainHandler.post(() -> {
                        if (!isAdded()) return;
                        Toast.makeText(requireContext(), "Cleared " + deleted + " item(s)", Toast.LENGTH_SHORT).show();
                    });
                }))
                .show());

        binding.btnLogout.setOnClickListener(v -> new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.logout_confirm_title)
                .setMessage(R.string.logout_confirm_msg)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.btn_logout, (d, w) -> {
                    if (getActivity() instanceof MainActivity) {
                        ((MainActivity) getActivity()).performLogout();
                    }
                })
                .show());
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}

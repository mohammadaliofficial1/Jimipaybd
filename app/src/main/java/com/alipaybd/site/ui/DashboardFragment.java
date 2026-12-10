package com.alipaybd.site.ui;

import android.animation.ObjectAnimator;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.ViewCompat;
import androidx.fragment.app.Fragment;

import com.alipaybd.site.R;
import com.alipaybd.site.auth.SessionManager;
import com.alipaybd.site.data.MessageDao;
import com.alipaybd.site.data.MessageModel;
import com.alipaybd.site.databinding.FragmentDashboardBinding;
import com.alipaybd.site.network.NetworkMonitor;
import com.alipaybd.site.sync.DeviceStatusCollector;
import com.alipaybd.site.sync.QueueProcessor;
import com.alipaybd.site.sync.SyncManager;
import com.alipaybd.site.util.Animations;
import com.alipaybd.site.util.PaymentMethods;
import com.alipaybd.site.util.SmsParser;
import com.alipaybd.site.util.ThemePaletteManager;
import com.alipaybd.site.util.TimeUtils;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Dashboard fragment displaying user's display name, device telemetry, live sync status,
 * today's statistics, daily per-method summary, and recent known payment activity.
 */
public final class DashboardFragment extends Fragment implements NetworkMonitor.Listener {

    private FragmentDashboardBinding binding;
    private SessionManager sessionManager;
    private MessageDao messageDao;
    private NetworkMonitor networkMonitor;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private boolean isSyncing = false;
    private boolean lastOnlineState = true;

    private final Runnable timeTickRunnable = new Runnable() {
        @Override
        public void run() {
            if (binding != null && isAdded()) {
                refreshCachedSyncInfo();
                mainHandler.postDelayed(this, 30_000L);
            }
        }
    };

    private final BroadcastReceiver updateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            loadDashboardData(false);
        }
    };

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentDashboardBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        sessionManager = new SessionManager(requireContext());
        messageDao = new MessageDao(requireContext());
        networkMonitor = new NetworkMonitor(requireContext());

        applyThemeStyling();
        bindUserHeader();
        refreshCachedSyncInfo();

        binding.swipeRefresh.setOnRefreshListener(() -> loadDashboardData(true));
        binding.btnSyncNow.setOnClickListener(v -> triggerManualSync());
        binding.layoutHeroUser.setOnClickListener(v -> showEditNameDialog());
        binding.tvViewAllRecent.setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).selectTab(MainActivity.TAB_MESSAGES);
            }
        });

        loadDashboardData(true);
    }

    private void applyThemeStyling() {
        if (binding == null || !isAdded()) {
            return;
        }
        Context ctx = requireContext();
        boolean isDark = ThemePaletteManager.isNightModeActive(ctx);
        ThemePaletteManager.Palette palette = ThemePaletteManager.resolveActivePalette(ctx);
        int primary = palette.primary(isDark);
        int accent = palette.accent(isDark);

        binding.swipeRefresh.setBackgroundColor(palette.screenBg(isDark));
        binding.swipeRefresh.setColorSchemeColors(primary, accent);
        binding.layoutHeroCard.setBackground(ThemePaletteManager.createHeroGradient(ctx, 26f));

        // Circular user avatar background
        GradientDrawable avatarBg = new GradientDrawable();
        avatarBg.setShape(GradientDrawable.OVAL);
        avatarBg.setColor(isDark ? 0x38FFFFFF : palette.container(false));
        binding.tvHeroInitial.setBackground(avatarBg);
        binding.tvHeroInitial.setTextColor(isDark ? 0xFFFFFFFF : primary);

        int heroTextPrimary = isDark ? 0xFFFFFFFF : 0xFF0F172A;
        int heroTextMuted = isDark ? 0xFFCBD5E1 : 0xFF475569;
        int heroIconMuted = isDark ? 0xFFE2E8F0 : 0xFF64748B;
        int heroDivider = isDark ? 0x26FFFFFF : palette.cardStroke(false);

        binding.tvHeroGreeting.setTextColor(heroTextPrimary);
        binding.tvHeroEmail.setTextColor(heroTextMuted);
        binding.ivEditHeroName.setImageTintList(ColorStateList.valueOf(heroIconMuted));
        binding.viewHeroDivider.setBackgroundColor(heroDivider);
        binding.tvHeroLastSyncLabel.setTextColor(heroTextMuted);
        binding.tvHeroLastSync.setTextColor(heroTextPrimary);

        updateHeroOnlineStatus(lastOnlineState);

        int syncBtnBg = isDark ? accent : primary;
        int syncBtnFg = isDark ? 0xFF0F172A : 0xFFFFFFFF;
        binding.btnSyncNow.setBackgroundTintList(ColorStateList.valueOf(syncBtnBg));
        binding.btnSyncNow.setTextColor(syncBtnFg);
        binding.btnSyncNow.setIconTint(ColorStateList.valueOf(syncBtnFg));
        binding.progressSyncNow.setIndeterminateTintList(ColorStateList.valueOf(syncBtnFg));

        binding.cpiBattery.setIndicatorColor(primary);
        binding.ivBatteryBolt.setImageTintList(ColorStateList.valueOf(primary));

        binding.frameIconNetwork.setBackground(ThemePaletteManager.createSoftCircle(ctx));
        binding.ivIconNetwork.setImageTintList(ColorStateList.valueOf(primary));

        binding.frameIconLocation.setBackground(ThemePaletteManager.createSoftCircle(ctx));
        binding.ivIconLocation.setImageTintList(ColorStateList.valueOf(primary));

        binding.frameIconLastSync.setBackground(ThemePaletteManager.createSoftCircle(ctx));
        binding.ivIconLastSync.setImageTintList(ColorStateList.valueOf(primary));

        binding.tvStatTotalToday.setTextColor(primary);
        binding.tvViewAllRecent.setTextColor(primary);
    }

    private void updateHeroOnlineStatus(boolean isOnline) {
        if (binding == null || !isAdded()) {
            return;
        }
        Context ctx = requireContext();
        boolean isDark = ThemePaletteManager.isNightModeActive(ctx);
        float density = ctx.getResources().getDisplayMetrics().density;

        GradientDrawable pillBg = new GradientDrawable();
        pillBg.setCornerRadius(100f * density);
        if (isDark) {
            pillBg.setColor(isOnline ? 0x2EFFFFFF : 0x4D991B1B);
            binding.tvHeroOnlineState.setTextColor(isOnline ? 0xFFFFFFFF : 0xFFFCA5A5);
        } else {
            pillBg.setColor(isOnline ? 0xFFE8EEFF : 0xFFFEE2E2);
            binding.tvHeroOnlineState.setTextColor(isOnline ? 0xFF2563EB : 0xFFDC2626);
        }
        binding.layoutHeroStatusPill.setBackground(pillBg);

        if (isOnline) {
            binding.viewHeroPulseDot.setBackgroundResource(R.drawable.bg_dot_online);
            binding.tvHeroOnlineState.setText(R.string.status_connected);
            Animations.startPulse(binding.viewHeroPulseDot);
        } else {
            binding.viewHeroPulseDot.setBackgroundResource(R.drawable.bg_dot_offline);
            binding.tvHeroOnlineState.setText(R.string.status_offline);
            Animations.stopPulse(binding.viewHeroPulseDot);
        }
    }

    private void bindUserHeader() {
        if (binding == null) {
            return;
        }
        String displayName = sessionManager.getDisplayName();
        binding.tvHeroGreeting.setText(displayName);
        String initial = displayName.isEmpty()
                ? "M"
                : String.valueOf(Character.toUpperCase(displayName.charAt(0)));
        binding.tvHeroInitial.setText(initial);
        binding.tvHeroEmail.setText(sessionManager.getEmail());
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
                        bindUserHeader();
                    }
                })
                .show();
    }

    @Override
    public void onStart() {
        super.onStart();
        networkMonitor.start();
        networkMonitor.addListener(this);

        IntentFilter filter = new IntentFilter();
        filter.addAction(QueueProcessor.ACTION_DATA_UPDATED);
        filter.addAction(SyncManager.ACTION_SYNC_COMPLETED);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requireContext().registerReceiver(updateReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            requireContext().registerReceiver(updateReceiver, filter);
        }

        mainHandler.postDelayed(timeTickRunnable, 30_000L);
        bindUserHeader();
        loadDashboardData(false);
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && isAdded()) {
            bindUserHeader();
            loadDashboardData(false);
        }
    }

    @Override
    public void onStop() {
        super.onStop();
        networkMonitor.removeListener(this);
        networkMonitor.stop();
        mainHandler.removeCallbacks(timeTickRunnable);
        try {
            requireContext().unregisterReceiver(updateReceiver);
        } catch (Exception ignored) {
        }
    }

    private void refreshCachedSyncInfo() {
        if (binding == null) {
            return;
        }
        long lastSync = sessionManager.getLastSyncedAt();
        String rel = TimeUtils.getRelativeTime(lastSync);
        binding.tvHeroLastSync.setText(rel);
        binding.tvLastSyncTime.setText(lastSync > 0 ? rel : getString(R.string.never_synced));

        int lastBat = sessionManager.getBatteryAtLastSync();
        binding.tvLastSyncBattery.setText(lastBat >= 0
                ? "Battery at sync: " + lastBat + "%"
                : "No sync snapshot yet");

        String cachedAddr = sessionManager.getLastAddress();
        if (cachedAddr != null) {
            binding.tvLocationValue.setText(cachedAddr);
        }
    }

    private void loadDashboardData(boolean includeLocationLookup) {
        if (binding == null || !isAdded()) {
            return;
        }
        executor.execute(() -> {
            DeviceStatusCollector collector = new DeviceStatusCollector(requireContext());
            DeviceStatusCollector.Telemetry telemetry = includeLocationLookup
                    ? collector.collectFull(true)
                    : collector.collectQuick();
            MessageDao.DashboardStats stats = messageDao.getDashboardStats();
            List<MessageModel> recent = messageDao.getRecentKnownMessages(5);

            mainHandler.post(() -> {
                if (binding == null || !isAdded()) {
                    return;
                }
                binding.swipeRefresh.setRefreshing(false);
                bindTelemetry(telemetry);
                bindStats(stats);
                bindDailySummary(stats.dailyBreakdown);
                bindRecentActivity(recent);
                refreshCachedSyncInfo();
            });
        });
    }

    private void bindTelemetry(@NonNull DeviceStatusCollector.Telemetry t) {
        if (t.batteryPercent >= 0) {
            binding.tvBatteryValue.setText(t.batteryPercent + "%");
            ObjectAnimator anim = ObjectAnimator.ofInt(binding.cpiBattery, "progress", t.batteryPercent);
            anim.setDuration(450);
            anim.setInterpolator(new DecelerateInterpolator());
            anim.start();
        } else {
            binding.tvBatteryValue.setText("—");
        }

        if (t.isCharging) {
            binding.ivBatteryBolt.setImageResource(R.drawable.ic_bolt);
            binding.tvBatteryHealth.setText("Charging • " + t.health);
        } else {
            binding.ivBatteryBolt.setImageResource(R.drawable.ic_battery);
            binding.tvBatteryHealth.setText("Health: " + t.health);
        }

        binding.tvNetworkType.setText(t.networkLabel);
        binding.tvNetworkSub.setText(t.isOnline ? "Internet reachable" : "No connection");

        if (t.readableAddress != null && !t.readableAddress.isEmpty()) {
            binding.tvLocationValue.setText(t.readableAddress);
        } else if (t.latitude != null && t.longitude != null) {
            binding.tvLocationValue.setText("GPS Active");
        } else if (sessionManager.getLastAddress() == null) {
            binding.tvLocationValue.setText(R.string.location_unavailable);
        }

        if (t.latitude != null && t.longitude != null) {
            binding.tvLocationCoords.setText(String.format(Locale.US, "%.4f, %.4f", t.latitude, t.longitude));
        } else {
            binding.tvLocationCoords.setText("Enable location for live GPS");
        }
    }

    private void bindStats(@NonNull MessageDao.DashboardStats stats) {
        Animations.animateIntCounter(binding.tvStatPending, stats.pendingCount);
        Animations.animateIntCounter(binding.tvStatCompleted, stats.completedTodayCount);
        Animations.animateCurrencyCounter(binding.tvStatTotalToday, stats.totalTodayAmount);
        Animations.animateIntCounter(binding.tvStatQueued, stats.queuedCount);
    }

    private void bindDailySummary(@NonNull List<MessageDao.MethodSummary> breakdown) {
        binding.layoutDailySummaryContainer.removeAllViews();
        if (breakdown.isEmpty()) {
            binding.cardDailySummary.setVisibility(View.GONE);
            return;
        }
        binding.cardDailySummary.setVisibility(View.VISIBLE);
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (MessageDao.MethodSummary item : breakdown) {
            View row = inflater.inflate(R.layout.item_daily_summary, binding.layoutDailySummaryContainer, false);
            View dot = row.findViewById(R.id.viewSummaryDot);
            TextView tvMethod = row.findViewById(R.id.tvSummaryMethod);
            TextView tvCount = row.findViewById(R.id.tvSummaryCount);
            TextView tvTotal = row.findViewById(R.id.tvSummaryTotal);

            ViewCompat.setBackgroundTintList(dot, ColorStateList.valueOf(PaymentMethods.getBadgeColor(item.method)));
            tvMethod.setText(item.method);
            tvCount.setText(item.count + " tx");
            tvTotal.setText(SmsParser.formatAmount(item.totalAmount));
            binding.layoutDailySummaryContainer.addView(row);
        }
    }

    private void bindRecentActivity(@NonNull List<MessageModel> recent) {
        binding.layoutRecentContainer.removeAllViews();
        if (recent.isEmpty()) {
            binding.tvEmptyRecent.setVisibility(View.VISIBLE);
            return;
        }
        binding.tvEmptyRecent.setVisibility(View.GONE);
        LayoutInflater inflater = LayoutInflater.from(requireContext());
        for (MessageModel m : recent) {
            View row = inflater.inflate(R.layout.item_recent_activity, binding.layoutRecentContainer, false);
            TextView tvMethod = row.findViewById(R.id.tvRecentMethod);
            TextView tvTrx = row.findViewById(R.id.tvRecentTrx);
            TextView tvTime = row.findViewById(R.id.tvRecentTime);
            TextView tvAmount = row.findViewById(R.id.tvRecentAmount);

            tvMethod.setText(m.method);
            ViewCompat.setBackgroundTintList(tvMethod, ColorStateList.valueOf(PaymentMethods.getBadgeColor(m.method)));
            tvTrx.setText(m.trxId.isEmpty() ? m.sender : "TrxID: " + m.trxId);
            tvTime.setText(TimeUtils.getRelativeTime(m.createdAt) + " • " + m.status);
            tvAmount.setText(m.amount > 0 ? SmsParser.formatAmount(m.amount) : "—");
            binding.layoutRecentContainer.addView(row);
        }
    }

    private void triggerManualSync() {
        if (isSyncing || binding == null) {
            return;
        }
        isSyncing = true;
        binding.btnSyncNow.setEnabled(false);
        binding.btnSyncNow.setText("");
        binding.btnSyncNow.setIcon(null);
        binding.progressSyncNow.setVisibility(View.VISIBLE);

        SyncManager.getInstance(requireContext()).syncNowAsync((result, telemetry) -> {
            if (binding == null || !isAdded()) {
                isSyncing = false;
                return;
            }
            binding.progressSyncNow.setVisibility(View.GONE);
            bindTelemetry(telemetry);
            refreshCachedSyncInfo();

            if (result.ok) {
                binding.btnSyncNow.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                binding.ivSyncCheck.setVisibility(View.VISIBLE);
                Animations.playAnimatedVector(binding.ivSyncCheck);
                mainHandler.postDelayed(() -> {
                    if (binding != null && isAdded()) {
                        binding.ivSyncCheck.setVisibility(View.GONE);
                        restoreSyncButton();
                    }
                    isSyncing = false;
                }, 900L);
                loadDashboardData(false);
            } else {
                isSyncing = false;
                restoreSyncButton();
                Toast.makeText(requireContext(), result.message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void restoreSyncButton() {
        binding.btnSyncNow.setEnabled(true);
        binding.btnSyncNow.setText(R.string.sync_now);
        binding.btnSyncNow.setIconResource(R.drawable.ic_sync);
    }

    @Override
    public void onNetworkChanged(boolean isOnline, @NonNull String transportLabel) {
        if (binding == null || !isAdded()) {
            return;
        }
        lastOnlineState = isOnline;
        binding.tvNetworkType.setText(transportLabel);
        binding.tvNetworkSub.setText(isOnline ? "Internet reachable" : "No connection");
        updateHeroOnlineStatus(isOnline);
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}

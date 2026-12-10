package com.alipaybd.site.ui;

import android.annotation.SuppressLint;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.Bundle;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.alipaybd.site.R;
import com.alipaybd.site.auth.SessionManager;
import com.alipaybd.site.databinding.ActivityMainBinding;
import com.alipaybd.site.network.NetworkMonitor;
import com.alipaybd.site.sync.PaySmsService;
import com.alipaybd.site.sync.QueueProcessor;
import com.alipaybd.site.util.Animations;
import com.alipaybd.site.util.ThemePaletteManager;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

/**
 * Main container activity with brand logo toolbar, quick Light/Dark toggle,
 * live Connected/Offline pill, alive fragments (Dashboard, Messages, Add, Settings),
 * and expired-session handling.
 */
public final class MainActivity extends AppCompatActivity implements NetworkMonitor.Listener {

    public static final String EXTRA_JUST_LOGGED_IN = "extra_just_logged_in";
    public static final String EXTRA_OPEN_TAB = "extra_open_tab";

    public static final int TAB_DASHBOARD = 0;
    public static final int TAB_MESSAGES = 1;
    public static final int TAB_ADD = 2;
    public static final int TAB_SETTINGS = 3;

    private static final String STATE_ACTIVE_TAB = "state_active_tab";

    private static final String TAG_DASHBOARD = "frag_dashboard";
    private static final String TAG_MESSAGES = "frag_messages";
    private static final String TAG_ADD = "frag_add";
    private static final String TAG_SETTINGS = "frag_settings";

    private ActivityMainBinding binding;
    private SessionManager sessionManager;
    private NetworkMonitor networkMonitor;
    private PermissionFlowHelper permissionFlowHelper;

    private DashboardFragment dashboardFragment;
    private MessagesFragment messagesFragment;
    private ManualAddFragment manualAddFragment;
    private SettingsFragment settingsFragment;
    private Fragment activeFragment;
    private int currentTab = TAB_DASHBOARD;

    private boolean expiredDialogShown = false;

    private final ActivityResultLauncher<String[]> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                if (permissionFlowHelper != null) {
                    permissionFlowHelper.onPermissionsResult();
                }
            });

    private final BroadcastReceiver expiredReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            showSessionExpiredDialog();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemePaletteManager.applyActivityTheme(this);
        super.onCreate(savedInstanceState);
        sessionManager = new SessionManager(this);
        if (!sessionManager.isLoggedIn()) {
            routeToLogin();
            return;
        }

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        networkMonitor = new NetworkMonitor(this);
        permissionFlowHelper = new PermissionFlowHelper(this, permissionLauncher);

        int restoredTab = savedInstanceState != null
                ? savedInstanceState.getInt(STATE_ACTIVE_TAB, TAB_DASHBOARD)
                : getIntent().getIntExtra(EXTRA_OPEN_TAB, TAB_DASHBOARD);
        currentTab = restoredTab;

        initFragments(savedInstanceState, restoredTab);
        setupBottomNav();
        setupToolbarControls();
        applyActiveThemeStyling();

        selectTab(restoredTab);

        if (getIntent().getBooleanExtra(EXTRA_JUST_LOGGED_IN, false)
                || !com.alipaybd.site.util.Permissions.hasSmsPermissions(this)) {
            permissionFlowHelper.startFlowIfNeeded(() -> PaySmsService.start(this));
        } else {
            PaySmsService.start(this);
        }

        if (sessionManager.isSessionExpired()) {
            showSessionExpiredDialog();
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt(STATE_ACTIVE_TAB, currentTab);
    }

    private void setupToolbarControls() {
        binding.btnThemeToggle.setOnClickListener(v -> ThemePaletteManager.toggleLightDark(this));
        binding.cardToolbarLogo.setOnClickListener(v -> selectTab(TAB_DASHBOARD));
    }

    private void applyActiveThemeStyling() {
        boolean isDark = ThemePaletteManager.isNightModeActive(this);
        ThemePaletteManager.Palette palette = ThemePaletteManager.resolveActivePalette(this);

        binding.rootMain.setBackgroundColor(palette.screenBg(isDark));
        binding.btnThemeToggle.setImageResource(isDark ? R.drawable.ic_sun : R.drawable.ic_moon);
        binding.btnThemeToggle.setColorFilter(palette.primary(isDark));
        binding.cardThemeToggle.setCardBackgroundColor(palette.container(isDark));

        ColorStateList navColors = ThemePaletteManager.createNavIconColorStateList(this);
        binding.bottomNav.setItemIconTintList(navColors);
        binding.bottomNav.setItemTextColor(navColors);
        binding.bottomNav.setItemActiveIndicatorColor(ColorStateList.valueOf(palette.container(isDark)));
    }

    private void initFragments(Bundle savedInstanceState, int targetTab) {
        FragmentManager fm = getSupportFragmentManager();
        if (savedInstanceState != null) {
            dashboardFragment = (DashboardFragment) fm.findFragmentByTag(TAG_DASHBOARD);
            messagesFragment = (MessagesFragment) fm.findFragmentByTag(TAG_MESSAGES);
            manualAddFragment = (ManualAddFragment) fm.findFragmentByTag(TAG_ADD);
            settingsFragment = (SettingsFragment) fm.findFragmentByTag(TAG_SETTINGS);
        }
        FragmentTransaction tx = fm.beginTransaction();
        if (dashboardFragment == null) {
            dashboardFragment = new DashboardFragment();
            tx.add(R.id.fragmentContainer, dashboardFragment, TAG_DASHBOARD);
        }
        if (messagesFragment == null) {
            messagesFragment = new MessagesFragment();
            tx.add(R.id.fragmentContainer, messagesFragment, TAG_MESSAGES);
        }
        if (manualAddFragment == null) {
            manualAddFragment = new ManualAddFragment();
            tx.add(R.id.fragmentContainer, manualAddFragment, TAG_ADD);
        }
        if (settingsFragment == null) {
            settingsFragment = new SettingsFragment();
            tx.add(R.id.fragmentContainer, settingsFragment, TAG_SETTINGS);
        }

        Fragment target = fragmentForTab(targetTab);
        hideIfNotTarget(tx, dashboardFragment, target);
        hideIfNotTarget(tx, messagesFragment, target);
        hideIfNotTarget(tx, manualAddFragment, target);
        hideIfNotTarget(tx, settingsFragment, target);
        tx.show(target).commitNowAllowingStateLoss();
        activeFragment = target;
    }

    private static void hideIfNotTarget(
            @NonNull FragmentTransaction tx,
            @NonNull Fragment frag,
            @NonNull Fragment target
    ) {
        if (frag != target) {
            tx.hide(frag);
        }
    }

    @NonNull
    private Fragment fragmentForTab(int tab) {
        switch (tab) {
            case TAB_MESSAGES:
                return messagesFragment;
            case TAB_ADD:
                return manualAddFragment;
            case TAB_SETTINGS:
                return settingsFragment;
            default:
                return dashboardFragment;
        }
    }

    private void setupBottomNav() {
        binding.bottomNav.setOnItemSelectedListener(item -> {
            int id = item.getItemId();
            if (id == R.id.nav_dashboard) {
                currentTab = TAB_DASHBOARD;
                switchToFragment(dashboardFragment, false);
                return true;
            } else if (id == R.id.nav_messages) {
                currentTab = TAB_MESSAGES;
                switchToFragment(messagesFragment, false);
                return true;
            } else if (id == R.id.nav_add) {
                currentTab = TAB_ADD;
                switchToFragment(manualAddFragment, true);
                return true;
            } else if (id == R.id.nav_settings) {
                currentTab = TAB_SETTINGS;
                switchToFragment(settingsFragment, false);
                return true;
            }
            return false;
        });
    }

    public void selectTab(int tabIndex) {
        if (binding == null) {
            return;
        }
        currentTab = tabIndex;
        switch (tabIndex) {
            case TAB_MESSAGES:
                binding.bottomNav.setSelectedItemId(R.id.nav_messages);
                break;
            case TAB_ADD:
                binding.bottomNav.setSelectedItemId(R.id.nav_add);
                break;
            case TAB_SETTINGS:
                binding.bottomNav.setSelectedItemId(R.id.nav_settings);
                break;
            default:
                binding.bottomNav.setSelectedItemId(R.id.nav_dashboard);
                break;
        }
    }

    private void switchToFragment(@NonNull Fragment target, boolean slideUp) {
        if (target == activeFragment) {
            return;
        }
        FragmentTransaction tx = getSupportFragmentManager().beginTransaction();
        if (slideUp) {
            tx.setCustomAnimations(R.anim.slide_up, R.anim.fade_out);
        } else {
            tx.setCustomAnimations(R.anim.fade_in, R.anim.fade_out);
        }
        if (activeFragment != null) {
            tx.hide(activeFragment);
        }
        tx.show(target).commitAllowingStateLoss();
        activeFragment = target;
    }

    public void requestRuntimePermissionsFlow() {
        if (permissionFlowHelper != null) {
            permissionFlowHelper.startFlowIfNeeded(() -> {
                if (settingsFragment != null) {
                    settingsFragment.refreshPermissionsUi();
                }
            });
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (networkMonitor != null) {
            networkMonitor.start();
            networkMonitor.addListener(this);
        }
        IntentFilter filter = new IntentFilter(QueueProcessor.ACTION_SESSION_EXPIRED);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(expiredReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            registerReceiver(expiredReceiver, filter);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (networkMonitor != null) {
            networkMonitor.removeListener(this);
            networkMonitor.stop();
        }
        try {
            unregisterReceiver(expiredReceiver);
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onNetworkChanged(boolean isOnline, @NonNull String transportLabel) {
        if (binding == null) {
            return;
        }
        if (isOnline) {
            binding.pillStatus.setBackgroundResource(R.drawable.bg_status_pill_online);
            binding.viewStatusDot.setBackgroundResource(R.drawable.bg_dot_online);
            binding.tvStatusPill.setText(R.string.status_connected);
            binding.tvStatusPill.setTextColor(ContextCompat.getColor(this, R.color.status_online));
            Animations.startPulse(binding.viewStatusDot);
        } else {
            binding.pillStatus.setBackgroundResource(R.drawable.bg_status_pill_offline);
            binding.viewStatusDot.setBackgroundResource(R.drawable.bg_dot_offline);
            binding.tvStatusPill.setText(R.string.status_offline);
            binding.tvStatusPill.setTextColor(ContextCompat.getColor(this, R.color.status_offline));
            Animations.stopPulse(binding.viewStatusDot);
        }
    }

    public void showSessionExpiredDialog() {
        if (expiredDialogShown || isFinishing() || isDestroyed()) {
            return;
        }
        expiredDialogShown = true;
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.session_expired_title)
                .setMessage(R.string.session_expired_message)
                .setCancelable(false)
                .setPositiveButton(R.string.btn_relogin, (dialog, which) -> performLogout())
                .show();
    }

    @SuppressLint("ApplySharedPref")
    public void performLogout() {
        PaySmsService.stop(this);
        sessionManager.clearSession();
        routeToLogin();
    }

    private void routeToLogin() {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}

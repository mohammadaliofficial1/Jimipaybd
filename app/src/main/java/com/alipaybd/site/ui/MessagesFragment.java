package com.alipaybd.site.ui;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.viewpager2.adapter.FragmentStateAdapter;

import com.alipaybd.site.R;
import com.alipaybd.site.data.MessageDao;
import com.alipaybd.site.data.MessageModel;
import com.alipaybd.site.databinding.FragmentMessagesBinding;
import com.alipaybd.site.sync.QueueProcessor;
import com.alipaybd.site.util.PaymentMethods;
import com.google.android.material.badge.BadgeDrawable;
import com.google.android.material.chip.Chip;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Messages host fragment with search bar, dynamically generated payment method filter chips,
 * and ViewPager2 tabs (Pending / Completed) with live count badges.
 */
public final class MessagesFragment extends Fragment {

    private FragmentMessagesBinding binding;
    private MessageDao messageDao;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final List<MessageListFragment> childFragments = new ArrayList<>();
    private String currentSearch = "";
    private String currentMethodFilter = "All";
    private Runnable searchDebounceRunnable;

    private final BroadcastReceiver updateReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refreshAllTabsAndBadges();
        }
    };

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentMessagesBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        messageDao = new MessageDao(requireContext());

        applyThemeStyling();
        setupFilterChips();
        setupViewPager();
        setupSearchBar();
        refreshTabBadges();
    }

    private void applyThemeStyling() {
        Context ctx = requireContext();
        boolean isDark = com.alipaybd.site.util.ThemePaletteManager.isNightModeActive(ctx);
        com.alipaybd.site.util.ThemePaletteManager.Palette palette =
                com.alipaybd.site.util.ThemePaletteManager.resolveActivePalette(ctx);
        int primary = palette.primary(isDark);
        binding.getRoot().setBackgroundColor(palette.screenBg(isDark));
        binding.tabLayout.setSelectedTabIndicatorColor(primary);
        int inactiveText = ContextCompat.getColor(ctx, R.color.text_secondary);
        binding.tabLayout.setTabTextColors(inactiveText, primary);
    }

    private void setupFilterChips() {
        binding.chipGroupMethods.removeAllViews();

        Chip allChip = createMethodChip(getString(R.string.filter_all), "All", true);
        binding.chipGroupMethods.addView(allChip);

        for (PaymentMethods.MethodInfo info : PaymentMethods.getCoreMethods()) {
            Chip chip = createMethodChip(info.label, info.label, false);
            binding.chipGroupMethods.addView(chip);
        }

        binding.chipGroupMethods.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                currentMethodFilter = "All";
            } else {
                Chip selected = group.findViewById(checkedIds.get(0));
                currentMethodFilter = (selected != null && selected.getTag() != null)
                        ? selected.getTag().toString()
                        : "All";
            }
            propagateFilters();
        });
    }

    @NonNull
    private Chip createMethodChip(@NonNull String text, @NonNull String tag, boolean checked) {
        Chip chip = new Chip(requireContext());
        chip.setId(View.generateViewId());
        chip.setText(text);
        chip.setTag(tag);
        chip.setCheckable(true);
        chip.setChecked(checked);
        chip.setEnsureMinTouchTargetSize(true);
        return chip;
    }

    private void setupViewPager() {
        childFragments.clear();
        childFragments.add(MessageListFragment.newInstance(MessageModel.STATUS_PENDING));
        childFragments.add(MessageListFragment.newInstance(MessageModel.STATUS_COMPLETED));

        binding.viewPager.setAdapter(new FragmentStateAdapter(this) {
            @Override
            public int getItemCount() {
                return childFragments.size();
            }

            @NonNull
            @Override
            public Fragment createFragment(int position) {
                return childFragments.get(position);
            }
        });

        new TabLayoutMediator(binding.tabLayout, binding.viewPager, (tab, position) -> {
            tab.setText(position == 0 ? R.string.status_pending : R.string.status_completed);
        }).attach();
    }

    private void setupSearchBar() {
        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (searchDebounceRunnable != null) {
                    handler.removeCallbacks(searchDebounceRunnable);
                }
                final String q = s != null ? s.toString().trim() : "";
                searchDebounceRunnable = () -> {
                    currentSearch = q;
                    propagateFilters();
                };
                handler.postDelayed(searchDebounceRunnable, 200L);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    private void propagateFilters() {
        for (MessageListFragment frag : childFragments) {
            frag.applyFilter(currentMethodFilter, currentSearch);
        }
    }

    public void refreshAllTabsAndBadges() {
        refreshTabBadges();
        for (MessageListFragment frag : childFragments) {
            frag.reloadFromStart();
        }
    }

    public void refreshTabBadges() {
        if (binding == null || !isAdded()) {
            return;
        }
        executor.execute(() -> {
            int pendingCount = messageDao.getKnownCountByStatus(MessageModel.STATUS_PENDING);
            int completedCount = messageDao.getKnownCountByStatus(MessageModel.STATUS_COMPLETED);
            handler.post(() -> {
                if (binding == null || !isAdded()) {
                    return;
                }
                updateTabBadge(0, pendingCount, R.color.status_pending);
                updateTabBadge(1, completedCount, R.color.status_online);
            });
        });
    }

    private void updateTabBadge(int index, int count, int colorRes) {
        TabLayout.Tab tab = binding.tabLayout.getTabAt(index);
        if (tab == null) {
            return;
        }
        if (count > 0) {
            BadgeDrawable badge = tab.getOrCreateBadge();
            badge.setVisible(true);
            badge.setNumber(count);
            badge.setBackgroundColor(ContextCompat.getColor(requireContext(), colorRes));
            badge.setBadgeTextColor(ContextCompat.getColor(requireContext(), R.color.white));
        } else {
            tab.removeBadge();
        }
    }

    @Override
    public void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter(QueueProcessor.ACTION_DATA_UPDATED);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requireContext().registerReceiver(updateReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            requireContext().registerReceiver(updateReceiver, filter);
        }
        refreshAllTabsAndBadges();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && isAdded()) {
            refreshAllTabsAndBadges();
        }
    }

    @Override
    public void onStop() {
        super.onStop();
        try {
            requireContext().unregisterReceiver(updateReceiver);
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}

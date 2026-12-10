package com.alipaybd.site.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.alipaybd.site.R;
import com.alipaybd.site.data.MessageDao;
import com.alipaybd.site.data.MessageModel;
import com.alipaybd.site.databinding.FragmentMessageListBinding;
import com.alipaybd.site.sync.QueueProcessor;
import com.alipaybd.site.util.PaymentMethods;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Paged RecyclerView list fragment (50 items/page) for Pending or Completed known-method messages.
 * Supports shimmer loading, empty states, swipe-right Confirm, swipe-left Delete + Undo, and bottom sheets.
 */
public final class MessageListFragment extends Fragment implements MessageAdapter.Listener {

    private static final String ARG_STATUS = "arg_status";
    private static final int PAGE_SIZE = 50;

    private FragmentMessageListBinding binding;
    private MessageDao messageDao;
    private MessageAdapter adapter;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private String status = MessageModel.STATUS_PENDING;
    private String methodFilter = "All";
    private String searchQuery = "";
    private final List<MessageModel> loadedItems = new ArrayList<>();
    private boolean isLoadingPage = false;
    private boolean hasMorePages = true;

    @NonNull
    public static MessageListFragment newInstance(@NonNull String status) {
        MessageListFragment frag = new MessageListFragment();
        Bundle args = new Bundle();
        args.putString(ARG_STATUS, status);
        frag.setArguments(args);
        return frag;
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentMessageListBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        if (getArguments() != null) {
            status = getArguments().getString(ARG_STATUS, MessageModel.STATUS_PENDING);
        }
        messageDao = new MessageDao(requireContext());
        adapter = new MessageAdapter(this);

        boolean isDark = com.alipaybd.site.util.ThemePaletteManager.isNightModeActive(requireContext());
        com.alipaybd.site.util.ThemePaletteManager.Palette palette =
                com.alipaybd.site.util.ThemePaletteManager.resolveActivePalette(requireContext());
        binding.swipeRefresh.setBackgroundColor(palette.screenBg(isDark));
        binding.swipeRefresh.setColorSchemeColors(palette.primary(isDark), palette.accent(isDark));

        LinearLayoutManager lm = new LinearLayoutManager(requireContext());
        binding.recyclerView.setLayoutManager(lm);
        binding.recyclerView.setAdapter(adapter);

        binding.recyclerView.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override
            public void onScrolled(@NonNull RecyclerView rv, int dx, int dy) {
                if (dy > 0 && hasMorePages && !isLoadingPage) {
                    int visible = lm.getChildCount();
                    int total = lm.getItemCount();
                    int first = lm.findFirstVisibleItemPosition();
                    if ((visible + first) >= total - 5) {
                        loadNextPage();
                    }
                }
            }
        });

        binding.swipeRefresh.setColorSchemeResources(R.color.brand_primary, R.color.brand_accent);
        binding.swipeRefresh.setOnRefreshListener(this::reloadFromStart);

        if (MessageModel.STATUS_PENDING.equals(status)) {
            binding.tvEmptyTitle.setText(R.string.empty_pending_title);
            binding.tvEmptySubtitle.setText(R.string.empty_pending_subtitle);
            attachSwipeGestures();
        } else {
            binding.tvEmptyTitle.setText(R.string.empty_completed_title);
            binding.tvEmptySubtitle.setText(R.string.empty_completed_subtitle);
        }

        reloadFromStart();
    }

    public void applyFilter(@NonNull String method, @NonNull String query) {
        this.methodFilter = method;
        this.searchQuery = query;
        if (binding != null && isAdded()) {
            reloadFromStart();
        }
    }

    public void reloadFromStart() {
        if (binding == null || !isAdded()) {
            return;
        }
        hasMorePages = true;
        isLoadingPage = true;
        if (loadedItems.isEmpty() && !binding.swipeRefresh.isRefreshing()) {
            binding.layoutShimmer.setVisibility(View.VISIBLE);
            binding.layoutEmpty.setVisibility(View.GONE);
        }

        executor.execute(() -> {
            List<MessageModel> page = messageDao.getMessagesPaged(status, methodFilter, searchQuery, PAGE_SIZE, 0);
            mainHandler.post(() -> {
                if (binding == null || !isAdded()) {
                    return;
                }
                isLoadingPage = false;
                binding.swipeRefresh.setRefreshing(false);
                binding.layoutShimmer.setVisibility(View.GONE);
                boolean wasEmpty = loadedItems.isEmpty();
                loadedItems.clear();
                loadedItems.addAll(page);
                hasMorePages = page.size() >= PAGE_SIZE;
                adapter.submitList(new ArrayList<>(loadedItems));
                if (wasEmpty && !loadedItems.isEmpty()) {
                    binding.recyclerView.scheduleLayoutAnimation();
                }
                binding.layoutEmpty.setVisibility(loadedItems.isEmpty() ? View.VISIBLE : View.GONE);
            });
        });
    }

    private void loadNextPage() {
        if (isLoadingPage || !hasMorePages) {
            return;
        }
        isLoadingPage = true;
        final int offset = loadedItems.size();
        executor.execute(() -> {
            List<MessageModel> page = messageDao.getMessagesPaged(status, methodFilter, searchQuery, PAGE_SIZE, offset);
            mainHandler.post(() -> {
                if (binding == null || !isAdded()) {
                    return;
                }
                isLoadingPage = false;
                hasMorePages = page.size() >= PAGE_SIZE;
                if (!page.isEmpty()) {
                    loadedItems.addAll(page);
                    adapter.submitList(new ArrayList<>(loadedItems));
                }
            });
        });
    }

    private void attachSwipeGestures() {
        ItemTouchHelper.SimpleCallback swipeCallback = new ItemTouchHelper.SimpleCallback(
                0, ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT
        ) {
            private final Paint paint = new Paint();

            @Override
            public boolean onMove(
                    @NonNull RecyclerView rv,
                    @NonNull RecyclerView.ViewHolder vh,
                    @NonNull RecyclerView.ViewHolder target
            ) {
                return false;
            }

            @Override
            public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
                int pos = viewHolder.getBindingAdapterPosition();
                if (pos < 0 || pos >= loadedItems.size()) {
                    return;
                }
                MessageModel item = loadedItems.get(pos);
                if (direction == ItemTouchHelper.RIGHT) {
                    viewHolder.itemView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                    confirmMessage(item, item.method, item.trxId, item.amount);
                } else {
                    deleteWithUndo(item);
                }
            }

            @Override
            public void onChildDraw(
                    @NonNull Canvas c,
                    @NonNull RecyclerView recyclerView,
                    @NonNull RecyclerView.ViewHolder viewHolder,
                    float dX,
                    float dY,
                    int actionState,
                    boolean isCurrentlyActive
            ) {
                View itemView = viewHolder.itemView;
                if (dX > 0) {
                    paint.setColor(Color.parseColor("#2563EB"));
                    RectF rect = new RectF(itemView.getLeft(), itemView.getTop() + 6f,
                            itemView.getLeft() + dX, itemView.getBottom() - 10f);
                    c.drawRoundRect(rect, 24f, 24f, paint);
                } else if (dX < 0) {
                    paint.setColor(Color.parseColor("#EF4444"));
                    RectF rect = new RectF(itemView.getRight() + dX, itemView.getTop() + 6f,
                            itemView.getRight(), itemView.getBottom() - 10f);
                    c.drawRoundRect(rect, 24f, 24f, paint);
                }
                super.onChildDraw(c, recyclerView, viewHolder, dX, dY, actionState, isCurrentlyActive);
            }
        };
        new ItemTouchHelper(swipeCallback).attachToRecyclerView(binding.recyclerView);
    }

    private void confirmMessage(
            @NonNull MessageModel original,
            @NonNull String method,
            @NonNull String trxId,
            double amount
    ) {
        executor.execute(() -> {
            boolean isKnown = PaymentMethods.findByLabel(method) != null;
            messageDao.confirmPendingMessage(original.id, method, trxId, amount, isKnown);
            QueueProcessor.getInstance(requireContext()).processQueueAsync(true);
            mainHandler.post(() -> {
                if (!isAdded()) return;
                notifyParentRefresh();
                Toast.makeText(requireContext(), R.string.msg_confirmed, Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void deleteWithUndo(@NonNull MessageModel item) {
        executor.execute(() -> {
            messageDao.deleteMessage(item.id);
            mainHandler.post(() -> {
                if (!isAdded() || binding == null) return;
                notifyParentRefresh();
                Snackbar.make(binding.getRoot(), R.string.msg_deleted, Snackbar.LENGTH_LONG)
                        .setAction(R.string.action_undo, v -> executor.execute(() -> {
                            messageDao.restoreMessage(item);
                            mainHandler.post(this::notifyParentRefresh);
                        }))
                        .show();
            });
        });
    }

    private void notifyParentRefresh() {
        if (getParentFragment() instanceof MessagesFragment) {
            ((MessagesFragment) getParentFragment()).refreshAllTabsAndBadges();
        } else {
            reloadFromStart();
        }
    }

    @Override
    public void onItemClick(@NonNull MessageModel item) {
        if (item.isPending()) {
            PendingConfirmBottomSheet sheet = PendingConfirmBottomSheet.newInstance(item);
            sheet.setCallback(new PendingConfirmBottomSheet.Callback() {
                @Override
                public void onConfirm(
                        @NonNull MessageModel original,
                        @NonNull String method,
                        @NonNull String trxId,
                        double amount
                ) {
                    confirmMessage(original, method, trxId, amount);
                }

                @Override
                public void onDelete(@NonNull MessageModel original) {
                    deleteWithUndo(original);
                }
            });
            sheet.show(getChildFragmentManager(), "pending_confirm");
        } else {
            CompletedDetailsBottomSheet sheet = CompletedDetailsBottomSheet.newInstance(item);
            sheet.show(getChildFragmentManager(), "completed_details");
        }
    }

    @Override
    public void onItemLongPress(@NonNull MessageModel item) {
        if (item.trxId.isEmpty()) {
            return;
        }
        ClipboardManager cm = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("TrxID", item.trxId));
            Toast.makeText(requireContext(), R.string.trx_copied, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}

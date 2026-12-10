package com.alipaybd.site.ui;

import android.content.res.ColorStateList;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.alipaybd.site.R;
import com.alipaybd.site.data.MessageModel;
import com.alipaybd.site.databinding.ItemMessageCardBinding;
import com.alipaybd.site.util.PaymentMethods;
import com.alipaybd.site.util.SmsParser;
import com.alipaybd.site.util.TimeUtils;

import java.util.Objects;

/**
 * RecyclerView ListAdapter with DiffUtil, stable IDs, date grouping headers,
 * colored payment method badges, and long-press copy callback.
 */
public final class MessageAdapter extends ListAdapter<MessageModel, MessageAdapter.ViewHolder> {

    public interface Listener {
        void onItemClick(@NonNull MessageModel item);
        void onItemLongPress(@NonNull MessageModel item);
    }

    private final Listener listener;

    private static final DiffUtil.ItemCallback<MessageModel> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<MessageModel>() {
                @Override
                public boolean areItemsTheSame(@NonNull MessageModel oldItem, @NonNull MessageModel newItem) {
                    return oldItem.id == newItem.id;
                }

                @Override
                public boolean areContentsTheSame(@NonNull MessageModel oldItem, @NonNull MessageModel newItem) {
                    return oldItem.syncStatus == newItem.syncStatus
                            && oldItem.amount == newItem.amount
                            && Objects.equals(oldItem.status, newItem.status)
                            && Objects.equals(oldItem.method, newItem.method)
                            && Objects.equals(oldItem.trxId, newItem.trxId)
                            && Objects.equals(oldItem.body, newItem.body);
                }
            };

    public MessageAdapter(@NonNull Listener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
        setHasStableIds(true);
    }

    @Override
    public long getItemId(int position) {
        return getItem(position).id;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemMessageCardBinding binding = ItemMessageCardBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new ViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        MessageModel item = getItem(position);
        String currentGroup = TimeUtils.getDateGroupLabel(item.createdAt);
        boolean showHeader = position == 0
                || !currentGroup.equals(TimeUtils.getDateGroupLabel(getItem(position - 1).createdAt));
        holder.bind(item, showHeader ? currentGroup : null, listener);
    }

    static final class ViewHolder extends RecyclerView.ViewHolder {
        private final ItemMessageCardBinding b;

        ViewHolder(@NonNull ItemMessageCardBinding binding) {
            super(binding.getRoot());
            this.b = binding;
        }

        void bind(@NonNull MessageModel item, String dateHeader, @NonNull Listener listener) {
            if (dateHeader != null) {
                b.tvDateHeader.setVisibility(View.VISIBLE);
                b.tvDateHeader.setText(dateHeader);
            } else {
                b.tvDateHeader.setVisibility(View.GONE);
            }

            PaymentMethods.MethodInfo methodInfo = PaymentMethods.findByLabel(item.method);
            int badgeColor = PaymentMethods.getBadgeColor(item.method);
            ViewCompat.setBackgroundTintList(b.badgeMethod, ColorStateList.valueOf(badgeColor));
            b.ivMethodIcon.setImageResource(methodInfo != null ? methodInfo.iconRes : R.drawable.ic_payment_wallet);
            b.tvMethodLabel.setText(item.method);

            b.tvAmount.setText(item.amount > 0 ? SmsParser.formatAmount(item.amount) : "—");
            b.tvTrxId.setText(item.trxId.isEmpty() ? "TrxID: N/A" : "TrxID: " + item.trxId);
            b.tvSender.setText("From: " + (item.sender.isEmpty() ? "Manual" : item.sender));
            b.tvRelativeTime.setText(TimeUtils.getRelativeTime(item.createdAt));
            b.tvBodyPreview.setText(item.body);

            // Sync status pill
            if (item.syncStatus == MessageModel.SYNC_SENT) {
                b.tvSyncBadge.setText(R.string.status_synced);
                b.tvSyncBadge.setBackgroundResource(R.drawable.bg_status_pill_online);
                b.tvSyncBadge.setTextColor(ContextCompat.getColor(b.getRoot().getContext(), R.color.status_online));
            } else if (item.syncStatus == MessageModel.SYNC_FAILED && item.attempts >= 8) {
                b.tvSyncBadge.setText(R.string.status_failed);
                b.tvSyncBadge.setBackgroundResource(R.drawable.bg_status_pill_offline);
                b.tvSyncBadge.setTextColor(ContextCompat.getColor(b.getRoot().getContext(), R.color.status_offline));
            } else {
                b.tvSyncBadge.setText(R.string.status_queued);
                b.tvSyncBadge.setBackgroundResource(R.drawable.bg_status_pill_online);
                ViewCompat.setBackgroundTintList(b.tvSyncBadge, ColorStateList.valueOf(
                        ContextCompat.getColor(b.getRoot().getContext(), R.color.status_queued_bg)));
                b.tvSyncBadge.setTextColor(ContextCompat.getColor(b.getRoot().getContext(), R.color.status_queued));
            }
            if (item.syncStatus == MessageModel.SYNC_SENT || (item.syncStatus == MessageModel.SYNC_FAILED && item.attempts >= 8)) {
                ViewCompat.setBackgroundTintList(b.tvSyncBadge, null);
            }

            b.cardMessage.setOnClickListener(v -> listener.onItemClick(item));
            b.cardMessage.setOnLongClickListener(v -> {
                v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                listener.onItemLongPress(item);
                return true;
            });
        }
    }
}

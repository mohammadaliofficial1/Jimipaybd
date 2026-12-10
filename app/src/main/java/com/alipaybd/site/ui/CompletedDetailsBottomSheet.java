package com.alipaybd.site.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;

import com.alipaybd.site.R;
import com.alipaybd.site.data.MessageModel;
import com.alipaybd.site.databinding.BottomSheetCompletedDetailsBinding;
import com.alipaybd.site.util.PaymentMethods;
import com.alipaybd.site.util.SmsParser;
import com.alipaybd.site.util.TimeUtils;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

/**
 * Read-only details bottom sheet for Completed transactions with Copy TrxID and Share actions.
 */
public final class CompletedDetailsBottomSheet extends BottomSheetDialogFragment {

    private static final String ARG_METHOD = "arg_method";
    private static final String ARG_AMOUNT = "arg_amount";
    private static final String ARG_TRX = "arg_trx";
    private static final String ARG_SENDER = "arg_sender";
    private static final String ARG_PHONE = "arg_phone";
    private static final String ARG_SOURCE = "arg_source";
    private static final String ARG_BODY = "arg_body";
    private static final String ARG_CREATED = "arg_created";
    private static final String ARG_COMPLETED = "arg_completed";
    private static final String ARG_SYNC_STATUS = "arg_sync";
    private static final String ARG_ERROR = "arg_error";

    private BottomSheetCompletedDetailsBinding binding;

    @NonNull
    public static CompletedDetailsBottomSheet newInstance(@NonNull MessageModel m) {
        CompletedDetailsBottomSheet sheet = new CompletedDetailsBottomSheet();
        Bundle args = new Bundle();
        args.putString(ARG_METHOD, m.method);
        args.putDouble(ARG_AMOUNT, m.amount);
        args.putString(ARG_TRX, m.trxId);
        args.putString(ARG_SENDER, m.sender);
        args.putString(ARG_PHONE, m.phone);
        args.putString(ARG_SOURCE, m.source);
        args.putString(ARG_BODY, m.body);
        args.putLong(ARG_CREATED, m.createdAt);
        args.putLong(ARG_COMPLETED, m.completedAt);
        args.putInt(ARG_SYNC_STATUS, m.syncStatus);
        args.putString(ARG_ERROR, m.lastError);
        sheet.setArguments(args);
        return sheet;
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = BottomSheetCompletedDetailsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        Bundle args = getArguments();
        if (args == null) {
            dismiss();
            return;
        }

        String method = args.getString(ARG_METHOD, "");
        double amount = args.getDouble(ARG_AMOUNT, 0.0);
        String trx = args.getString(ARG_TRX, "");
        String sender = args.getString(ARG_SENDER, "");
        String phone = args.getString(ARG_PHONE, "");
        String source = args.getString(ARG_SOURCE, "");
        String body = args.getString(ARG_BODY, "");
        long created = args.getLong(ARG_CREATED, 0L);
        long completed = args.getLong(ARG_COMPLETED, 0L);
        int syncStatus = args.getInt(ARG_SYNC_STATUS, MessageModel.SYNC_NOT_SENT);
        String lastError = args.getString(ARG_ERROR, null);

        binding.tvDetailMethod.setText(method);
        ViewCompat.setBackgroundTintList(binding.tvDetailMethod,
                ColorStateList.valueOf(PaymentMethods.getBadgeColor(method)));

        binding.tvDetailAmount.setText(amount > 0 ? SmsParser.formatAmount(amount) : "—");

        if (syncStatus == MessageModel.SYNC_SENT) {
            binding.tvDetailSyncStatus.setText(R.string.status_synced);
            binding.tvDetailSyncStatus.setBackgroundResource(R.drawable.bg_status_pill_online);
            binding.tvDetailSyncStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_online));
        } else if (syncStatus == MessageModel.SYNC_FAILED) {
            binding.tvDetailSyncStatus.setText(R.string.status_failed);
            binding.tvDetailSyncStatus.setBackgroundResource(R.drawable.bg_status_pill_offline);
            binding.tvDetailSyncStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_offline));
        } else {
            binding.tvDetailSyncStatus.setText(R.string.status_queued);
            binding.tvDetailSyncStatus.setTextColor(ContextCompat.getColor(requireContext(), R.color.status_queued));
        }

        String meta = "TrxID: " + (trx.isEmpty() ? "N/A" : trx)
                + "\nSender: " + (sender.isEmpty() ? "Manual" : sender)
                + (phone.isEmpty() ? "" : "\nPhone: " + phone)
                + "\nSource: " + source.toUpperCase()
                + "\nReceived: " + TimeUtils.formatFullTimestamp(created)
                + "\nConfirmed: " + TimeUtils.formatFullTimestamp(completed);
        binding.tvDetailMeta.setText(meta);
        binding.tvDetailBody.setText(body);

        if (lastError != null && !lastError.trim().isEmpty() && syncStatus != MessageModel.SYNC_SENT) {
            binding.tvDetailError.setVisibility(View.VISIBLE);
            binding.tvDetailError.setText("Sync note: " + lastError);
        }

        binding.btnCopyTrx.setEnabled(!trx.isEmpty());
        binding.btnCopyTrx.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            ClipboardManager cm = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("TrxID", trx));
                Toast.makeText(requireContext(), R.string.trx_copied, Toast.LENGTH_SHORT).show();
            }
        });

        binding.btnShareTx.setOnClickListener(v -> {
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/plain");
            share.putExtra(Intent.EXTRA_TEXT, method + " " + SmsParser.formatAmount(amount)
                    + (trx.isEmpty() ? "" : " (TrxID: " + trx + ")") + "\n" + body);
            startActivity(Intent.createChooser(share, getString(R.string.share_tx)));
        });
    }
}

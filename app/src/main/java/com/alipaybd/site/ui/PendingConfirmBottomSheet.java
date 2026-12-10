package com.alipaybd.site.ui;

import android.os.Bundle;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.alipaybd.site.R;
import com.alipaybd.site.data.MessageModel;
import com.alipaybd.site.databinding.BottomSheetPendingConfirmBinding;
import com.alipaybd.site.util.PaymentMethods;
import com.alipaybd.site.util.SmsParser;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

/**
 * Bottom sheet for inspecting a Pending payment SMS, optionally overriding method/TrxID/amount,
 * and confirming it for upload to /api/add-data.
 */
public final class PendingConfirmBottomSheet extends BottomSheetDialogFragment {

    public interface Callback {
        void onConfirm(@NonNull MessageModel original, @NonNull String method, @NonNull String trxId, double amount);
        void onDelete(@NonNull MessageModel original);
    }

    private static final String ARG_ID = "arg_id";
    private static final String ARG_SENDER = "arg_sender";
    private static final String ARG_BODY = "arg_body";
    private static final String ARG_METHOD = "arg_method";
    private static final String ARG_TRX = "arg_trx";
    private static final String ARG_AMOUNT = "arg_amount";

    private BottomSheetPendingConfirmBinding binding;
    private Callback callback;
    private MessageModel model;

    @NonNull
    public static PendingConfirmBottomSheet newInstance(@NonNull MessageModel m) {
        PendingConfirmBottomSheet sheet = new PendingConfirmBottomSheet();
        Bundle args = new Bundle();
        args.putLong(ARG_ID, m.id);
        args.putString(ARG_SENDER, m.sender);
        args.putString(ARG_BODY, m.body);
        args.putString(ARG_METHOD, m.method);
        args.putString(ARG_TRX, m.trxId);
        args.putDouble(ARG_AMOUNT, m.amount);
        sheet.setArguments(args);
        return sheet;
    }

    public void setCallback(@Nullable Callback callback) {
        this.callback = callback;
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = BottomSheetPendingConfirmBinding.inflate(inflater, container, false);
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

        model = new MessageModel();
        model.id = args.getLong(ARG_ID);
        model.sender = args.getString(ARG_SENDER, "");
        model.body = args.getString(ARG_BODY, "");
        model.method = args.getString(ARG_METHOD, "");
        model.trxId = args.getString(ARG_TRX, "");
        model.amount = args.getDouble(ARG_AMOUNT, 0.0);

        binding.tvConfirmSender.setText("From: " + model.sender);
        binding.tvConfirmBody.setText(model.body);
        binding.etConfirmTrx.setText(model.trxId);
        if (model.amount > 0) {
            binding.etConfirmAmount.setText(SmsParser.formatAmountNumeric(model.amount));
        }

        PaymentMethodDropdownAdapter dropdownAdapter =
                new PaymentMethodDropdownAdapter(requireContext(), PaymentMethods.getAll());
        binding.actConfirmMethod.setAdapter(dropdownAdapter);
        binding.actConfirmMethod.setText(model.method, false);

        binding.btnConfirmPending.setOnClickListener(v -> {
            String selectedMethod = binding.actConfirmMethod.getText() != null
                    ? binding.actConfirmMethod.getText().toString().trim()
                    : model.method;
            if (selectedMethod.isEmpty()) {
                selectedMethod = model.method;
            }
            String trx = binding.etConfirmTrx.getText() != null
                    ? binding.etConfirmTrx.getText().toString().trim()
                    : "";
            double amt = 0.0;
            String amtStr = binding.etConfirmAmount.getText() != null
                    ? binding.etConfirmAmount.getText().toString().trim()
                    : "";
            if (!amtStr.isEmpty()) {
                try {
                    amt = Double.parseDouble(amtStr);
                } catch (NumberFormatException ignored) {
                    binding.tilConfirmAmount.setError(getString(R.string.err_amount_required));
                    return;
                }
            }
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            if (callback != null) {
                callback.onConfirm(model, selectedMethod, trx, amt);
            }
            dismiss();
        });

        binding.btnDeletePending.setOnClickListener(v -> {
            if (callback != null) {
                callback.onDelete(model);
            }
            dismiss();
        });
    }
}

package com.alipaybd.site.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.alipaybd.site.R;
import com.alipaybd.site.data.MessageDao;
import com.alipaybd.site.data.MessageModel;
import com.alipaybd.site.databinding.FragmentManualAddBinding;
import com.alipaybd.site.sync.QueueProcessor;
import com.alipaybd.site.util.Animations;
import com.alipaybd.site.util.PaymentMethods;
import com.alipaybd.site.util.SmsParser;
import com.alipaybd.site.util.ThemePaletteManager;

import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/**
 * Full-screen Manual Payment Entry form supporting both:
 * 1) Quick Manual Fields (phone, TrxID, amount, note)
 * 2) Full SMS mode (select Payment Method + paste full raw SMS; auto-extracts phone, TrxID, amount)
 */
public final class ManualAddFragment extends Fragment {

    private static final Pattern BD_PHONE_PATTERN = Pattern.compile("^(?:\\+?88)?01[3-9][0-9]{8}$");

    private FragmentManualAddBinding binding;
    private MessageDao messageDao;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private PaymentMethods.MethodInfo selectedMethod;
    private boolean isFullSmsMode = false;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentManualAddBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        messageDao = new MessageDao(requireContext());

        applyThemeStyling();
        setupModeToggle();
        setupMethodDropdown();
        setupValidationClearers();
        setupFullSmsControls();
        binding.btnSubmitManual.setOnClickListener(v -> submitPayment());
    }

    private void applyThemeStyling() {
        Context ctx = requireContext();
        boolean isDark = ThemePaletteManager.isNightModeActive(ctx);
        ThemePaletteManager.Palette palette = ThemePaletteManager.resolveActivePalette(ctx);
        binding.getRoot().setBackgroundColor(palette.screenBg(isDark));
    }

    private void setupModeToggle() {
        binding.toggleAddMode.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) {
                return;
            }
            isFullSmsMode = (checkedId == R.id.btnModeFullSms);
            binding.layoutManualFields.setVisibility(isFullSmsMode ? View.GONE : View.VISIBLE);
            binding.layoutFullSmsMode.setVisibility(isFullSmsMode ? View.VISIBLE : View.GONE);
            binding.tilCustomAddress.setError(null);
            binding.tilFullSms.setError(null);
        });
    }

    private void setupMethodDropdown() {
        PaymentMethodDropdownAdapter adapter =
                new PaymentMethodDropdownAdapter(requireContext(), PaymentMethods.getAll());
        binding.actMethod.setAdapter(adapter);

        selectedMethod = PaymentMethods.getAll().get(0);
        binding.actMethod.setText(selectedMethod.label, false);

        binding.actMethod.setOnItemClickListener((parent, view, position, id) -> {
            selectedMethod = adapter.getItem(position);
            boolean isOther = selectedMethod != null && selectedMethod.isOther();
            binding.tilCustomAddress.setVisibility(isOther ? View.VISIBLE : View.GONE);
            binding.tilMethod.setError(null);
        });
    }

    private void setupValidationClearers() {
        TextWatcher clearWatcher = new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                binding.tilCustomAddress.setError(null);
                binding.tilPhone.setError(null);
                binding.tilTrxId.setError(null);
                binding.tilAmount.setError(null);
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        };
        binding.etCustomAddress.addTextChangedListener(clearWatcher);
        binding.etPhone.addTextChangedListener(clearWatcher);
        binding.etTrxId.addTextChangedListener(clearWatcher);
        binding.etAmount.addTextChangedListener(clearWatcher);
    }

    private void setupFullSmsControls() {
        binding.btnPasteFullSms.setOnClickListener(v -> pasteFullSmsFromClipboard());
        binding.etFullSms.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                binding.tilFullSms.setError(null);
                updateDetectedPreview(s != null ? s.toString() : "");
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    private void pasteFullSmsFromClipboard() {
        try {
            ClipboardManager cm = (ClipboardManager) requireContext().getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null && cm.hasPrimaryClip()) {
                ClipData clip = cm.getPrimaryClip();
                if (clip != null && clip.getItemCount() > 0) {
                    CharSequence text = clip.getItemAt(0).coerceToText(requireContext());
                    if (text != null) {
                        binding.etFullSms.setText(text.toString().trim());
                        binding.etFullSms.setSelection(binding.etFullSms.length());
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void updateDetectedPreview(@NonNull String rawBody) {
        SmsParser.ParsedSms parsed = SmsParser.parse(rawBody);
        Context ctx = requireContext();
        int activeColor = ThemePaletteManager.resolveActivePalette(ctx)
                .primary(ThemePaletteManager.isNightModeActive(ctx));
        int mutedColor = ContextCompat.getColor(ctx, R.color.text_muted);

        if (parsed.amount > 0) {
            binding.tvDetectedAmount.setText(SmsParser.formatAmount(parsed.amount));
            binding.tvDetectedAmount.setTextColor(activeColor);
        } else {
            binding.tvDetectedAmount.setText(R.string.detected_none);
            binding.tvDetectedAmount.setTextColor(mutedColor);
        }

        if (!parsed.trxId.isEmpty()) {
            binding.tvDetectedTrxId.setText(parsed.trxId);
            binding.tvDetectedTrxId.setTextColor(activeColor);
        } else {
            binding.tvDetectedTrxId.setText(R.string.detected_none);
            binding.tvDetectedTrxId.setTextColor(mutedColor);
        }

        if (!parsed.phone.isEmpty()) {
            binding.tvDetectedPhone.setText(parsed.phone);
            binding.tvDetectedPhone.setTextColor(activeColor);
        } else {
            binding.tvDetectedPhone.setText(R.string.detected_none);
            binding.tvDetectedPhone.setTextColor(mutedColor);
        }
    }

    private void submitPayment() {
        if (selectedMethod == null) {
            selectedMethod = PaymentMethods.findByLabel(
                    binding.actMethod.getText() != null ? binding.actMethod.getText().toString() : "bKash");
            if (selectedMethod == null) {
                selectedMethod = PaymentMethods.getAll().get(0);
            }
        }

        String customAddress = textOf(binding.etCustomAddress.getText());
        boolean valid = true;
        if (selectedMethod.isOther() && customAddress.isEmpty()) {
            binding.tilCustomAddress.setError(getString(R.string.err_custom_address_required));
            valid = false;
        }

        final PaymentMethods.MethodInfo chosenMethod = selectedMethod;
        final String resolvedAddress = chosenMethod.isOther() ? customAddress : chosenMethod.address;

        if (isFullSmsMode) {
            String fullSms = binding.etFullSms.getText() != null
                    ? binding.etFullSms.getText().toString().trim()
                    : "";
            if (fullSms.isEmpty()) {
                binding.tilFullSms.setError(getString(R.string.err_full_sms_required));
                valid = false;
            }
            if (!valid) {
                return;
            }

            SmsParser.ParsedSms parsed = SmsParser.parse(fullSms);
            if (parsed.trxId.isEmpty() && parsed.amount <= 0) {
                binding.tilFullSms.setError(getString(R.string.err_full_sms_unrecognized));
                return;
            }

            savePaymentRecord(
                    chosenMethod,
                    resolvedAddress,
                    fullSms,
                    parsed.trxId,
                    parsed.amount,
                    parsed.phone,
                    ""
            );
            return;
        }

        String phone = textOf(binding.etPhone.getText());
        String trxId = textOf(binding.etTrxId.getText());
        String amountStr = textOf(binding.etAmount.getText());
        String note = textOf(binding.etNote.getText());

        if (!phone.isEmpty() && !BD_PHONE_PATTERN.matcher(phone).matches()) {
            binding.tilPhone.setError(getString(R.string.err_invalid_phone));
            valid = false;
        }
        if (trxId.isEmpty()) {
            binding.tilTrxId.setError(getString(R.string.err_trx_required));
            valid = false;
        }

        double amount = 0.0;
        try {
            amount = Double.parseDouble(amountStr);
            if (amount <= 0.0) {
                binding.tilAmount.setError(getString(R.string.err_amount_required));
                valid = false;
            }
        } catch (NumberFormatException e) {
            binding.tilAmount.setError(getString(R.string.err_amount_required));
            valid = false;
        }

        if (!valid) {
            return;
        }

        final double finalAmount = Math.round(amount * 100.0) / 100.0;
        final String formattedAmt = String.format(Locale.US, "%.2f", finalAmount);
        String syntheticMessage = PaymentMethods.buildManualMessage(
                chosenMethod, formattedAmt, phone, trxId, note
        );

        savePaymentRecord(chosenMethod, resolvedAddress, syntheticMessage, trxId, finalAmount, phone, note);
    }

    private void savePaymentRecord(
            @NonNull PaymentMethods.MethodInfo chosenMethod,
            @NonNull String resolvedAddress,
            @NonNull String messageBody,
            @NonNull String trxId,
            double amount,
            @NonNull String phone,
            @NonNull String note
    ) {
        binding.btnSubmitManual.setEnabled(false);

        executor.execute(() -> {
            if (!trxId.isEmpty() && messageDao.existsTrxId(trxId)) {
                mainHandler.post(() -> {
                    if (binding == null || !isAdded()) return;
                    binding.btnSubmitManual.setEnabled(true);
                    if (isFullSmsMode) {
                        binding.tilFullSms.setError(getString(R.string.err_duplicate_trx));
                    } else {
                        binding.tilTrxId.setError(getString(R.string.err_duplicate_trx));
                    }
                });
                return;
            }

            MessageModel m = new MessageModel();
            m.sender = resolvedAddress;
            m.body = messageBody;
            m.status = MessageModel.STATUS_COMPLETED;
            m.method = chosenMethod.label;
            m.isKnownMethod = true;
            m.trxId = trxId;
            m.amount = amount;
            m.source = MessageModel.SOURCE_MANUAL;
            m.phone = phone;
            m.note = note;
            m.syncStatus = MessageModel.SYNC_NOT_SENT;
            m.attempts = 0;
            m.createdAt = System.currentTimeMillis();
            m.completedAt = m.createdAt;

            messageDao.insertManual(m);
            QueueProcessor.getInstance(requireContext()).processQueueAsync(true);

            mainHandler.post(() -> {
                if (binding == null || !isAdded()) return;
                binding.btnSubmitManual.setEnabled(true);
                binding.btnSubmitManual.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
                showSuccessAndNavigateBack();
            });
        });
    }

    private void showSuccessAndNavigateBack() {
        binding.layoutSuccessOverlay.setVisibility(View.VISIBLE);
        Animations.playAnimatedVector(binding.ivManualSuccessCheck);
        clearForm();

        mainHandler.postDelayed(() -> {
            if (binding != null && isAdded()) {
                binding.layoutSuccessOverlay.setVisibility(View.GONE);
                if (getActivity() instanceof MainActivity) {
                    ((MainActivity) getActivity()).selectTab(MainActivity.TAB_MESSAGES);
                }
            }
        }, 950L);
    }

    private void clearForm() {
        binding.etCustomAddress.setText("");
        binding.etPhone.setText("");
        binding.etTrxId.setText("");
        binding.etAmount.setText("");
        binding.etNote.setText("");
        binding.etFullSms.setText("");
        updateDetectedPreview("");
    }

    @NonNull
    private static String textOf(@Nullable Editable e) {
        return e != null ? e.toString().trim() : "";
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        executor.shutdownNow();
    }
}

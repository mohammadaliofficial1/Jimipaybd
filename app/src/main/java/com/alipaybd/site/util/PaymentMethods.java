package com.alipaybd.site.util;

import android.graphics.Color;

import androidx.annotation.ColorInt;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.alipaybd.site.R;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Central registry of all supported payment methods, their SMS sender addresses,
 * brand colors, icons, auto-detection rules, and manual SMS templates.
 */
public final class PaymentMethods {

    public static final String CATEGORY_MOBILE = "Mobile Banking";
    public static final String CATEGORY_BANKS = "Banks";
    public static final String CATEGORY_QR = "Bangla QR";
    public static final String CATEGORY_OTHER = "Other";

    public static final String METHOD_UNKNOWN = "Unknown";
    public static final String METHOD_OTHER = "Other";

    public static final class MethodInfo {
        @NonNull public final String label;
        @NonNull public final String address;
        @ColorInt public final int color;
        @DrawableRes public final int iconRes;
        @NonNull public final String category;
        @NonNull public final List<String> aliases;

        public MethodInfo(
                @NonNull String label,
                @NonNull String address,
                @ColorInt int color,
                @DrawableRes int iconRes,
                @NonNull String category,
                @NonNull List<String> aliases
        ) {
            this.label = label;
            this.address = address;
            this.color = color;
            this.iconRes = iconRes;
            this.category = category;
            this.aliases = aliases;
        }

        public boolean isOther() {
            return METHOD_OTHER.equals(label);
        }
    }

    private static final List<MethodInfo> ALL_METHODS;
    private static final List<MethodInfo> CORE_METHODS;

    static {
        List<MethodInfo> list = new ArrayList<>();

        // Mobile Banking & MFS
        list.add(new MethodInfo("bKash", "bkash", 0xFFE2136E,
                R.drawable.ic_payment_wallet, CATEGORY_MOBILE, Collections.emptyList()));
        list.add(new MethodInfo("Nagad", "nagad", 0xFFF6921E,
                R.drawable.ic_payment_wallet, CATEGORY_MOBILE, Collections.emptyList()));
        list.add(new MethodInfo("Rocket", "16216", 0xFF8C3494,
                R.drawable.ic_payment_wallet, CATEGORY_MOBILE, Collections.singletonList("rocket")));
        list.add(new MethodInfo("Upay", "upay", 0xFFD97706,
                R.drawable.ic_payment_wallet, CATEGORY_MOBILE, Collections.emptyList()));
        list.add(new MethodInfo("Cellfin", "Islami.Bank", 0xFF006A4E,
                R.drawable.ic_payment_wallet, CATEGORY_MOBILE, Collections.singletonList("cellfin")));
        list.add(new MethodInfo("Tap", "tap", 0xFFFF5A00,
                R.drawable.ic_payment_wallet, CATEGORY_MOBILE, Collections.emptyList()));
        list.add(new MethodInfo("iPay", "09638900800", 0xFF00A651,
                R.drawable.ic_payment_wallet, CATEGORY_MOBILE, Collections.singletonList("ipay")));
        list.add(new MethodInfo("OK Wallet", "01401195496", 0xFF0066B3,
                R.drawable.ic_payment_wallet, CATEGORY_MOBILE, Collections.singletonList("ok wallet")));
        list.add(new MethodInfo("Sure Cash", "+8801717059542", 0xFF1B75BC,
                R.drawable.ic_payment_wallet, CATEGORY_MOBILE, Arrays.asList("16495", "surecash", "sure cash")));
        list.add(new MethodInfo("mCash (Islami Bank)", "mCash", 0xFF007A3D,
                R.drawable.ic_payment_wallet, CATEGORY_MOBILE, Collections.emptyList()));
        list.add(new MethodInfo("MyCash (Mercantile Bank)", "mycash", 0xFFD32F2F,
                R.drawable.ic_payment_wallet, CATEGORY_MOBILE, Collections.emptyList()));
        list.add(new MethodInfo("QCash", "qcash", 0xFF1565C0,
                R.drawable.ic_payment_wallet, CATEGORY_MOBILE, Collections.emptyList()));
        list.add(new MethodInfo("FastCash", "fastcash", 0xFF6A1B9A,
                R.drawable.ic_payment_wallet, CATEGORY_MOBILE, Collections.emptyList()));
        list.add(new MethodInfo("Super Pay", "+8809617621693", 0xFF00897B,
                R.drawable.ic_payment_wallet, CATEGORY_MOBILE, Collections.singletonList("super pay")));
        list.add(new MethodInfo("Easypaisa", "3737", 0xFF00A859,
                R.drawable.ic_payment_wallet, CATEGORY_MOBILE, Collections.singletonList("easypaisa")));

        // Banks (kept separate from Cellfin's Islami.Bank)
        list.add(new MethodInfo("Islami Bank", "IslamiBank", 0xFF005A32,
                R.drawable.ic_bank, CATEGORY_BANKS, Collections.emptyList()));
        list.add(new MethodInfo("City Bank", "CITY BANK", 0xFFB71C1C,
                R.drawable.ic_bank, CATEGORY_BANKS, Collections.singletonList("citybank")));

        CORE_METHODS = Collections.unmodifiableList(new ArrayList<>(list));

        // Bangla QR variants (same server address as parent method)
        list.add(new MethodInfo("bKash QR", "bkash", 0xFFE2136E,
                R.drawable.ic_qr, CATEGORY_QR, Collections.emptyList()));
        list.add(new MethodInfo("Nagad QR", "nagad", 0xFFF6921E,
                R.drawable.ic_qr, CATEGORY_QR, Collections.emptyList()));
        list.add(new MethodInfo("Rocket QR", "16216", 0xFF8C3494,
                R.drawable.ic_qr, CATEGORY_QR, Collections.emptyList()));
        list.add(new MethodInfo("Upay QR", "upay", 0xFFD97706,
                R.drawable.ic_qr, CATEGORY_QR, Collections.emptyList()));
        list.add(new MethodInfo("Tap QR", "tap", 0xFFFF5A00,
                R.drawable.ic_qr, CATEGORY_QR, Collections.emptyList()));
        list.add(new MethodInfo("Cellfin QR", "Islami.Bank", 0xFF006A4E,
                R.drawable.ic_qr, CATEGORY_QR, Collections.emptyList()));
        list.add(new MethodInfo("Islami Bank QR", "IslamiBank", 0xFF005A32,
                R.drawable.ic_qr, CATEGORY_QR, Collections.emptyList()));
        list.add(new MethodInfo("City Bank QR", "CITY BANK", 0xFFB71C1C,
                R.drawable.ic_qr, CATEGORY_QR, Collections.emptyList()));

        // Custom Other option
        list.add(new MethodInfo(METHOD_OTHER, "", 0xFF64748B,
                R.drawable.ic_payment_wallet, CATEGORY_OTHER, Collections.emptyList()));

        ALL_METHODS = Collections.unmodifiableList(list);
    }

    private PaymentMethods() {
    }

    @NonNull
    public static List<MethodInfo> getAll() {
        return ALL_METHODS;
    }

    @NonNull
    public static List<MethodInfo> getCoreMethods() {
        return CORE_METHODS;
    }

    /**
     * Auto-detects a payment method from an incoming SMS sender address.
     * Matches case-insensitively, trimmed, and compares with/without +88 or 88 prefix.
     * Returns null if sender does not match any known payment method.
     */
    @Nullable
    public static MethodInfo detectFromSender(@Nullable String sender) {
        if (sender == null) {
            return null;
        }
        String normSender = normalizePhoneOrSender(sender);
        if (normSender.isEmpty()) {
            return null;
        }

        // Check core (non-QR, non-Other) methods first so parent methods win over QR duplicates
        for (MethodInfo info : CORE_METHODS) {
            if (matchesCandidate(normSender, info.address)) {
                return info;
            }
            for (String alias : info.aliases) {
                if (matchesCandidate(normSender, alias)) {
                    return info;
                }
            }
        }
        return null;
    }

    private static boolean matchesCandidate(@NonNull String normSender, @NonNull String candidate) {
        String normCandidate = normalizePhoneOrSender(candidate);
        if (normCandidate.isEmpty()) {
            return false;
        }
        if (normSender.equals(normCandidate)) {
            return true;
        }
        // Strip BD country prefixes (+88 or 88) for numeric phone-number senders
        String sNoPrefix = stripBdPrefix(normSender);
        String cNoPrefix = stripBdPrefix(normCandidate);
        return !sNoPrefix.isEmpty() && sNoPrefix.equals(cNoPrefix);
    }

    @NonNull
    private static String normalizePhoneOrSender(@NonNull String value) {
        return value.trim().toLowerCase(Locale.US);
    }

    @NonNull
    private static String stripBdPrefix(@NonNull String value) {
        if (value.startsWith("+880")) {
            return value.substring(3); // leaves 01...
        }
        if (value.startsWith("880") && value.length() > 10) {
            return value.substring(2); // leaves 01...
        }
        if (value.startsWith("+88")) {
            return value.substring(3);
        }
        return value;
    }

    @Nullable
    public static MethodInfo findByLabel(@Nullable String label) {
        if (label == null) {
            return null;
        }
        String trimmed = label.trim();
        for (MethodInfo info : ALL_METHODS) {
            if (info.label.equalsIgnoreCase(trimmed)) {
                return info;
            }
        }
        return null;
    }

    @ColorInt
    public static int getBadgeColor(@Nullable String methodLabel) {
        MethodInfo info = findByLabel(methodLabel);
        if (info != null) {
            return info.color;
        }
        return 0xFF64748B;
    }

    /**
     * Resolves the sender address to transmit to /api/add-data.
     */
    @NonNull
    public static String resolveAddress(@Nullable String methodLabel, @Nullable String fallbackSender) {
        MethodInfo info = findByLabel(methodLabel);
        if (info != null && !info.address.isEmpty()) {
            return info.address;
        }
        return fallbackSender != null ? fallbackSender.trim() : "";
    }

    /**
     * Builds a synthetic raw SMS message matching the selected payment method's format
     * so the backend /api/add-data endpoint can parse amount and TrxID accurately.
     */
    @NonNull
    public static String buildManualMessage(
            @NonNull MethodInfo method,
            @NonNull String amount,
            @Nullable String phone,
            @NonNull String trxId,
            @Nullable String note
    ) {
        String safePhone = (phone == null || phone.trim().isEmpty()) ? "01700000000" : phone.trim();
        String safeAmount = amount.trim();
        String safeTrx = trxId.trim();

        String base;
        String labelLower = method.label.toLowerCase(Locale.US);
        if (labelLower.startsWith("bkash")) {
            base = "You have received Tk " + safeAmount + " from " + safePhone + ". TrxID " + safeTrx;
        } else if (labelLower.startsWith("nagad")) {
            base = "Money Received. Amount: Tk " + safeAmount + " Sender: " + safePhone + " TxnID: " + safeTrx;
        } else if (labelLower.startsWith("rocket")) {
            base = "Tk" + safeAmount + " received from " + safePhone + ". TxnID:" + safeTrx;
        } else if (labelLower.startsWith("upay")) {
            base = "Your account has been successfully credited by Tk. " + safeAmount + " from " + safePhone + ". TrxID " + safeTrx;
        } else if (labelLower.startsWith("cellfin")) {
            base = "You have received Tk " + safeAmount + " from " + safePhone + ". TrxId: " + safeTrx;
        } else if (labelLower.startsWith("super pay")) {
            base = "Money Received. Amount: Tk " + safeAmount + " Sender: " + safePhone + " TxnID: " + safeTrx;
        } else {
            base = "You have received Tk " + safeAmount + " from " + safePhone + ". TrxID " + safeTrx;
        }

        if (note != null && !note.trim().isEmpty()) {
            return base + " Ref: " + note.trim();
        }
        return base;
    }
}

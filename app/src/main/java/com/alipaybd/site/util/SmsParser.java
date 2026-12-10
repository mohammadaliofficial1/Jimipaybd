package com.alipaybd.site.util;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Local SMS parsing helper for UI display and Manual Full-SMS extraction.
 * Extracts TrxID, amount, and optional sender phone safely without crashing on malformed messages.
 */
public final class SmsParser {

    private static final Pattern TRX_PATTERN = Pattern.compile(
            "(?i)(?:trx\\s?id|txn\\s?id|tx\\s?id|transaction\\s?id)\\s*(?:is|[:\\-#])?\\s*([A-Z0-9]{5,})"
    );

    private static final Pattern AMOUNT_PREFIX_PATTERN = Pattern.compile(
            "(?i)(?:tk\\.?|bdt|৳|amount\\s*[:\\-]?)\\s*([0-9,]+(?:\\.[0-9]{1,2})?)"
    );

    private static final Pattern AMOUNT_SUFFIX_PATTERN = Pattern.compile(
            "(?i)([0-9,]+(?:\\.[0-9]{1,2})?)\\s*(?:tk\\.?|bdt|taka|৳)"
    );

    private static final Pattern PHONE_PATTERN = Pattern.compile(
            "(?:\\+?88)?(01[3-9][0-9]{2}[\\s\\-]?[0-9]{6})"
    );

    public static final class ParsedSms {
        @NonNull public final String trxId;
        public final double amount;
        @NonNull public final String phone;

        public ParsedSms(@NonNull String trxId, double amount, @NonNull String phone) {
            this.trxId = trxId;
            this.amount = amount;
            this.phone = phone;
        }
    }

    private SmsParser() {
    }

    @NonNull
    public static ParsedSms parse(@Nullable String body) {
        if (body == null || body.trim().isEmpty()) {
            return new ParsedSms("", 0.0, "");
        }

        String trxId = "";
        double amount = 0.0;
        String phone = "";

        try {
            Matcher trxMatcher = TRX_PATTERN.matcher(body);
            if (trxMatcher.find()) {
                String matched = trxMatcher.group(1);
                if (matched != null) {
                    trxId = matched.trim();
                }
            }
        } catch (Exception ignored) {
        }

        try {
            Matcher amountMatcher = AMOUNT_PREFIX_PATTERN.matcher(body);
            if (amountMatcher.find()) {
                String rawAmount = amountMatcher.group(1);
                if (rawAmount != null) {
                    amount = Double.parseDouble(rawAmount.replace(",", "").trim());
                }
            }
            if (amount <= 0.0) {
                Matcher suffixMatcher = AMOUNT_SUFFIX_PATTERN.matcher(body);
                if (suffixMatcher.find()) {
                    String rawAmount = suffixMatcher.group(1);
                    if (rawAmount != null) {
                        amount = Double.parseDouble(rawAmount.replace(",", "").trim());
                    }
                }
            }
        } catch (Exception ignored) {
            amount = 0.0;
        }

        try {
            Matcher phoneMatcher = PHONE_PATTERN.matcher(body);
            if (phoneMatcher.find()) {
                String matchedPhone = phoneMatcher.group(1);
                if (matchedPhone != null) {
                    phone = matchedPhone.replaceAll("[\\s\\-]", "").trim();
                }
            }
        } catch (Exception ignored) {
        }

        return new ParsedSms(trxId, amount, phone);
    }

    @NonNull
    public static String formatAmount(double amount) {
        if (amount <= 0) {
            return "৳0.00";
        }
        if (Math.abs(amount - Math.rint(amount)) < 0.001) {
            return String.format(Locale.US, "৳%,.0f", amount);
        }
        return String.format(Locale.US, "৳%,.2f", amount);
    }

    @NonNull
    public static String formatAmountNumeric(double amount) {
        if (amount <= 0) {
            return "";
        }
        return String.format(Locale.US, "%.2f", amount);
    }
}

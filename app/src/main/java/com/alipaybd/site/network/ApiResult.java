package com.alipaybd.site.network;

import androidx.annotation.NonNull;

/**
 * Immutable result wrapper for all backend API calls.
 */
public final class ApiResult {

    public final boolean ok;
    @NonNull public final String status;
    @NonNull public final String message;
    public final boolean networkError;
    public final int httpCode;
    @NonNull public final String userName;

    public ApiResult(
            boolean ok,
            @NonNull String status,
            @NonNull String message,
            boolean networkError,
            int httpCode
    ) {
        this(ok, status, message, networkError, httpCode, "");
    }

    public ApiResult(
            boolean ok,
            @NonNull String status,
            @NonNull String message,
            boolean networkError,
            int httpCode,
            @NonNull String userName
    ) {
        this.ok = ok;
        this.status = status;
        this.message = message;
        this.networkError = networkError;
        this.httpCode = httpCode;
        this.userName = userName;
    }

    /**
     * Returns true when the server explicitly indicated the key/plan is expired (status "2").
     */
    public boolean isExpiredKey() {
        return !networkError && "2".equals(status);
    }

    /**
     * Returns true for definitive server rejections (status 0/2/3) that should NOT be retried blindly.
     */
    public boolean isDefinitiveRejection() {
        return !ok && !networkError && ("0".equals(status) || "2".equals(status) || "3".equals(status));
    }
}

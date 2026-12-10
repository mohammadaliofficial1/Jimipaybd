package com.alipaybd.site.network;

/**
 * Central API configuration constants for Ali Pay BD backend.
 */
public final class ApiConfig {

    public static final String BASE_URL = "https://alipaybd.site";
    public static final String ENDPOINT_DEVICE_CONNECT = BASE_URL + "/api/device-connect";
    public static final String ENDPOINT_ADD_DATA = BASE_URL + "/api/add-data";
    public static final String PORTAL_URL = "https://alipaybd.site";

    public static final int CONNECT_TIMEOUT_MS = 15_000;
    public static final int READ_TIMEOUT_MS = 20_000;

    private ApiConfig() {
    }
}

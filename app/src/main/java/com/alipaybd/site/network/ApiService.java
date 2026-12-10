package com.alipaybd.site.network;

import android.content.Context;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.alipaybd.site.R;
import com.alipaybd.site.sync.DeviceStatusCollector;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pure HttpURLConnection client for Ali Pay BD backend endpoints.
 * Sends application/x-www-form-urlencoded UTF-8 POST bodies with 15s/20s timeouts.
 */
public final class ApiService {

    private final Context appContext;

    public ApiService(@NonNull Context context) {
        this.appContext = context.getApplicationContext();
    }

    @NonNull
    public ApiResult deviceConnect(
            @NonNull String userEmail,
            @NonNull String deviceKey,
            @NonNull String deviceIp,
            @Nullable DeviceStatusCollector.Telemetry telemetry
    ) {
        Map<String, String> params = buildBaseParams(userEmail, deviceKey, deviceIp, telemetry);
        return postForm(ApiConfig.ENDPOINT_DEVICE_CONNECT, params, true);
    }

    @NonNull
    public ApiResult addData(
            @NonNull String userEmail,
            @NonNull String deviceKey,
            @NonNull String deviceIp,
            @Nullable DeviceStatusCollector.Telemetry telemetry,
            @NonNull String address,
            @NonNull String rawMessage
    ) {
        Map<String, String> params = buildBaseParams(userEmail, deviceKey, deviceIp, telemetry);
        params.put("address", address);
        params.put("message", rawMessage);
        return postForm(ApiConfig.ENDPOINT_ADD_DATA, params, false);
    }

    @NonNull
    private Map<String, String> buildBaseParams(
            @NonNull String userEmail,
            @NonNull String deviceKey,
            @NonNull String deviceIp,
            @Nullable DeviceStatusCollector.Telemetry telemetry
    ) {
        Map<String, String> map = new LinkedHashMap<>();
        map.put("user_email", userEmail.trim());
        map.put("device_key", deviceKey.trim());
        map.put("device_ip", deviceIp.trim());
        map.put("android_id", deviceIp.trim());
        map.put("android_version", Build.VERSION.RELEASE != null ? Build.VERSION.RELEASE : "");
        map.put("sdk", String.valueOf(Build.VERSION.SDK_INT));
        map.put("model", Build.MODEL != null ? Build.MODEL : "");
        map.put("brand", Build.BRAND != null ? Build.BRAND : "");
        map.put("manufacturer", Build.MANUFACTURER != null ? Build.MANUFACTURER : "");
        map.put("fingerprint", Build.FINGERPRINT != null ? Build.FINGERPRINT : "");

        if (telemetry != null) {
            if (telemetry.batteryPercent >= 0) {
                map.put("battery", String.valueOf(telemetry.batteryPercent));
            }
            map.put("charging", telemetry.isCharging ? "1" : "0");
            map.put("health", telemetry.health);
            if (telemetry.latitude != null && telemetry.longitude != null) {
                map.put("latitude", String.valueOf(telemetry.latitude));
                map.put("longitude", String.valueOf(telemetry.longitude));
            }
        }
        return map;
    }

    @NonNull
    private ApiResult postForm(
            @NonNull String endpoint,
            @NonNull Map<String, String> params,
            boolean isDeviceConnect
    ) {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(endpoint);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("POST");
            conn.setConnectTimeout(ApiConfig.CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(ApiConfig.READ_TIMEOUT_MS);
            conn.setDoInput(true);
            conn.setDoOutput(true);
            conn.setUseCaches(false);
            conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
            conn.setRequestProperty("Accept", "application/json");

            String encodedBody = encodeForm(params);
            try (OutputStream os = conn.getOutputStream();
                 BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(os, StandardCharsets.UTF_8))) {
                writer.write(encodedBody);
                writer.flush();
            }

            int code = conn.getResponseCode();
            InputStream is = (code >= 200 && code < 400) ? conn.getInputStream() : conn.getErrorStream();
            String rawResponse = readStream(is);

            if (code >= 500) {
                return new ApiResult(false, "", appContext.getString(R.string.err_server_generic), true, code);
            }

            return parseResponse(rawResponse, code, isDeviceConnect);
        } catch (IOException e) {
            return new ApiResult(false, "", appContext.getString(R.string.err_network_unavailable), true, -1);
        } catch (Exception e) {
            return new ApiResult(false, "", appContext.getString(R.string.err_server_generic), true, -1);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    @NonNull
    private ApiResult parseResponse(@Nullable String raw, int httpCode, boolean isDeviceConnect) {
        if (raw == null || raw.trim().isEmpty()) {
            return new ApiResult(false, "", appContext.getString(R.string.err_server_generic), false, httpCode);
        }
        try {
            JSONObject json = new JSONObject(raw.trim());
            Object statusObj = json.opt("status");
            String status = statusObj != null ? String.valueOf(statusObj).trim() : "";
            String serverMessage = json.optString("message", "").trim();

            if ("1".equals(status)) {
                String extractedName = extractUserName(json);
                return new ApiResult(true, "1", serverMessage, false, httpCode, extractedName);
            }

            if (isDeviceConnect) {
                switch (status) {
                    case "0":
                        return new ApiResult(false, "0",
                                appContext.getString(R.string.err_server_connect_failed), false, httpCode);
                    case "2":
                        return new ApiResult(false, "2",
                                appContext.getString(R.string.err_key_expired), false, httpCode);
                    case "3":
                        return new ApiResult(false, "3",
                                appContext.getString(R.string.err_different_device), false, httpCode);
                    default:
                        return new ApiResult(false, status,
                                appContext.getString(R.string.err_server_generic), false, httpCode);
                }
            } else {
                String friendly = serverMessage.isEmpty()
                        ? appContext.getString(R.string.err_server_generic)
                        : serverMessage;
                return new ApiResult(false, status, friendly, false, httpCode);
            }
        } catch (Exception e) {
            return new ApiResult(false, "", appContext.getString(R.string.err_server_generic), false, httpCode);
        }
    }

    @NonNull
    private static String extractUserName(@NonNull JSONObject json) {
        String[] keys = {"name", "user_name", "merchant_name", "full_name", "username"};
        for (String k : keys) {
            String v = json.optString(k, "").trim();
            if (!v.isEmpty() && !"null".equalsIgnoreCase(v)) {
                return v;
            }
        }
        JSONObject userObj = json.optJSONObject("user");
        if (userObj == null) {
            userObj = json.optJSONObject("data");
        }
        if (userObj != null) {
            for (String k : keys) {
                String v = userObj.optString(k, "").trim();
                if (!v.isEmpty() && !"null".equalsIgnoreCase(v)) {
                    return v;
                }
            }
        }
        return "";
    }

    @NonNull
    private static String encodeForm(@NonNull Map<String, String> params) throws IOException {
        StringBuilder sb = new StringBuilder();
        boolean first = true;
        for (Map.Entry<String, String> entry : params.entrySet()) {
            if (!first) {
                sb.append('&');
            }
            first = false;
            String key = URLEncoder.encode(entry.getKey(), "UTF-8");
            String val = URLEncoder.encode(entry.getValue() != null ? entry.getValue() : "", "UTF-8");
            sb.append(key).append('=').append(val);
        }
        return sb.toString();
    }

    @NonNull
    private static String readStream(@Nullable InputStream is) throws IOException {
        if (is == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
        }
        return sb.toString();
    }
}

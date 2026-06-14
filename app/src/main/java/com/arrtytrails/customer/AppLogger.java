package com.arrtytrails.customer;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.provider.Settings;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

public final class AppLogger {
    private static final String PREFS = "arrty_customer_app_prefs";
    private static final String KEY_DEVICE_ID = "device_id";
    private static final String KEY_FIRST_OPEN_LOGGED = "first_open_logged";

    private AppLogger() {}

    public static String getDeviceId(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String existing = prefs.getString(KEY_DEVICE_ID, null);
        if (existing != null && !existing.trim().isEmpty()) return existing;
        String androidId = "";
        try {
            androidId = Settings.Secure.getString(context.getContentResolver(), Settings.Secure.ANDROID_ID);
        } catch (Exception ignored) {}
        String id = "ATC-" + UUID.randomUUID().toString();
        if (androidId != null && androidId.length() >= 8) {
            id = "ATC-" + androidId + "-" + UUID.randomUUID().toString().substring(0, 8);
        }
        prefs.edit().putString(KEY_DEVICE_ID, id).apply();
        return id;
    }

    public static void logFirstOpenIfNeeded(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!prefs.getBoolean(KEY_FIRST_OPEN_LOGGED, false)) {
            prefs.edit().putBoolean(KEY_FIRST_OPEN_LOGGED, true).apply();
            log(context, "first_open_download", "", "", "");
        }
    }

    public static void log(Context context, String event, String pageUrl, String orderId, String extra) {
        if (context == null || event == null || event.trim().isEmpty()) return;
        Context appContext = context.getApplicationContext();
        new Thread(() -> {
            try {
                String postData = "secret=" + enc(AppConfig.APP_LOG_SECRET) +
                        "&event=" + enc(event) +
                        "&device_id=" + enc(getDeviceId(appContext)) +
                        "&app_name=" + enc(AppConfig.APP_NAME) +
                        "&app_version=" + enc(AppConfig.VERSION_NAME) +
                        "&package=" + enc(appContext.getPackageName()) +
                        "&platform=" + enc("android") +
                        "&brand=" + enc(Build.BRAND) +
                        "&manufacturer=" + enc(Build.MANUFACTURER) +
                        "&model=" + enc(Build.MODEL) +
                        "&sdk=" + enc(String.valueOf(Build.VERSION.SDK_INT)) +
                        "&page_url=" + enc(pageUrl) +
                        "&order_id=" + enc(orderId) +
                        "&extra=" + enc(extra);

                URL url = new URL(AppConfig.APP_LOGGER_URL);
                HttpURLConnection conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod("POST");
                conn.setConnectTimeout(12000);
                conn.setReadTimeout(12000);
                conn.setDoOutput(true);
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
                conn.setRequestProperty("User-Agent", "ArrtyTrailsCustomerApp/" + AppConfig.VERSION_NAME + " Android");
                byte[] bytes = postData.getBytes(StandardCharsets.UTF_8);
                conn.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream os = conn.getOutputStream()) {
                    os.write(bytes);
                }
                conn.getResponseCode();
                conn.disconnect();
            } catch (Exception ignored) {
                // Logging must never break customer browsing/order flow.
            }
        }).start();
    }

    private static String enc(String value) throws Exception {
        return URLEncoder.encode(value == null ? "" : value, "UTF-8");
    }
}

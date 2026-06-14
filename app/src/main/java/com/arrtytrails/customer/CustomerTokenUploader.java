package com.arrtytrails.customer;

import android.content.Context;
import android.os.Build;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public final class CustomerTokenUploader {
    private CustomerTokenUploader() {}

    public static void upload(Context context, String token) {
        if (context == null || token == null || token.trim().isEmpty()) return;
        Context appContext = context.getApplicationContext();
        new Thread(() -> {
            try {
                String postData = "secret=" + enc(AppConfig.PUSH_REGISTER_SECRET) +
                        "&token=" + enc(token) +
                        "&device_id=" + enc(AppLogger.getDeviceId(appContext)) +
                        "&app_version=" + enc(AppConfig.VERSION_NAME) +
                        "&device=" + enc(Build.MANUFACTURER + " " + Build.MODEL) +
                        "&platform=" + enc("android") +
                        "&package=" + enc(appContext.getPackageName());

                URL url = new URL(AppConfig.PUSH_REGISTER_URL);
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
                int code = conn.getResponseCode();
                conn.disconnect();
                if (code >= 200 && code < 300) {
                    AppLogger.log(appContext, "push_token_registered", "", "", "customer_fcm_registered");
                }
            } catch (Exception ignored) {
                // Silent by design: token upload retries when app opens or FCM refreshes token.
            }
        }).start();
    }

    private static String enc(String value) throws Exception {
        return URLEncoder.encode(value == null ? "" : value, "UTF-8");
    }
}

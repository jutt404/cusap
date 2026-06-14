package com.arrtytrails.customer;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;

public class ArrtyCustomerMessagingService extends FirebaseMessagingService {
    private static final String CHANNEL_ID = "arrty_customer_offers";

    @Override
    public void onNewToken(String token) {
        super.onNewToken(token);
        CustomerTokenUploader.upload(getApplicationContext(), token);
    }

    @Override
    public void onMessageReceived(RemoteMessage message) {
        super.onMessageReceived(message);

        String title = "Arrty Trails";
        String body = "Tap to open app";
        String code = "";
        String targetUrl = AppConfig.HOME_URL;
        String type = "customer_broadcast";

        RemoteMessage.Notification notification = message.getNotification();
        if (notification != null) {
            if (notification.getTitle() != null && !notification.getTitle().isEmpty()) title = notification.getTitle();
            if (notification.getBody() != null && !notification.getBody().isEmpty()) body = notification.getBody();
        }

        Map<String, String> data = message.getData();
        if (data != null) {
            if (data.containsKey("title")) title = safe(data.get("title"), title);
            if (data.containsKey("body")) body = safe(data.get("body"), body);
            if (data.containsKey("msg")) body = safe(data.get("msg"), body);
            if (data.containsKey("code")) code = safe(data.get("code"), "");
            if (data.containsKey("coupon_code")) code = safe(data.get("coupon_code"), code);
            if (data.containsKey("url")) targetUrl = safe(data.get("url"), targetUrl);
            if (data.containsKey("link")) targetUrl = safe(data.get("link"), targetUrl);
            if (data.containsKey("type")) type = safe(data.get("type"), type);
        }

        showNotification(title, body, code, targetUrl);
        AppLogger.log(getApplicationContext(), "push_received", targetUrl, "", type + (code.isEmpty() ? "" : (" code=" + code)));
    }

    private String safe(String value, String fallback) {
        if (value == null) return fallback;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? fallback : trimmed;
    }

    private void showNotification(String title, String body, String code, String targetUrl) {
        NotificationManager manager = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Arrty Trails Offers",
                    NotificationManager.IMPORTANCE_HIGH
            );
            channel.setDescription("Customer offers, coupon codes, and app notices");
            channel.enableLights(true);
            channel.setLightColor(Color.rgb(200, 155, 60));
            channel.enableVibration(true);
            manager.createNotificationChannel(channel);
        }

        String openUrl = normalizeUrlForIntent(targetUrl);
        Intent openIntent = new Intent(this, MainActivity.class);
        openIntent.setAction(Intent.ACTION_VIEW);
        openIntent.setData(Uri.parse(openUrl));
        openIntent.putExtra("target_url", openUrl);
        openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);

        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;
        PendingIntent openPendingIntent = PendingIntent.getActivity(this, Math.abs(openUrl.hashCode()), openIntent, flags);

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL_ID)
                : new Notification.Builder(this);

        builder.setSmallIcon(R.drawable.ic_stat_notification)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setContentIntent(openPendingIntent)
                .setWhen(System.currentTimeMillis())
                .setShowWhen(true)
                .setPriority(Notification.PRIORITY_HIGH)
                .setDefaults(Notification.DEFAULT_ALL);

        String cleanedCode = code == null ? "" : code.trim();
        if (!cleanedCode.isEmpty()) {
            Intent copyIntent = new Intent(this, CouponCopyReceiver.class);
            copyIntent.setAction(CouponCopyReceiver.ACTION_COPY_COUPON);
            copyIntent.putExtra(CouponCopyReceiver.EXTRA_CODE, cleanedCode);
            int copyFlags = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) copyFlags |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent copyPendingIntent = PendingIntent.getBroadcast(this, Math.abs(cleanedCode.hashCode()), copyIntent, copyFlags);
            builder.addAction(R.drawable.ic_stat_notification, "Copy Code", copyPendingIntent);
        }

        manager.notify((int) System.currentTimeMillis(), builder.build());
    }

    private String normalizeUrlForIntent(String rawUrl) {
        if (rawUrl == null || rawUrl.trim().isEmpty()) return AppConfig.HOME_URL;
        String url = rawUrl.trim();
        if (url.startsWith("/")) return "https://arrtytrails.site" + url;
        if (url.startsWith("https://arrtytrails.site") || url.startsWith("https://www.arrtytrails.site")) return url;
        if (url.startsWith("http://arrtytrails.site") || url.startsWith("http://www.arrtytrails.site")) return url.replaceFirst("(?i)^http:", "https:");
        return AppConfig.HOME_URL;
    }
}

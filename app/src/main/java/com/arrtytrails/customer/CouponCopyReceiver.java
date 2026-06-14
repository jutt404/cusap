package com.arrtytrails.customer;

import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

public class CouponCopyReceiver extends BroadcastReceiver {
    public static final String ACTION_COPY_COUPON = "com.arrtytrails.customer.COPY_COUPON";
    public static final String EXTRA_CODE = "coupon_code";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) return;
        String code = intent.getStringExtra(EXTRA_CODE);
        if (code == null) code = "";
        code = code.trim();
        if (code.isEmpty()) return;
        try {
            ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newPlainText("Arrty Trails Coupon", code));
            }
            AppLogger.log(context.getApplicationContext(), "coupon_code_copied", "", "", code);
            Toast.makeText(context, "Coupon copied: " + code, Toast.LENGTH_SHORT).show();
        } catch (Exception ignored) {}
    }
}

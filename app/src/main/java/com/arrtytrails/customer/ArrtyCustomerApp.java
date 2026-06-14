package com.arrtytrails.customer;

import android.app.Application;

import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;

public class ArrtyCustomerApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        try {
            if (FirebaseApp.getApps(this).isEmpty()) {
                FirebaseOptions options = new FirebaseOptions.Builder()
                        .setProjectId(AppConfig.FIREBASE_PROJECT_ID)
                        .setGcmSenderId(AppConfig.FIREBASE_SENDER_ID)
                        .setApplicationId(AppConfig.FIREBASE_APP_ID)
                        .setApiKey(AppConfig.FIREBASE_API_KEY)
                        .build();
                FirebaseApp.initializeApp(this, options);
            }
        } catch (Exception ignored) {
            // Keep app running even if Firebase config is being changed on the server/app side.
        }
    }
}

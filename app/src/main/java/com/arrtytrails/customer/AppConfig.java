package com.arrtytrails.customer;

public final class AppConfig {
    private AppConfig() {}

    public static final String APP_NAME = "Arrty Trails";
    public static final String ORGANIZATION = "Arrty Trails";
    public static final String APP_CREATOR = "Wzdev";
    public static final String VERSION_NAME = "1.1";

    public static final String HOME_URL = "https://arrtytrails.site/";
    public static final String APP_LOGGER_URL = "https://arrtytrails.site/app_logger.php";
    public static final String APP_LOG_SECRET = "ArrtyTrailsCustomerAppLog_2026_Change_Me";

    // Customer notification registration endpoint. Upload the customer_push folder to website root.
    public static final String PUSH_REGISTER_URL = "https://arrtytrails.site/customer_push/register_device.php";
    public static final String PUSH_REGISTER_SECRET = "ArrtyTrailsCustomerRegister_2026_Change_Me";

    // Firebase public mobile config. These are not admin/database secrets.
    // For best Play Store setup, add package com.arrtytrails.customer in Firebase and replace FIREBASE_APP_ID with its Android app ID.
    public static final String FIREBASE_PROJECT_ID = "wahidzamman-5a83f";
    public static final String FIREBASE_SENDER_ID = "114083555557";
    public static final String FIREBASE_APP_ID = "1:114083555557:android:a02289d4c44a10eeed4c0c";
    public static final String FIREBASE_API_KEY = "AIzaSyCn65MA-5EVHQpw3i4YQCeS5H5F7dvyVMs";

    public static final String[] ALLOWED_HOSTS = new String[] {
            "arrtytrails.site",
            "www.arrtytrails.site"
    };
}

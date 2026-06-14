# Arrty Trails Customer Android App v1.1

Customer app for `https://arrtytrails.site/`.

## What this app does

- Opens Arrty Trails public website inside a secure WebView.
- Customers can browse products, add to cart, place order, and open receipt page.
- Receipt printing is supported through Android print dialog.
- Receipt download button is injected on receipt pages and saves a professional HTML receipt to Downloads.
- JavaScript alert/confirm/prompt dialogs use app title. Error-like messages show **App Error System** instead of `https://arrtytrails.site says`.
- Pull/scroll-down refresh is enabled.
- All `https://arrtytrails.site/` and `https://www.arrtytrails.site/` links are registered as Android app links.
- App usage/order events are sent to `https://arrtytrails.site/app_logger.php`.

## Version

- App name: `Arrty Trails`
- Package: `com.arrtytrails.customer`
- Version name: `1.1`
- Version code: `110`

## Permissions

Only these permissions are used:

- `INTERNET`
- `ACCESS_NETWORK_STATE`

No SMS, contacts, camera, install packages, overlay, accessibility, or broad storage permission is requested.

## Server logging setup

Upload the website ZIP contents to your website root. It adds:

- `app_logger.php`
- `app_customer_stats.php`
- `storage/.htaccess`

The log file will be created automatically at:

`storage/app_customer_usage.log`

View summary stats here after upload:

`https://arrtytrails.site/app_customer_stats.php?secret=ArrtyTrailsCustomerAppLog_2026_Change_Me`

Change the secret in both files before public release:

- Android: `app/src/main/java/com/arrtytrails/customer/AppConfig.java`
- Website: `app_logger.php` and `app_customer_stats.php`

## Important app links note

For Android to open every `https://arrtytrails.site/` link directly in the app without chooser, upload a valid Digital Asset Links file to:

`https://arrtytrails.site/.well-known/assetlinks.json`

It must contain your final signed APK/AAB SHA-256 certificate fingerprint and package name `com.arrtytrails.customer`.

Customer Push Notifications Added
---------------------------------
This customer app now registers a Firebase FCM token with:
https://arrtytrails.site/customer_push/register_device.php

Notification support includes:
- Normal website/customer alerts.
- Coupon push notifications.
- A notification action button named "Copy Code" when the PHP sender includes a code value.
- Tapping notification opens the Arrty Trails app and loads the supplied link/url.

Important:
- Upload the provided CUSTOMER_PUSH server ZIP to website root first.
- Add CUSTOMER_PUSH_SEND_SECRET and CUSTOMER_PUSH_REGISTER_SECRET into your website .env.
- CUSTOMER_PUSH_REGISTER_SECRET must match AppConfig.PUSH_REGISTER_SECRET.
- CUSTOMER_PUSH_SEND_SECRET stays only on the server and inside your private notification send URL.
- App users must open the app at least once so their device token registers.

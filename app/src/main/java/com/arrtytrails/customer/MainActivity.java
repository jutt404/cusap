package com.arrtytrails.customer;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.print.PrintManager;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.print.PrintAttributes;
import android.print.PrintDocumentAdapter;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.JsPromptResult;
import android.webkit.JsResult;
import android.webkit.MimeTypeMap;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

import com.google.firebase.messaging.FirebaseMessaging;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int FILE_CHOOSER_REQUEST_CODE = 8301;

    private WebView webView;
    private ProgressBar progressBar;
    private LinearLayout errorView;
    private SwipeRefreshLayout swipeRefreshLayout;
    private String lastRequestedUrl = AppConfig.HOME_URL;
    private ValueCallback<Uri[]> filePathCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AppLogger.logFirstOpenIfNeeded(this);
        AppLogger.log(this, "app_open", "", "", "");
        buildLayout();
        setupWebView();
        requestNotificationPermission();
        registerFcmToken();
        handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        String url = resolveTargetUrl(intent);
        loadUrl(url);
    }

    private String resolveTargetUrl(Intent intent) {
        if (intent == null) return AppConfig.HOME_URL;
        Uri dataUri = intent.getData();
        if (dataUri != null) {
            String fromData = normalizeTargetUrl(dataUri.toString());
            if (fromData != null) return fromData;
        }
        Bundle extras = intent.getExtras();
        if (extras != null) {
            String directUrl = firstNonEmptyExtra(extras, "target_url", "url", "link", "deep_link", "gcm.n.link", "google.c.a.link");
            String normalized = normalizeTargetUrl(directUrl);
            if (normalized != null) return normalized;
        }
        return AppConfig.HOME_URL;
    }

    private String firstNonEmptyExtra(Bundle extras, String... keys) {
        for (String key : keys) {
            if (!extras.containsKey(key)) continue;
            Object value = extras.get(key);
            if (value == null) continue;
            String text = String.valueOf(value).trim();
            if (!text.isEmpty() && !"null".equalsIgnoreCase(text)) return text;
        }
        return null;
    }

    private String normalizeTargetUrl(String rawUrl) {
        if (rawUrl == null) return null;
        String url = rawUrl.trim();
        if (url.isEmpty()) return null;
        if (url.startsWith("/")) return "https://arrtytrails.site" + url;

        Uri uri = Uri.parse(url);
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.US);
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.US);

        if (("https".equals(scheme) || "http".equals(scheme)) && isAllowedHost(host)) {
            return "http".equals(scheme) ? url.replaceFirst("(?i)^http:", "https:") : url;
        }
        return null;
    }

    private boolean isAllowedHost(String host) {
        if (host == null) return false;
        String h = host.toLowerCase(Locale.US);
        for (String allowed : AppConfig.ALLOWED_HOSTS) {
            if (h.equals(allowed) || h.endsWith("." + allowed)) return true;
        }
        return false;
    }

    private void buildLayout() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(2, 6, 23));

        swipeRefreshLayout = new SwipeRefreshLayout(this);
        swipeRefreshLayout.setBackgroundColor(Color.rgb(2, 6, 23));
        swipeRefreshLayout.setOnRefreshListener(() -> {
            if (webView == null) {
                swipeRefreshLayout.setRefreshing(false);
                return;
            }
            if (!isOnline()) {
                swipeRefreshLayout.setRefreshing(false);
                showError();
                return;
            }
            errorView.setVisibility(View.GONE);
            webView.setVisibility(View.VISIBLE);
            String current = webView.getUrl();
            if (current == null || current.trim().isEmpty()) {
                webView.loadUrl(lastRequestedUrl == null ? AppConfig.HOME_URL : lastRequestedUrl);
            } else {
                webView.reload();
            }
        });
        swipeRefreshLayout.setOnChildScrollUpCallback((parent, child) -> webView != null && webView.getScrollY() > 0);

        webView = new WebView(this);
        webView.setBackgroundColor(Color.rgb(2, 6, 23));
        swipeRefreshLayout.addView(webView, new SwipeRefreshLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));
        root.addView(swipeRefreshLayout, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setProgress(0);
        progressBar.setVisibility(View.GONE);
        FrameLayout.LayoutParams progressParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(3)
        );
        progressParams.gravity = Gravity.TOP;
        root.addView(progressBar, progressParams);

        errorView = new LinearLayout(this);
        errorView.setOrientation(LinearLayout.VERTICAL);
        errorView.setGravity(Gravity.CENTER);
        errorView.setPadding(dp(26), dp(26), dp(26), dp(26));
        errorView.setBackgroundColor(Color.rgb(2, 6, 23));
        errorView.setVisibility(View.GONE);

        TextView title = new TextView(this);
        title.setText("Arrty Trails");
        title.setTextColor(Color.WHITE);
        title.setTextSize(26);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, 1);

        TextView message = new TextView(this);
        message.setText("App connection error. Check your internet connection and tap Retry.");
        message.setTextColor(Color.rgb(203, 213, 225));
        message.setTextSize(15);
        message.setGravity(Gravity.CENTER);
        message.setPadding(0, dp(12), 0, 0);

        TextView retry = new TextView(this);
        retry.setText("Retry");
        retry.setTextColor(Color.WHITE);
        retry.setTextSize(16);
        retry.setGravity(Gravity.CENTER);
        retry.setTypeface(null, 1);
        retry.setPadding(dp(24), dp(12), dp(24), dp(12));
        LinearLayout.LayoutParams retryParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
        );
        retryParams.topMargin = dp(22);
        retry.setBackgroundColor(Color.rgb(200, 155, 60));
        retry.setOnClickListener(v -> loadUrl(lastRequestedUrl == null ? AppConfig.HOME_URL : lastRequestedUrl));

        errorView.addView(title);
        errorView.addView(message);
        errorView.addView(retry, retryParams);
        root.addView(errorView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
        ));

        setContentView(root);
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    private void setupWebView() {
        WebView.setWebContentsDebuggingEnabled(false);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setLoadsImagesAutomatically(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            settings.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        }
        settings.setUserAgentString(settings.getUserAgentString() + " ArrtyTrailsCustomerApp/" + AppConfig.VERSION_NAME);

        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            cookieManager.setAcceptThirdPartyCookies(webView, true);
        }

        webView.addJavascriptInterface(new AppBridge(), "ArrtyAndroid");

        webView.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> handleDownload(url, userAgent, contentDisposition, mimeType));

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progressBar.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
                progressBar.setProgress(newProgress);
                if (newProgress >= 100 && swipeRefreshLayout != null) swipeRefreshLayout.setRefreshing(false);
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (MainActivity.this.filePathCallback != null) {
                    MainActivity.this.filePathCallback.onReceiveValue(null);
                }
                MainActivity.this.filePathCallback = callback;
                Intent fileIntent = buildFilePickerIntent(params);
                Intent chooserIntent = Intent.createChooser(fileIntent, "Select file");
                chooserIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                chooserIntent.addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
                try {
                    startActivityForResult(chooserIntent, FILE_CHOOSER_REQUEST_CODE);
                } catch (ActivityNotFoundException e) {
                    MainActivity.this.filePathCallback = null;
                    callback.onReceiveValue(null);
                    showAppDialog("App Error System", "No file manager was found to select file.");
                }
                return true;
            }

            @Override
            public boolean onJsAlert(WebView view, String url, String message, JsResult result) {
                showJsAlert(message, result);
                return true;
            }

            @Override
            public boolean onJsConfirm(WebView view, String url, String message, JsResult result) {
                showJsConfirm(message, result);
                return true;
            }

            @Override
            public boolean onJsPrompt(WebView view, String url, String message, String defaultValue, JsPromptResult result) {
                showJsPrompt(message, defaultValue, result);
                return true;
            }
        });

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                errorView.setVisibility(View.GONE);
                super.onPageStarted(view, url, favicon);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                super.onPageFinished(view, url);
                if (swipeRefreshLayout != null) swipeRefreshLayout.setRefreshing(false);
                CookieManager.getInstance().flush();
                AppLogger.log(MainActivity.this, "page_visit", url, extractOrderId(url), "");
                logOrderIfReceipt(url);
                injectAppHelpers(view);
            }

            @Override
            public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
                super.onReceivedError(view, errorCode, description, failingUrl);
                if (swipeRefreshLayout != null) swipeRefreshLayout.setRefreshing(false);
                if (failingUrl != null && failingUrl.equals(view.getUrl())) showError();
                AppLogger.log(MainActivity.this, "webview_error", failingUrl, "", String.valueOf(errorCode) + ": " + description);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleUrl(view, url);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleUrl(view, request.getUrl().toString());
            }
        });
    }

    private Intent buildFilePickerIntent(WebChromeClient.FileChooserParams params) {
        String[] acceptTypes = params == null ? null : params.getAcceptTypes();
        String primaryType = pickPrimaryMimeType(acceptTypes);
        boolean allowMultiple = params != null && params.getMode() == WebChromeClient.FileChooserParams.MODE_OPEN_MULTIPLE;

        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType(primaryType);
        intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, allowMultiple);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.addFlags(Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);

        String[] mimeTypes = cleanMimeTypes(acceptTypes);
        if (mimeTypes.length > 0 && "*/*".equals(primaryType)) {
            intent.putExtra(Intent.EXTRA_MIME_TYPES, mimeTypes);
        }
        return intent;
    }

    private String pickPrimaryMimeType(String[] acceptTypes) {
        String[] clean = cleanMimeTypes(acceptTypes);
        if (clean.length == 1) return clean[0];
        for (String type : clean) {
            if (type.equals("image/*") || type.startsWith("image/")) return "image/*";
        }
        return clean.length > 0 ? "*/*" : "image/*";
    }

    private String[] cleanMimeTypes(String[] acceptTypes) {
        ArrayList<String> values = new ArrayList<>();
        if (acceptTypes != null) {
            for (String type : acceptTypes) {
                if (type == null) continue;
                String[] parts = type.split(",");
                for (String part : parts) {
                    String t = part.trim().toLowerCase(Locale.US);
                    if (t.isEmpty()) continue;
                    if (t.startsWith(".")) continue;
                    if (!t.contains("/")) continue;
                    if (!values.contains(t)) values.add(t);
                }
            }
        }
        if (values.isEmpty()) values.add("image/*");
        return values.toArray(new String[0]);
    }

    private boolean handleUrl(WebView view, String url) {
        if (url == null) return false;
        Uri uri = Uri.parse(url);
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.US);
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.US);

        if (scheme.equals("tel") || scheme.equals("mailto") || scheme.equals("whatsapp")) {
            openExternal(url);
            return true;
        }

        if ((scheme.equals("https") || scheme.equals("http")) && isAllowedHost(host)) {
            String safeUrl = scheme.equals("http") ? url.replaceFirst("(?i)^http:", "https:") : url;
            lastRequestedUrl = safeUrl;
            if (scheme.equals("http")) {
                view.loadUrl(safeUrl);
                return true;
            }
            return false;
        }

        openExternal(url);
        return true;
    }

    private void loadUrl(String url) {
        String safeUrl = normalizeTargetUrl(url);
        if (safeUrl == null) safeUrl = AppConfig.HOME_URL;
        lastRequestedUrl = safeUrl;
        if (!isOnline()) {
            if (swipeRefreshLayout != null) swipeRefreshLayout.setRefreshing(false);
            showError();
            return;
        }
        errorView.setVisibility(View.GONE);
        webView.setVisibility(View.VISIBLE);
        webView.loadUrl(safeUrl);
    }

    private void showError() {
        if (swipeRefreshLayout != null) swipeRefreshLayout.setRefreshing(false);
        webView.setVisibility(View.GONE);
        errorView.setVisibility(View.VISIBLE);
        progressBar.setVisibility(View.GONE);
    }

    private boolean isOnline() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            NetworkInfo info = cm == null ? null : cm.getActiveNetworkInfo();
            return info != null && info.isConnected();
        } catch (Exception ignored) {
            return true;
        }
    }

    private void openExternal(String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            startActivity(intent);
        } catch (ActivityNotFoundException ignored) {}
    }

    private void showJsAlert(String message, JsResult result) {
        try {
            new AlertDialog.Builder(this)
                    .setTitle(dialogTitleForMessage(message))
                    .setMessage(cleanDialogMessage(message))
                    .setPositiveButton("OK", (dialog, which) -> result.confirm())
                    .setOnCancelListener(dialog -> result.cancel())
                    .show();
        } catch (Exception e) {
            result.confirm();
        }
    }

    private void showJsConfirm(String message, JsResult result) {
        try {
            new AlertDialog.Builder(this)
                    .setTitle(dialogTitleForMessage(message))
                    .setMessage(cleanDialogMessage(message))
                    .setPositiveButton("OK", (dialog, which) -> result.confirm())
                    .setNegativeButton("Cancel", (dialog, which) -> result.cancel())
                    .setOnCancelListener(dialog -> result.cancel())
                    .show();
        } catch (Exception e) {
            result.cancel();
        }
    }

    private void showJsPrompt(String message, String defaultValue, JsPromptResult result) {
        EditText input = new EditText(this);
        input.setSingleLine(false);
        input.setText(defaultValue == null ? "" : defaultValue);
        try {
            new AlertDialog.Builder(this)
                    .setTitle(dialogTitleForMessage(message))
                    .setMessage(cleanDialogMessage(message))
                    .setView(input)
                    .setPositiveButton("OK", (dialog, which) -> result.confirm(input.getText().toString()))
                    .setNegativeButton("Cancel", (dialog, which) -> result.cancel())
                    .setOnCancelListener(dialog -> result.cancel())
                    .show();
        } catch (Exception e) {
            result.cancel();
        }
    }

    private void showAppDialog(String title, String message) {
        try {
            new AlertDialog.Builder(this)
                    .setTitle(title == null || title.trim().isEmpty() ? AppConfig.APP_NAME : title)
                    .setMessage(message == null ? "" : message)
                    .setPositiveButton("OK", null)
                    .show();
        } catch (Exception ignored) {}
    }

    private String dialogTitleForMessage(String message) {
        return isErrorLike(message) ? "App Error System" : AppConfig.APP_NAME;
    }

    private String cleanDialogMessage(String message) {
        String text = message == null ? "" : message.trim();
        if (text.isEmpty()) return "App message";
        return text;
    }

    private boolean isErrorLike(String message) {
        if (message == null) return false;
        String m = message.toLowerCase(Locale.US);
        return m.contains("error") || m.contains("eror") || m.contains("failed") || m.contains("failure") ||
                m.contains("problem") || m.contains("invalid") || m.contains("warning") || m.contains("denied") ||
                m.matches(".*\\b[45][0-9]{2}\\b.*") || m.contains("334");
    }

    private void handleDownload(String url, String userAgent, String contentDisposition, String mimeType) {
        if (url == null || url.trim().isEmpty()) return;
        if (url.startsWith("blob:")) {
            showAppDialog("App Error System", "This file type cannot be downloaded directly. Please use Print Receipt and choose Save as PDF.");
            return;
        }
        try {
            String fileName = URLUtil.guessFileName(url, contentDisposition, mimeType);
            if (mimeType == null || mimeType.trim().isEmpty()) {
                String ext = MimeTypeMap.getFileExtensionFromUrl(url);
                mimeType = ext == null ? "application/octet-stream" : MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
                if (mimeType == null) mimeType = "application/octet-stream";
            }
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
            request.setMimeType(mimeType);
            String cookies = CookieManager.getInstance().getCookie(url);
            if (cookies != null) request.addRequestHeader("cookie", cookies);
            request.addRequestHeader("User-Agent", userAgent == null ? "ArrtyTrailsCustomerApp/" + AppConfig.VERSION_NAME : userAgent);
            request.setTitle(fileName);
            request.setDescription("Downloading from Arrty Trails");
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            try {
                request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);
            } catch (Exception ignored) {}
            DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            if (dm != null) {
                dm.enqueue(request);
                Toast.makeText(this, "Download started", Toast.LENGTH_SHORT).show();
                AppLogger.log(this, "file_download_started", url, extractOrderId(url), fileName);
            }
        } catch (Exception e) {
            showAppDialog("App Error System", "Download could not start. Please try again or use Print Receipt and Save as PDF.");
            AppLogger.log(this, "download_error", url, extractOrderId(url), e.getMessage());
        }
    }

    private void printCurrentPage() {
        runOnUiThread(() -> {
            try {
                if (webView == null) return;
                PrintManager printManager = (PrintManager) getSystemService(Context.PRINT_SERVICE);
                if (printManager == null) {
                    showAppDialog("App Error System", "Print service is not available on this device.");
                    return;
                }
                String jobName = "Arrty Trails Receipt";
                PrintDocumentAdapter adapter;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    adapter = webView.createPrintDocumentAdapter(jobName);
                } else {
                    adapter = webView.createPrintDocumentAdapter();
                }
                printManager.print(jobName, adapter, new PrintAttributes.Builder().build());
                AppLogger.log(this, "receipt_printed", webView.getUrl(), extractOrderId(webView.getUrl()), "android_print_dialog");
            } catch (Exception e) {
                showAppDialog("App Error System", "Receipt print could not open on this device.");
                AppLogger.log(this, "print_error", webView == null ? "" : webView.getUrl(), "", e.getMessage());
            }
        });
    }

    private void saveReceiptHtml(String html, String orderId) {
        runOnUiThread(() -> {
            String safeOrderId = orderId == null || orderId.trim().isEmpty() ? extractOrderId(webView == null ? "" : webView.getUrl()) : orderId.trim();
            if (safeOrderId.isEmpty()) safeOrderId = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date());
            String fileName = "ArrtyTrails_Receipt_" + safeOrderId.replaceAll("[^A-Za-z0-9_-]", "") + ".html";
            String document = buildReceiptDocument(html);
            try {
                Uri savedUri = writeToDownloads(fileName, "text/html", document.getBytes(StandardCharsets.UTF_8));
                Toast.makeText(this, "Receipt saved to Downloads", Toast.LENGTH_LONG).show();
                AppLogger.log(this, "receipt_downloaded", webView == null ? "" : webView.getUrl(), safeOrderId, savedUri == null ? fileName : savedUri.toString());
            } catch (Exception e) {
                showAppDialog("App Error System", "Receipt download failed. Please use Print Receipt and choose Save as PDF.");
                AppLogger.log(this, "receipt_download_error", webView == null ? "" : webView.getUrl(), safeOrderId, e.getMessage());
            }
        });
    }

    private String buildReceiptDocument(String bodyHtml) {
        String body = bodyHtml == null || bodyHtml.trim().isEmpty() ? "<h1>Arrty Trails Receipt</h1>" : bodyHtml;
        return "<!doctype html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>" +
                "<title>Arrty Trails Receipt</title><style>body{font-family:Arial,sans-serif;background:#f8fafc;color:#111827;padding:24px}.receipt,#receipt-content{max-width:760px;margin:0 auto;background:#fff;border:1px solid #e5e7eb;border-radius:18px;padding:24px;box-shadow:0 8px 30px rgba(15,23,42,.12)}img{max-width:140px;height:auto}.receipt-item{display:flex;justify-content:space-between;gap:12px;border-bottom:1px dashed #d1d5db;padding:8px 0}h1,h2,h3{color:#111827}@media print{body{background:#fff}.receipt,#receipt-content{box-shadow:none;border:0}}</style></head><body>" +
                body + "</body></html>";
    }

    private Uri writeToDownloads(String fileName, String mimeType, byte[] bytes) throws Exception {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentResolver resolver = getContentResolver();
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
            values.put(MediaStore.MediaColumns.MIME_TYPE, mimeType);
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new IllegalStateException("Unable to create Downloads file");
            try (OutputStream os = resolver.openOutputStream(uri)) {
                if (os == null) throw new IllegalStateException("Unable to write Downloads file");
                os.write(bytes);
            }
            values.clear();
            values.put(MediaStore.MediaColumns.IS_PENDING, 0);
            resolver.update(uri, values, null, null);
            return uri;
        } else {
            File dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
            if (dir == null) dir = getFilesDir();
            if (!dir.exists()) dir.mkdirs();
            File out = new File(dir, fileName);
            try (FileOutputStream fos = new FileOutputStream(out)) {
                fos.write(bytes);
            }
            return Uri.fromFile(out);
        }
    }

    private void injectAppHelpers(WebView view) {
        String js = "(function(){try{" +
                "window.ArrtyTrailsApp={name:'Arrty Trails',version:'" + AppConfig.VERSION_NAME + "',deviceId:'" + AppLogger.getDeviceId(this) + "',log:function(e,x){try{ArrtyAndroid.logEvent(String(e||''),location.href,'',String(x||''));}catch(_){}}};" +
                "document.cookie='arrty_customer_app=1; path=/; max-age=31536000; SameSite=Lax';" +
                "try{localStorage.setItem('arrtyCustomerApp','1');localStorage.setItem('arrtyCustomerAppVersion','" + AppConfig.VERSION_NAME + "');}catch(_){ }" +
                "if(!window.__arrtyNativePrintHook){window.__arrtyNativePrintHook=1;var oldPrint=window.print;window.print=function(){try{ArrtyAndroid.printPage();}catch(e){try{oldPrint.call(window);}catch(_){}}};}" +
                "function orderId(){var p=new URLSearchParams(location.search);return p.get('orderId')||p.get('order_id')||((document.querySelector('#receipt-order-id')||{}).textContent||'').trim();}" +
                "function receiptHtml(){var el=document.querySelector('#receipt-content')||document.querySelector('.receipt')||document.body;return el.outerHTML;}" +
                "function addBtn(){var print=document.querySelector('#receipt-print');var has=document.querySelector('#arrty-app-download-receipt');var isReceipt=/receipt\\.php/i.test(location.pathname)||document.querySelector('#receipt-content')||document.querySelector('.receipt');if(!isReceipt||has)return;var wrap=print?print.parentElement:(document.querySelector('.receipt')?document.querySelector('.receipt').parentElement:document.body);var b=document.createElement('button');b.id='arrty-app-download-receipt';b.type='button';b.textContent='Download Receipt';b.className='btn btn-primary';b.style.margin='8px';b.onclick=function(ev){ev.preventDefault();ArrtyAndroid.downloadReceiptHtml(receiptHtml(),orderId());};wrap.appendChild(b);}" +
                "document.addEventListener('click',function(ev){var t=ev.target&&ev.target.closest?ev.target.closest('button,a'):null;if(!t)return;var text=(t.textContent||'').toLowerCase();if(t.id==='receipt-print'||text.indexOf('print receipt')>-1){ev.preventDefault();ArrtyAndroid.printPage();}if(text.indexOf('download receipt')>-1){try{ArrtyAndroid.downloadReceiptHtml(receiptHtml(),orderId());}catch(_){}}},true);" +
                "document.addEventListener('submit',function(ev){var f=ev.target;if(f&&((f.id||'').toLowerCase().indexOf('order')>-1||location.pathname.indexOf('checkout')>-1)){try{ArrtyAndroid.logEvent('order_submit_attempt',location.href,'','form_submit');}catch(_){}}},true);" +
                "setTimeout(addBtn,700);setTimeout(addBtn,2200);" +
                "}catch(e){}})();";
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT) {
            view.evaluateJavascript(js, null);
        } else {
            view.loadUrl("javascript:" + js);
        }
    }

    private void logOrderIfReceipt(String url) {
        if (url == null) return;
        String orderId = extractOrderId(url);
        if (orderId.isEmpty()) return;
        String lower = url.toLowerCase(Locale.US);
        if (!lower.contains("receipt.php") && !lower.contains("orderid=")) return;
        String key = "order_logged_" + orderId;
        if (!getPreferences(MODE_PRIVATE).getBoolean(key, false)) {
            getPreferences(MODE_PRIVATE).edit().putBoolean(key, true).apply();
            AppLogger.log(this, "order_placed", url, orderId, "receipt_page_detected");
        }
    }

    private String extractOrderId(String url) {
        if (url == null || url.trim().isEmpty()) return "";
        try {
            Uri uri = Uri.parse(url);
            String orderId = uri.getQueryParameter("orderId");
            if (orderId == null) orderId = uri.getQueryParameter("order_id");
            if (orderId == null) orderId = uri.getQueryParameter("id");
            return orderId == null ? "" : orderId.trim();
        } catch (Exception ignored) {
            return "";
        }
    }

    public class AppBridge {
        @JavascriptInterface
        public void printPage() {
            printCurrentPage();
        }

        @JavascriptInterface
        public void downloadReceiptHtml(String html, String orderId) {
            saveReceiptHtml(html, orderId);
        }

        @JavascriptInterface
        public void logEvent(String event, String pageUrl, String orderId, String extra) {
            AppLogger.log(MainActivity.this, event, pageUrl, orderId, extra);
        }

        @JavascriptInterface
        public String getDeviceId() {
            return AppLogger.getDeviceId(MainActivity.this);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == FILE_CHOOSER_REQUEST_CODE) {
            ValueCallback<Uri[]> callback = filePathCallback;
            filePathCallback = null;
            if (callback == null) return;
            Uri[] results = null;
            if (resultCode == RESULT_OK) {
                results = extractSelectedUris(data);
                if ((results == null || results.length == 0) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                    results = WebChromeClient.FileChooserParams.parseResult(resultCode, data);
                }
            }
            callback.onReceiveValue(results);
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    private Uri[] extractSelectedUris(Intent data) {
        if (data == null) return null;
        ArrayList<Uri> uris = new ArrayList<>();
        ClipData clipData = data.getClipData();
        if (clipData != null) {
            for (int i = 0; i < clipData.getItemCount(); i++) {
                Uri uri = clipData.getItemAt(i).getUri();
                if (uri != null && !uris.contains(uri)) {
                    keepReadPermission(data, uri);
                    uris.add(uri);
                }
            }
        }
        Uri singleUri = data.getData();
        if (singleUri != null && !uris.contains(singleUri)) {
            keepReadPermission(data, singleUri);
            uris.add(singleUri);
        }
        if (uris.isEmpty()) return null;
        return uris.toArray(new Uri[0]);
    }

    private void keepReadPermission(Intent data, Uri uri) {
        try {
            int flags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT && (flags & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0) {
                getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
            }
        } catch (Exception ignored) {}
    }

    @Override
    protected void onPause() {
        super.onPause();
        CookieManager.getInstance().flush();
    }

    @Override
    protected void onStop() {
        CookieManager.getInstance().flush();
        super.onStop();
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 7001);
        }
    }

    private void registerFcmToken() {
        try {
            FirebaseMessaging.getInstance().getToken().addOnSuccessListener(token -> CustomerTokenUploader.upload(getApplicationContext(), token));
        } catch (Exception ignored) {
            // Firebase can fail if config is not ready yet; app browsing must still work.
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}

package com.buildx.webapp.shell;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.util.Base64;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.webkit.ConsoleMessage;
import android.webkit.DownloadListener;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public class MainActivity extends Activity {

    private static final String VIRTUAL_HOST = "app.buildx.local";
    private static final String VIRTUAL_ORIGIN = "https://" + VIRTUAL_HOST + "/";
    private static final int REQ_CODE_FILE_CHOOSER = 1001;
    private static final int REQ_CODE_PERMISSIONS = 1002;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private WebView webView;
    private ProgressBar progressBar;
    private FrameLayout splashOverlay;
    private FrameLayout errorOverlay;
    private TextView errorDetailText;
    private ValueCallback<Uri[]> filePathCallback;

    private String appName = "Buildx App";
    private String startUrl = VIRTUAL_ORIGIN + "index.html";
    private int themeColor = Color.parseColor("#2563EB");
    private boolean statusBarLightText = true;
    private String orientation = "portrait";
    private boolean fullscreen = false;
    private boolean showToolbar = false;
    private boolean showProgressBar = false;
    private boolean splashEnabled = true;
    private String splashSubtitle = "Powered by Buildx";
    private int splashDurationMs = 750;
    private boolean jsEnabled = true;
    private boolean domStorageEnabled = true;
    private boolean zoomControls = false;
    private boolean desktopMode = false;
    private String cacheMode = "default";
    private boolean keepScreenOn = false;
    private boolean confirmExit = true;
    private boolean openExternalInBrowser = true;
    private String customUserAgent = "";
    private boolean fileUploadsEnabled = true;

    private long lastBackPressMs = 0L;
    private byte[] vaultKeyBytes = null;
    private boolean hasLocalAssetIndex = false;
    private final List<String> localAssetFiles = new ArrayList<>();

    private int nextPermReqId = 1;
    private final Map<Integer, PendingPermissionAction> pendingPermissions = new HashMap<>();

    private SpeechRecognizer speechRecognizer;
    private String activeSpeechId = "";
    private String activeSpeechLang = "en-US";
    private boolean activeSpeechContinuous = false;
    private boolean activeSpeechInterim = false;
    private boolean speechManualStop = false;
    private boolean speechListening = false;

    private static class PendingPermissionAction {
        final String[] permissions;
        final Runnable onResult;

        PendingPermissionAction(String[] permissions, Runnable onResult) {
            this.permissions = permissions;
            this.onResult = onResult;
        }
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WebView.setWebContentsDebuggingEnabled(false);

        loadConfig();
        applyWindowAndOrientation();

        hasLocalAssetIndex = assetExists("web2apk/index.html.bxe") || assetExists("web2apk/index.html");
        scanLocalAssetDirectory("web2apk");
        if (hasLocalAssetIndex) {
            startUrl = VIRTUAL_ORIGIN + "index.html";
        }

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.WHITE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT_WATCH) {
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                if (fullscreen) {
                    v.setPadding(0, 0, 0, 0);
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    android.graphics.Insets sys = insets.getInsets(WindowInsets.Type.systemBars());
                    v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
                } else {
                    v.setPadding(
                            insets.getSystemWindowInsetLeft(),
                            insets.getSystemWindowInsetTop(),
                            insets.getSystemWindowInsetRight(),
                            insets.getSystemWindowInsetBottom()
                    );
                }
                return insets;
            });
        }

        LinearLayout container = new LinearLayout(this);
        container.setOrientation(LinearLayout.VERTICAL);
        root.addView(container, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (showToolbar) {
            container.addView(buildToolbar(), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(52)));
        }

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setVisibility(View.GONE);
        container.addView(progressBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));

        webView = new WebView(this);
        webView.setBackgroundColor(Color.WHITE);
        webView.setOverScrollMode(View.OVER_SCROLL_NEVER);
        configureWebView(webView);
        container.addView(webView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        errorOverlay = buildErrorOverlay();
        errorOverlay.setVisibility(View.GONE);
        root.addView(errorOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        if (splashEnabled) {
            splashOverlay = buildSplashOverlay();
            root.addView(splashOverlay, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            mainHandler.postDelayed(this::hideSplashOverlay, splashDurationMs);
        }

        setContentView(root);
        requestDeclaredStartupPermissions();
        loadStartAppContent();
    }

    private void loadConfig() {
        try (InputStream is = getAssets().open("web_app_config.json")) {
            byte[] data = readAll(is);
            JSONObject obj = new JSONObject(new String(data, StandardCharsets.UTF_8));
            appName = obj.optString("appName", appName);
            startUrl = obj.optString("url", startUrl);
            String colorStr = obj.optString("themeColor", "#2563EB");
            try {
                themeColor = Color.parseColor(colorStr);
            } catch (Exception ignored) {
            }
            String statusStyle = obj.optString("statusBarStyle", "dark");
            statusBarLightText = !"light".equalsIgnoreCase(statusStyle);
            orientation = obj.optString("orientation", orientation);
            fullscreen = obj.optBoolean("fullscreen", fullscreen);
            showToolbar = obj.optBoolean("showToolbar", showToolbar);
            showProgressBar = obj.optBoolean("showProgressBar", showProgressBar);
            splashEnabled = obj.optBoolean("splashEnabled", splashEnabled);
            splashSubtitle = obj.optString("splashSubtitle", splashSubtitle);
            splashDurationMs = Math.max(400, Math.min(3500, obj.optInt("splashDurationMs", splashDurationMs)));
            jsEnabled = obj.optBoolean("jsEnabled", true);
            domStorageEnabled = obj.optBoolean("domStorageEnabled", true);
            zoomControls = obj.optBoolean("zoomControls", false);
            desktopMode = obj.optBoolean("desktopMode", false);
            cacheMode = obj.optString("cacheMode", "default");
            keepScreenOn = obj.optBoolean("keepScreenOn", false);
            confirmExit = obj.optBoolean("confirmExit", true);
            openExternalInBrowser = obj.optBoolean("openExternalInBrowser", true);
            customUserAgent = obj.optString("customUserAgent", "");
            fileUploadsEnabled = obj.optBoolean("fileUploadsEnabled", true);
        } catch (Exception ignored) {
        }
    }

    private void applyWindowAndOrientation() {
        if ("portrait".equalsIgnoreCase(orientation)) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT);
        } else if ("landscape".equalsIgnoreCase(orientation)) {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE);
        } else {
            setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED);
        }

        Window w = getWindow();
        if (keepScreenOn) {
            w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        if (fullscreen) {
            w.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            w.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.setStatusBarColor(themeColor);
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !statusBarLightText) {
            View decor = w.getDecorView();
            decor.setSystemUiVisibility(decor.getSystemUiVisibility() | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }
    }

    private View buildToolbar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(themeColor);
        bar.setPadding(dp(16), 0, dp(16), 0);

        TextView title = new TextView(this);
        title.setText(appName);
        title.setTextColor(Color.WHITE);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        bar.addView(title);
        return bar;
    }

    private FrameLayout buildSplashOverlay() {
        FrameLayout overlay = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{themeColor, darkenColor(themeColor, 0.72f)}
        );
        overlay.setBackground(bg);

        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        overlay.addView(center, lp);

        try (InputStream is = getAssets().open("splash_icon.png")) {
            Bitmap bmp = BitmapFactory.decodeStream(is);
            if (bmp != null) {
                ImageView iv = new ImageView(this);
                iv.setImageBitmap(bmp);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(84), dp(84));
                ilp.bottomMargin = dp(16);
                center.addView(iv, ilp);
            }
        } catch (Exception ignored) {
        }

        TextView nameTv = new TextView(this);
        nameTv.setText(appName);
        nameTv.setTextColor(Color.WHITE);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        nameTv.setTypeface(Typeface.DEFAULT_BOLD);
        nameTv.setGravity(Gravity.CENTER);
        center.addView(nameTv);

        if (splashSubtitle != null && !splashSubtitle.trim().isEmpty()) {
            TextView subTv = new TextView(this);
            subTv.setText(splashSubtitle);
            subTv.setTextColor(Color.argb(215, 255, 255, 255));
            subTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            subTv.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.topMargin = dp(6);
            center.addView(subTv, slp);
        }

        return overlay;
    }

    private void hideSplashOverlay() {
        if (splashOverlay != null && splashOverlay.getVisibility() == View.VISIBLE) {
            splashOverlay.animate().alpha(0f).setDuration(220)
                    .withEndAction(() -> splashOverlay.setVisibility(View.GONE))
                    .start();
        }
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    private void configureWebView(WebView view) {
        WebSettings s = view.getSettings();
        s.setJavaScriptEnabled(jsEnabled);
        s.setDomStorageEnabled(domStorageEnabled);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);
        s.setSaveFormData(false);
        s.setJavaScriptCanOpenWindowsAutomatically(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        }
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setBuiltInZoomControls(zoomControls);
        s.setDisplayZoomControls(false);

        if ("no_cache".equalsIgnoreCase(cacheMode)) {
            s.setCacheMode(WebSettings.LOAD_NO_CACHE);
        } else if ("offline_first".equalsIgnoreCase(cacheMode)) {
            s.setCacheMode(WebSettings.LOAD_CACHE_ELSE_NETWORK);
        } else {
            s.setCacheMode(WebSettings.LOAD_DEFAULT);
        }

        if (customUserAgent != null && !customUserAgent.trim().isEmpty()) {
            s.setUserAgentString(customUserAgent.trim());
        } else if (desktopMode) {
            s.setUserAgentString("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36");
        }

        view.addJavascriptInterface(new BuildxNativeBridge(), "__BuildxNative");

        view.setDownloadListener((url, userAgent, contentDisposition, mimetype, contentLength) -> {
            handleDownload(url, contentDisposition, mimetype);
        });

        view.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView v, int newProgress) {
                if (showProgressBar && progressBar != null) {
                    progressBar.setVisibility(in100(newProgress) ? View.VISIBLE : View.GONE);
                    progressBar.setProgress(newProgress);
                }
                if (newProgress >= 90) {
                    hideSplashOverlay();
                }
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                mainHandler.post(() -> handleWebPermissionRequest(request));
            }

            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback callback) {
                ensurePermissions(
                        new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION},
                        () -> {
                            boolean granted = hasAnyPermission(
                                    Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION
                            );
                            callback.invoke(origin, granted, false);
                        }
                );
            }

            @Override
            public boolean onShowFileChooser(
                    WebView webView,
                    ValueCallback<Uri[]> filePathCallback,
                    FileChooserParams fileChooserParams
            ) {
                if (!fileUploadsEnabled) {
                    return false;
                }
                if (MainActivity.this.filePathCallback != null) {
                    MainActivity.this.filePathCallback.onReceiveValue(null);
                }
                MainActivity.this.filePathCallback = filePathCallback;
                try {
                    Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    String[] accepts = fileChooserParams != null ? fileChooserParams.getAcceptTypes() : null;
                    String mime = "*/*";
                    if (accepts != null && accepts.length > 0 && accepts[0] != null && !accepts[0].trim().isEmpty()) {
                        mime = accepts[0].trim();
                    }
                    intent.setType(mime);
                    startActivityForResult(Intent.createChooser(intent, "Choose file"), REQ_CODE_FILE_CHOOSER);
                } catch (Exception e) {
                    MainActivity.this.filePathCallback = null;
                    return false;
                }
                return true;
            }

            @Override
            public boolean onConsoleMessage(ConsoleMessage consoleMessage) {
                return true;
            }
        });

        view.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                Uri uri = request != null ? request.getUrl() : null;
                if (uri != null && "https".equalsIgnoreCase(uri.getScheme()) && VIRTUAL_HOST.equalsIgnoreCase(uri.getHost())) {
                    return serveLocalAppAsset(uri.getPath());
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request != null ? request.getUrl() : null;
                if (uri == null) return true;
                String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase(Locale.US) : "";
                String host = uri.getHost() != null ? uri.getHost().toLowerCase(Locale.US) : "";

                if ("https".equals(scheme) && VIRTUAL_HOST.equals(host)) {
                    return false;
                }
                if ("file".equals(scheme) || "content".equals(scheme) || "view-source".equals(scheme)) {
                    return true;
                }
                if ("http".equals(scheme) || "https".equals(scheme)) {
                    if (!hasLocalAssetIndex) {
                        return false;
                    }
                    if (openExternalInBrowser) {
                        openExternalUri(uri);
                        return true;
                    }
                    return false;
                }
                openExternalUri(uri);
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                hideSplashOverlay();
                if (errorOverlay != null) {
                    errorOverlay.setVisibility(View.GONE);
                }
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, android.webkit.WebResourceError error) {
                if (request != null && request.isForMainFrame()) {
                    String msg = (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && error != null && error.getDescription() != null)
                            ? error.getDescription().toString()
                            : "Unable to start app view.";
                    showErrorCard(msg);
                }
            }

            @Override
            public boolean onRenderProcessGone(WebView view, android.webkit.RenderProcessGoneDetail detail) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    showErrorCard("App display process restarted. Tap Retry to reload.");
                    return true;
                }
                return super.onRenderProcessGone(view, detail);
            }
        });
    }

    private void loadStartAppContent() {
        if (errorOverlay != null) errorOverlay.setVisibility(View.GONE);
        if (hasLocalAssetIndex) {
            byte[] bytes = loadAssetOrEncrypted("web2apk/index.html");
            if (bytes != null && bytes.length > 0) {
                String raw = new String(bytes, StandardCharsets.UTF_8);
                String prepared = prepareLocalDocument(raw);
                webView.loadDataWithBaseURL(VIRTUAL_ORIGIN, prepared, "text/html", "UTF-8", VIRTUAL_ORIGIN + "index.html");
                return;
            }
        }
        webView.loadUrl(startUrl);
    }

    private void scanLocalAssetDirectory(String dir) {
        try {
            String[] list = getAssets().list(dir);
            if (list == null) return;
            for (String item : list) {
                String full = dir + "/" + item;
                String[] children = getAssets().list(full);
                if (children != null && children.length > 0) {
                    scanLocalAssetDirectory(full);
                } else {
                    String rel = full.startsWith("web2apk/") ? full.substring("web2apk/".length()) : full;
                    if (rel.endsWith(".bxe")) rel = rel.substring(0, rel.length() - 4);
                    if (!localAssetFiles.contains(rel)) {
                        localAssetFiles.add(rel);
                    }
                }
            }
        } catch (Exception ignored) {
        }
    }

    private String prepareLocalDocument(String rawHtml) {
        String doc = rawHtml == null ? "" : rawHtml;
        String lower = doc.toLowerCase(Locale.US);
        StringBuilder headExtras = new StringBuilder();
        StringBuilder bodyExtras = new StringBuilder();

        for (String rel : localAssetFiles) {
            String relLower = rel.toLowerCase(Locale.US);
            if (relLower.equals("index.html") || relLower.equals("index.htm")) continue;
            String fileNameOnly = relLower.contains("/") ? relLower.substring(relLower.lastIndexOf('/') + 1) : relLower;
            boolean alreadyReferenced = lower.contains(relLower) || lower.contains(fileNameOnly);
            if (alreadyReferenced) continue;
            if (relLower.endsWith(".css")) {
                headExtras.append("<link rel=\"stylesheet\" href=\"").append(VIRTUAL_ORIGIN).append(rel).append("\">\n");
            } else if (relLower.endsWith(".js") || relLower.endsWith(".mjs")) {
                bodyExtras.append("<script src=\"").append(VIRTUAL_ORIGIN).append(rel).append("\"></script>\n");
            }
        }

        if (headExtras.length() > 0) {
            int headClose = lower.indexOf("</head>");
            if (headClose >= 0) {
                doc = doc.substring(0, headClose) + headExtras + doc.substring(headClose);
            } else {
                doc = headExtras + doc;
            }
            lower = doc.toLowerCase(Locale.US);
        }
        if (bodyExtras.length() > 0) {
            int bodyClose = lower.lastIndexOf("</body>");
            if (bodyClose >= 0) {
                doc = doc.substring(0, bodyClose) + bodyExtras + doc.substring(bodyClose);
            } else {
                doc = doc + "\n" + bodyExtras;
            }
        }
        return injectBridgeIntoHtml(doc);
    }

    private FrameLayout buildErrorOverlay() {
        FrameLayout overlay = new FrameLayout(this);
        overlay.setBackgroundColor(Color.parseColor("#F8FAFC"));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(24), dp(24), dp(24), dp(24));

        TextView title = new TextView(this);
        title.setText(appName);
        title.setTextColor(Color.parseColor("#0F172A"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        card.addView(title);

        errorDetailText = new TextView(this);
        errorDetailText.setText("Could not load this screen.");
        errorDetailText.setTextColor(Color.parseColor("#475569"));
        errorDetailText.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        errorDetailText.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dlp.topMargin = dp(8);
        dlp.bottomMargin = dp(18);
        card.addView(errorDetailText, dlp);

        TextView retryBtn = new TextView(this);
        retryBtn.setText("Retry");
        retryBtn.setTextColor(Color.WHITE);
        retryBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        retryBtn.setTypeface(Typeface.DEFAULT_BOLD);
        retryBtn.setPadding(dp(28), dp(12), dp(28), dp(12));
        GradientDrawable btnBg = new GradientDrawable();
        btnBg.setColor(themeColor);
        btnBg.setCornerRadius(dp(50));
        retryBtn.setBackground(btnBg);
        retryBtn.setOnClickListener(v -> loadStartAppContent());
        card.addView(retryBtn);

        overlay.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        return overlay;
    }

    private void showErrorCard(String detail) {
        mainHandler.post(() -> {
            hideSplashOverlay();
            if (errorDetailText != null && detail != null && !detail.trim().isEmpty()) {
                errorDetailText.setText(detail);
            }
            if (errorOverlay != null) {
                errorOverlay.setVisibility(View.VISIBLE);
            }
        });
    }

    private boolean in100(int p) {
        return p > 0 && p < 100;
    }

    private void openExternalUri(Uri uri) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, uri);
            startActivity(i);
        } catch (Exception ignored) {
        }
    }

    private void handleWebPermissionRequest(PermissionRequest request) {
        if (request == null) return;
        String[] resources = request.getResources();
        if (resources == null || resources.length == 0) {
            request.deny();
            return;
        }
        List<String> needed = new ArrayList<>();
        for (String r : resources) {
            if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)) {
                needed.add(Manifest.permission.CAMERA);
            } else if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) {
                needed.add(Manifest.permission.RECORD_AUDIO);
            }
        }
        if (needed.isEmpty()) {
            request.grant(resources);
            return;
        }
        ensurePermissions(needed.toArray(new String[0]), () -> {
            List<String> grantedResources = new ArrayList<>();
            for (String r : resources) {
                if (PermissionRequest.RESOURCE_VIDEO_CAPTURE.equals(r)) {
                    if (hasPermission(Manifest.permission.CAMERA)) {
                        grantedResources.add(r);
                    }
                } else if (PermissionRequest.RESOURCE_AUDIO_CAPTURE.equals(r)) {
                    if (hasPermission(Manifest.permission.RECORD_AUDIO)) {
                        grantedResources.add(r);
                    }
                } else {
                    grantedResources.add(r);
                }
            }
            if (!grantedResources.isEmpty()) {
                request.grant(grantedResources.toArray(new String[0]));
            } else {
                request.deny();
            }
        });
    }

    private WebResourceResponse serveLocalAppAsset(String rawPath) {
        String rel = sanitizeRelPath(rawPath);
        if (rel.isEmpty()) rel = "index.html";

        byte[] bytes = loadAssetOrEncrypted("web2apk/" + rel);
        if (bytes == null && !rel.contains(".")) {
            bytes = loadAssetOrEncrypted("web2apk/" + rel + "/index.html");
            if (bytes != null) rel = rel + "/index.html";
        }
        if (bytes == null) {
            return new WebResourceResponse(
                    "text/plain",
                    "UTF-8",
                    404,
                    "Not Found",
                    null,
                    new ByteArrayInputStream("Not found".getBytes(StandardCharsets.UTF_8))
            );
        }

        String mime = guessMimeType(rel);
        if ("text/html".equals(mime)) {
            String html = new String(bytes, StandardCharsets.UTF_8);
            String injected = injectBridgeIntoHtml(html);
            bytes = injected.getBytes(StandardCharsets.UTF_8);
        }

        Map<String, String> headers = new HashMap<>();
        headers.put("Cache-Control", "no-store");
        headers.put("X-Content-Type-Options", "nosniff");
        return new WebResourceResponse(
                mime,
                isTextMime(mime) ? "UTF-8" : null,
                200,
                "OK",
                headers,
                new ByteArrayInputStream(bytes)
        );
    }

    private byte[] loadAssetOrEncrypted(String assetRel) {
        byte[] enc = readAssetBytesOrNull(assetRel + ".bxe");
        if (enc != null) {
            byte[] dec = decryptVaultBytes(enc);
            if (dec != null) return dec;
        }
        return readAssetBytesOrNull(assetRel);
    }

    private byte[] readAssetBytesOrNull(String path) {
        try (InputStream is = getAssets().open(path)) {
            return readAll(is);
        } catch (Exception e) {
            return null;
        }
    }

    private boolean assetExists(String path) {
        try (InputStream is = getAssets().open(path)) {
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private byte[] decryptVaultBytes(byte[] blob) {
        try {
            // Format: "BXE1" (4 bytes) + 12-byte IV + AES-GCM ciphertext+tag
            if (blob == null || blob.length < 20) return null;
            if (blob[0] != 'B' || blob[1] != 'X' || blob[2] != 'E' || blob[3] != '1') return null;
            if (vaultKeyBytes == null) {
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                byte[] full = md.digest(("buildx-vault-v1:" + getPackageName()).getBytes(StandardCharsets.UTF_8));
                vaultKeyBytes = Arrays.copyOf(full, 16);
            }
            byte[] iv = Arrays.copyOfRange(blob, 4, 16);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(vaultKeyBytes, "AES"), new GCMParameterSpec(128, iv));
            return cipher.doFinal(blob, 16, blob.length - 16);
        } catch (Exception e) {
            return null;
        }
    }

    private String sanitizeRelPath(String rawPath) {
        if (rawPath == null) return "index.html";
        String norm = rawPath.replace('\\', '/').trim();
        int q = norm.indexOf('?');
        if (q >= 0) norm = norm.substring(0, q);
        while (norm.startsWith("/")) norm = norm.substring(1);
        if (norm.isEmpty()) return "index.html";
        String[] parts = norm.split("/");
        List<String> clean = new ArrayList<>();
        for (String p : parts) {
            if (p.isEmpty() || ".".equals(p)) continue;
            if ("..".equals(p)) return "index.html";
            clean.add(p);
        }
        if (clean.isEmpty()) return "index.html";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < clean.size(); i++) {
            if (i > 0) sb.append('/');
            sb.append(clean.get(i));
        }
        return sb.toString();
    }

    private String guessMimeType(String path) {
        String lower = path.toLowerCase(Locale.US);
        if (lower.endsWith(".html") || lower.endsWith(".htm")) return "text/html";
        if (lower.endsWith(".js") || lower.endsWith(".mjs")) return "application/javascript";
        if (lower.endsWith(".css")) return "text/css";
        if (lower.endsWith(".json")) return "application/json";
        if (lower.endsWith(".svg")) return "image/svg+xml";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".wasm")) return "application/wasm";
        if (lower.endsWith(".mp3")) return "audio/mpeg";
        if (lower.endsWith(".wav")) return "audio/wav";
        return "application/octet-stream";
    }

    private boolean isTextMime(String mime) {
        return mime.startsWith("text/") || mime.equals("application/javascript") || mime.equals("application/json") || mime.equals("image/svg+xml");
    }

    private String injectBridgeIntoHtml(String html) {
        if (html.contains("__buildxBridgeInstalled")) {
            return html;
        }
        String script = "<script>(function(){\n" +
                "if(window.__buildxBridgeInstalled)return;\n" +
                "window.__buildxBridgeInstalled=true;\n" +
                "var N=window.__BuildxNative;\n" +
                "try{\n" +
                "  var origClip=navigator.clipboard||{};\n" +
                "  var clipShim={\n" +
                "    writeText:function(txt){\n" +
                "      return new Promise(function(resolve,reject){\n" +
                "        try{\n" +
                "          var s=(txt===undefined||txt===null)?'':String(txt);\n" +
                "          if(N&&N.copyText(s)){resolve();}else if(origClip.writeText){origClip.writeText(s).then(resolve,reject);}else{reject(new Error('Clipboard unavailable'));}\n" +
                "        }catch(e){reject(e);}\n" +
                "      });\n" +
                "    },\n" +
                "    readText:function(){\n" +
                "      return Promise.resolve((N&&N.readText)?String(N.readText()||''):'');\n" +
                "    }\n" +
                "  };\n" +
                "  try{Object.defineProperty(navigator,'clipboard',{value:clipShim,configurable:true});}catch(_){navigator.clipboard=clipShim;}\n" +
                "}catch(_){}\n" +
                "try{\n" +
                "  var origExec=document.execCommand?document.execCommand.bind(document):null;\n" +
                "  document.execCommand=function(cmd,showUI,val){\n" +
                "    if(String(cmd||'').toLowerCase()==='copy'&&N){\n" +
                "      var txt='';\n" +
                "      var ae=document.activeElement;\n" +
                "      if(ae&&typeof ae.value==='string'){\n" +
                "        var st=ae.selectionStart,en=ae.selectionEnd;\n" +
                "        txt=(typeof st==='number'&&typeof en==='number'&&en>st)?ae.value.slice(st,en):ae.value;\n" +
                "      }\n" +
                "      if(!txt&&window.getSelection){txt=String(window.getSelection()||'');}\n" +
                "      if(txt&&N.copyText(txt))return true;\n" +
                "    }\n" +
                "    return origExec?origExec(cmd,showUI,val):false;\n" +
                "  };\n" +
                "}catch(_){}\n" +
                "try{\n" +
                "  var _speechMap={};\n" +
                "  var _speechSeq=1;\n" +
                "  window.__bxSpeechEvent=function(id,type,payload){\n" +
                "    var rec=_speechMap[id];\n" +
                "    if(!rec)return;\n" +
                "    if(type==='start'){\n" +
                "      rec._started=true;\n" +
                "      if(typeof rec.onstart==='function')try{rec.onstart({});}catch(_){}\n" +
                "    }else if(type==='result'){\n" +
                "      var t=(payload&&payload.transcript)?String(payload.transcript):'';\n" +
                "      var isF=Boolean(payload&&payload.isFinal);\n" +
                "      var ev={resultIndex:0,results:[{0:{transcript:t,confidence:0.95},isFinal:isF,length:1}]};\n" +
                "      if(typeof rec.onresult==='function')try{rec.onresult(ev);}catch(_){}\n" +
                "    }else if(type==='error'){\n" +
                "      var errCode=(payload&&payload.error)?String(payload.error):'aborted';\n" +
                "      if(typeof rec.onerror==='function')try{rec.onerror({error:errCode,message:errCode});}catch(_){}\n" +
                "    }else if(type==='end'){\n" +
                "      rec._started=false;\n" +
                "      if(typeof rec.onend==='function')try{rec.onend({});}catch(_){}\n" +
                "    }\n" +
                "  };\n" +
                "  function NativeSpeechRecognition(){\n" +
                "    this._id='sr_'+(_speechSeq++);\n" +
                "    this.lang='en-US';\n" +
                "    this.continuous=false;\n" +
                "    this.interimResults=false;\n" +
                "    this.maxAlternatives=1;\n" +
                "    this._started=false;\n" +
                "    _speechMap[this._id]=this;\n" +
                "  }\n" +
                "  NativeSpeechRecognition.prototype.start=function(){\n" +
                "    if(!N||!N.startSpeech){throw new Error('Speech service unavailable');}\n" +
                "    _speechMap[this._id]=this;\n" +
                "    N.startSpeech(this._id,String(this.lang||'en-US'),Boolean(this.continuous),Boolean(this.interimResults));\n" +
                "  };\n" +
                "  NativeSpeechRecognition.prototype.stop=function(){\n" +
                "    if(N&&N.stopSpeech)N.stopSpeech(this._id);\n" +
                "  };\n" +
                "  NativeSpeechRecognition.prototype.abort=function(){\n" +
                "    if(N&&N.abortSpeech)N.abortSpeech(this._id);\n" +
                "  };\n" +
                "  if(!window.SpeechRecognition)window.SpeechRecognition=NativeSpeechRecognition;\n" +
                "  if(!window.webkitSpeechRecognition)window.webkitSpeechRecognition=NativeSpeechRecognition;\n" +
                "}catch(_){}\n" +
                "document.addEventListener('click',function(e){\n" +
                "  try{\n" +
                "    var a=e.target&&e.target.closest?e.target.closest('a[download]'):null;\n" +
                "    if(!a)return;\n" +
                "    var href=a.getAttribute('href')||'';\n" +
                "    var fname=a.getAttribute('download')||'download';\n" +
                "    if(href.indexOf('data:')===0&&N&&N.saveDataUrl){\n" +
                "      e.preventDefault();\n" +
                "      N.saveDataUrl(href,fname);\n" +
                "    }else if(href.indexOf('blob:')===0&&N&&N.saveDataUrl){\n" +
                "      e.preventDefault();\n" +
                "      fetch(href).then(function(r){return r.blob();}).then(function(b){\n" +
                "        var fr=new FileReader();\n" +
                "        fr.onloadend=function(){if(fr.result)N.saveDataUrl(String(fr.result),fname);};\n" +
                "        fr.readAsDataURL(b);\n" +
                "      }).catch(function(){});\n" +
                "    }\n" +
                "  }catch(_){}\n" +
                "},true);\n" +
                "})();</script>";

        String lower = html.toLowerCase(Locale.US);
        int headIdx = lower.indexOf("<head");
        if (headIdx >= 0) {
            int gt = html.indexOf('>', headIdx);
            if (gt >= 0) {
                return html.substring(0, gt + 1) + script + html.substring(gt + 1);
            }
        }
        int htmlIdx = lower.indexOf("<html");
        if (htmlIdx >= 0) {
            int gt = html.indexOf('>', htmlIdx);
            if (gt >= 0) {
                return html.substring(0, gt + 1) + "<head>" + script + "</head>" + html.substring(gt + 1);
            }
        }
        return script + html;
    }

    private void handleDownload(String url, String contentDisposition, String mimetype) {
        if (url == null || url.trim().isEmpty()) return;
        if (url.startsWith("data:")) {
            String name = URLUtil.guessFileName("download", contentDisposition, mimetype);
            saveDataUrlToDevice(url, name);
            return;
        }
        if (url.startsWith("http://") || url.startsWith("https://")) {
            try {
                DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
                String fileName = URLUtil.guessFileName(url, contentDisposition, mimetype);
                req.setMimeType(mimetype);
                req.setTitle(fileName);
                req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);
                DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
                if (dm != null) {
                    dm.enqueue(req);
                    Toast.makeText(this, "Downloading " + fileName, Toast.LENGTH_SHORT).show();
                }
            } catch (Exception e) {
                openExternalUri(Uri.parse(url));
            }
        }
    }

    private void saveDataUrlToDevice(String dataUrl, String suggestedName) {
        try {
            int comma = dataUrl.indexOf(',');
            if (comma <= 5) return;
            String meta = dataUrl.substring(5, comma);
            String payload = dataUrl.substring(comma + 1);
            String mime = meta.split(";")[0];
            if (mime.isEmpty()) mime = "application/octet-stream";
            boolean isBase64 = meta.toLowerCase(Locale.US).contains(";base64");
            byte[] bytes = isBase64
                    ? Base64.decode(payload, Base64.DEFAULT)
                    : Uri.decode(payload).getBytes(StandardCharsets.UTF_8);

            String cleanName = (suggestedName == null || suggestedName.trim().isEmpty())
                    ? "buildx_file_" + System.currentTimeMillis()
                    : suggestedName.replaceAll("[^A-Za-z0-9._-]", "_");
            if (!cleanName.contains(".")) {
                if (mime.contains("png")) cleanName += ".png";
                else if (mime.contains("jpeg") || mime.contains("jpg")) cleanName += ".jpg";
                else if (mime.contains("webp")) cleanName += ".webp";
                else if (mime.contains("pdf")) cleanName += ".pdf";
                else if (mime.contains("text")) cleanName += ".txt";
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentResolver cr = getContentResolver();
                ContentValues values = new ContentValues();
                boolean isImage = mime.startsWith("image/");
                values.put(MediaStore.MediaColumns.DISPLAY_NAME, cleanName);
                values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                values.put(
                        MediaStore.MediaColumns.RELATIVE_PATH,
                        isImage ? Environment.DIRECTORY_PICTURES + "/" + appName : Environment.DIRECTORY_DOWNLOADS
                );
                Uri targetCollection = isImage
                        ? MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                        : MediaStore.Downloads.EXTERNAL_CONTENT_URI;
                Uri uri = cr.insert(targetCollection, values);
                if (uri != null) {
                    try (OutputStream os = cr.openOutputStream(uri)) {
                        if (os != null) os.write(bytes);
                    }
                    final String shown = cleanName;
                    mainHandler.post(() -> Toast.makeText(this, "Saved " + shown, Toast.LENGTH_SHORT).show());
                    return;
                }
            }
            File dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
            if (dir != null) {
                if (!dir.exists()) dir.mkdirs();
                File out = new File(dir, cleanName);
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    fos.write(bytes);
                }
                final String shown = cleanName;
                mainHandler.post(() -> Toast.makeText(this, "Saved " + shown, Toast.LENGTH_SHORT).show());
            }
        } catch (Exception e) {
            mainHandler.post(() -> Toast.makeText(this, "Could not save file", Toast.LENGTH_SHORT).show());
        }
    }

    private class BuildxNativeBridge {
        @JavascriptInterface
        public boolean copyText(String text) {
            try {
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (cm == null) return false;
                cm.setPrimaryClip(ClipData.newPlainText(appName, text == null ? "" : text));
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public String readText() {
            try {
                ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                if (cm == null || !cm.hasPrimaryClip()) return "";
                ClipData clip = cm.getPrimaryClip();
                if (clip == null || clip.getItemCount() == 0) return "";
                CharSequence cs = clip.getItemAt(0).coerceToText(MainActivity.this);
                return cs != null ? cs.toString() : "";
            } catch (Exception e) {
                return "";
            }
        }

        @JavascriptInterface
        public void saveDataUrl(String dataUrl, String filename) {
            saveDataUrlToDevice(dataUrl, filename);
        }

        @JavascriptInterface
        public void startSpeech(String id, String lang, boolean continuous, boolean interimResults) {
            mainHandler.post(() -> beginSpeechRecognition(id, lang, continuous, interimResults));
        }

        @JavascriptInterface
        public void stopSpeech(String id) {
            mainHandler.post(() -> finishSpeechRecognition(false));
        }

        @JavascriptInterface
        public void abortSpeech(String id) {
            mainHandler.post(() -> finishSpeechRecognition(true));
        }
    }

    private void beginSpeechRecognition(String id, String lang, boolean continuous, boolean interimResults) {
        activeSpeechId = id == null ? "" : id;
        activeSpeechLang = (lang == null || lang.trim().isEmpty()) ? "en-US" : lang.trim();
        activeSpeechContinuous = continuous;
        activeSpeechInterim = interimResults;
        speechManualStop = false;

        ensurePermissions(new String[]{Manifest.permission.RECORD_AUDIO}, () -> {
            if (!hasPermission(Manifest.permission.RECORD_AUDIO)) {
                dispatchSpeechError(activeSpeechId, "not-allowed");
                dispatchSpeechEnd(activeSpeechId);
                return;
            }
            if (!SpeechRecognizer.isRecognitionAvailable(this)) {
                dispatchSpeechError(activeSpeechId, "service-not-allowed");
                dispatchSpeechEnd(activeSpeechId);
                return;
            }
            startSpeechRecognizerInternal();
        });
    }

    private void startSpeechRecognizerInternal() {
        try {
            if (speechRecognizer != null) {
                try {
                    speechRecognizer.destroy();
                } catch (Exception ignored) {
                }
            }
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this);
            speechRecognizer.setRecognitionListener(new RecognitionListener() {
                @Override
                public void onReadyForSpeech(Bundle params) {
                    if (!speechListening) {
                        speechListening = true;
                        dispatchSpeechStart(activeSpeechId);
                    }
                }

                @Override public void onBeginningOfSpeech() {}
                @Override public void onRmsChanged(float rmsdB) {}
                @Override public void onBufferReceived(byte[] buffer) {}
                @Override public void onEndOfSpeech() {}

                @Override
                public void onError(int error) {
                    if (speechManualStop) {
                        speechListening = false;
                        dispatchSpeechEnd(activeSpeechId);
                        return;
                    }
                    if (activeSpeechContinuous &&
                            (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) {
                        mainHandler.postDelayed(() -> {
                            if (!speechManualStop && activeSpeechContinuous) {
                                startSpeechRecognizerInternal();
                            }
                        }, 150);
                        return;
                    }
                    speechListening = false;
                    dispatchSpeechError(activeSpeechId, mapSpeechError(error));
                    dispatchSpeechEnd(activeSpeechId);
                }

                @Override
                public void onResults(Bundle results) {
                    ArrayList<String> list = results != null
                            ? results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            : null;
                    if (list != null && !list.isEmpty() && list.get(0) != null && !list.get(0).isEmpty()) {
                        dispatchSpeechResult(activeSpeechId, list.get(0), true);
                    }
                    if (activeSpeechContinuous && !speechManualStop) {
                        mainHandler.postDelayed(() -> {
                            if (!speechManualStop && activeSpeechContinuous) {
                                startSpeechRecognizerInternal();
                            }
                        }, 150);
                    } else {
                        speechListening = false;
                        dispatchSpeechEnd(activeSpeechId);
                    }
                }

                @Override
                public void onPartialResults(Bundle partialResults) {
                    if (!activeSpeechInterim) return;
                    ArrayList<String> list = partialResults != null
                            ? partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            : null;
                    if (list != null && !list.isEmpty() && list.get(0) != null && !list.get(0).isEmpty()) {
                        dispatchSpeechResult(activeSpeechId, list.get(0), false);
                    }
                }

                @Override public void onEvent(int eventType, Bundle params) {}
            });

            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, activeSpeechLang);
            intent.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, activeSpeechInterim);
            intent.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1);
            speechRecognizer.startListening(intent);
        } catch (Exception e) {
            speechListening = false;
            dispatchSpeechError(activeSpeechId, "audio-capture");
            dispatchSpeechEnd(activeSpeechId);
        }
    }

    private void finishSpeechRecognition(boolean aborted) {
        speechManualStop = true;
        speechListening = false;
        if (speechRecognizer != null) {
            try {
                if (aborted) speechRecognizer.cancel();
                else speechRecognizer.stopListening();
            } catch (Exception ignored) {
            }
        }
        dispatchSpeechEnd(activeSpeechId);
    }

    private String mapSpeechError(int code) {
        switch (code) {
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                return "not-allowed";
            case SpeechRecognizer.ERROR_AUDIO:
                return "audio-capture";
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                return "network";
            case SpeechRecognizer.ERROR_NO_MATCH:
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                return "no-speech";
            case SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED:
            case SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE:
                return "language-not-supported";
            default:
                return "aborted";
        }
    }

    private void dispatchSpeechStart(String id) {
        evalSpeechJs(id, "start", "{}");
    }

    private void dispatchSpeechEnd(String id) {
        evalSpeechJs(id, "end", "{}");
    }

    private void dispatchSpeechError(String id, String err) {
        evalSpeechJs(id, "error", "{\"error\":" + JSONObject.quote(err) + "}");
    }

    private void dispatchSpeechResult(String id, String transcript, boolean isFinal) {
        evalSpeechJs(id, "result", "{\"transcript\":" + JSONObject.quote(transcript) + ",\"isFinal\":" + isFinal + "}");
    }

    private void evalSpeechJs(String id, String type, String jsonPayload) {
        if (webView == null || id == null || id.isEmpty()) return;
        String js = "window.__bxSpeechEvent&&window.__bxSpeechEvent(" +
                JSONObject.quote(id) + "," + JSONObject.quote(type) + "," + jsonPayload + ");";
        mainHandler.post(() -> {
            if (webView != null) {
                webView.evaluateJavascript(js, null);
            }
        });
    }

    private void requestDeclaredStartupPermissions() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return;
        try {
            PackageInfo pi = getPackageManager().getPackageInfo(getPackageName(), PackageManager.GET_PERMISSIONS);
            String[] declared = pi.requestedPermissions;
            if (declared == null) return;
            Set<String> ask = new LinkedHashSet<>();
            for (String p : declared) {
                if (isDangerousRuntimePermission(p) && !hasPermission(p)) {
                    ask.add(p);
                }
            }
            if (!ask.isEmpty()) {
                requestPermissions(ask.toArray(new String[0]), REQ_CODE_PERMISSIONS);
            }
        } catch (Exception ignored) {
        }
    }

    private boolean isDangerousRuntimePermission(String p) {
        return Manifest.permission.CAMERA.equals(p)
                || Manifest.permission.RECORD_AUDIO.equals(p)
                || Manifest.permission.ACCESS_FINE_LOCATION.equals(p)
                || Manifest.permission.ACCESS_COARSE_LOCATION.equals(p)
                || "android.permission.POST_NOTIFICATIONS".equals(p);
    }

    private boolean hasPermission(String perm) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true;
        return checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasAnyPermission(String... perms) {
        for (String p : perms) {
            if (hasPermission(p)) return true;
        }
        return false;
    }

    private void ensurePermissions(String[] perms, Runnable onComplete) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            onComplete.run();
            return;
        }
        List<String> missing = new ArrayList<>();
        for (String p : perms) {
            if (!hasPermission(p)) missing.add(p);
        }
        if (missing.isEmpty()) {
            onComplete.run();
            return;
        }
        int code = REQ_CODE_PERMISSIONS + (nextPermReqId++);
        pendingPermissions.put(code, new PendingPermissionAction(missing.toArray(new String[0]), onComplete));
        requestPermissions(missing.toArray(new String[0]), code);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        PendingPermissionAction action = pendingPermissions.remove(requestCode);
        if (action != null && action.onResult != null) {
            mainHandler.post(action.onResult);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_CODE_FILE_CHOOSER) {
            if (filePathCallback == null) return;
            Uri[] result = null;
            if (resultCode == RESULT_OK && data != null) {
                String dataStr = data.getDataString();
                if (dataStr != null) {
                    result = new Uri[]{Uri.parse(dataStr)};
                } else if (data.getClipData() != null && data.getClipData().getItemCount() > 0) {
                    int n = data.getClipData().getItemCount();
                    result = new Uri[n];
                    for (int i = 0; i < n; i++) {
                        result[i] = data.getClipData().getItemAt(i).getUri();
                    }
                }
            }
            filePathCallback.onReceiveValue(result);
            filePathCallback = null;
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return;
        }
        if (confirmExit) {
            long now = System.currentTimeMillis();
            if (now - lastBackPressMs > 1800L) {
                lastBackPressMs = now;
                Toast.makeText(this, "Press back again to exit", Toast.LENGTH_SHORT).show();
                return;
            }
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (speechRecognizer != null) {
            try {
                speechRecognizer.destroy();
            } catch (Exception ignored) {
            }
            speechRecognizer = null;
        }
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    private int dp(int v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private int darkenColor(int color, float factor) {
        int a = Color.alpha(color);
        int r = Math.round(Color.red(color) * factor);
        int g = Math.round(Color.green(color) * factor);
        int b = Math.round(Color.blue(color) * factor);
        return Color.argb(a, Math.min(255, r), Math.min(255, g), Math.min(255, b));
    }

    private byte[] readAll(InputStream is) throws Exception {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) > 0) {
            baos.write(buf, 0, n);
        }
        return baos.toByteArray();
    }
}

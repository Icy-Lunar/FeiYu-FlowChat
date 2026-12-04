package com.icylunar.feiyuflowchat;

import android.Manifest;
import android.app.Activity;
import android.app.DownloadManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Insets;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.view.DisplayCutout;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.CookieManager;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.chaquo.python.Python;

import org.json.JSONObject;

import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Thin Android shell: starts bundled Python, then displays its loopback UI.
 * External links never load in the privileged WebView, and no JavaScript
 * interface is exposed to page frames.
 */
public class MainActivity extends Activity {
    private static final String LOCAL_ORIGIN = "http://127.0.0.1:8765";
    private static final int FILE_CHOOSER_REQUEST = 2001;
    private static final int STORAGE_PERMISSION_REQUEST = 2002;

    private final ExecutorService backendExecutor = Executors.newSingleThreadExecutor();
    private WebView webView;
    private LinearLayout loadingView;
    private TextView statusText;
    private ValueCallback<Uri[]> fileChooserCallback;
    private PendingDownload pendingDownload;
    private boolean pageReady;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        configureSystemBars();
        buildInterface();
        configureWebView();
        startBackend();
    }

    /**
     * Draw the window edge-to-edge on every supported Android version. The
     * content root applies the matching insets below, so controls never sit
     * under a status bar, camera cutout, gesture handle, or 3-button bar.
     */
    @SuppressWarnings("deprecation")
    private void configureSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController controller = getWindow().getInsetsController();
            if (controller != null) {
                controller.setSystemBarsAppearance(0,
                        WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                                | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                            | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }

        // The root view paints a blue safety strip behind the transparent bars.
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            getWindow().setNavigationBarContrastEnforced(false);
        }
    }

    private void buildInterface() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.rgb(49, 94, 213));

        webView = new WebView(this);
        webView.setBackgroundColor(Color.rgb(247, 249, 254));
        webView.setVisibility(View.INVISIBLE);
        root.addView(webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        loadingView = new LinearLayout(this);
        loadingView.setBackgroundColor(Color.rgb(247, 249, 254));
        loadingView.setOrientation(LinearLayout.VERTICAL);
        loadingView.setGravity(Gravity.CENTER);
        int padding = dp(28);
        loadingView.setPadding(padding, padding, padding, padding);

        ProgressBar progress = new ProgressBar(this);
        loadingView.addView(progress);
        statusText = new TextView(this);
        statusText.setText(R.string.starting_backend);
        statusText.setTextColor(Color.rgb(38, 59, 101));
        statusText.setTextSize(16);
        statusText.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams textParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        textParams.topMargin = dp(18);
        loadingView.addView(statusText, textParams);
        root.addView(loadingView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        setContentView(root);
        applySafeAreaInsets(root);
    }

    /**
     * Keep the WebView inside the usable display rectangle. Android 15 forces
     * target-SDK-35 apps edge-to-edge, so relying on the former automatic
     * status/navigation offsets leaves tappable controls obscured.
     */
    @SuppressWarnings("deprecation")
    private void applySafeAreaInsets(View root) {
        root.setOnApplyWindowInsetsListener((view, windowInsets) -> {
            int left;
            int top;
            int right;
            int bottom;

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Insets safeInsets = windowInsets.getInsets(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                left = safeInsets.left;
                top = safeInsets.top;
                right = safeInsets.right;
                bottom = safeInsets.bottom;
                if (windowInsets.isVisible(WindowInsets.Type.ime())) {
                    Insets imeInsets = windowInsets.getInsets(WindowInsets.Type.ime());
                    bottom = Math.max(bottom, imeInsets.bottom);
                }
            } else {
                left = windowInsets.getSystemWindowInsetLeft();
                top = windowInsets.getSystemWindowInsetTop();
                right = windowInsets.getSystemWindowInsetRight();
                bottom = windowInsets.getSystemWindowInsetBottom();

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    DisplayCutout cutout = windowInsets.getDisplayCutout();
                    if (cutout != null) {
                        left = Math.max(left, cutout.getSafeInsetLeft());
                        top = Math.max(top, cutout.getSafeInsetTop());
                        right = Math.max(right, cutout.getSafeInsetRight());
                        bottom = Math.max(bottom, cutout.getSafeInsetBottom());
                    }
                }
            }

            view.setPadding(left, top, right, bottom);
            return windowInsets;
        });
        root.requestApplyInsets();
    }

    private void configureWebView() {
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setSupportMultipleWindows(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setUserAgentString(settings.getUserAgentString() + " FeiYu-FlowChat-Android/0.6.1");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            settings.setSafeBrowsingEnabled(true);
        }

        CookieManager.getInstance().setAcceptCookie(false);
        webView.setWebViewClient(new LocalOnlyWebViewClient());
        webView.setWebChromeClient(new FlowChatChromeClient());
        webView.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> {
            String filename = URLUtil.guessFileName(url, contentDisposition, mimeType);
            PendingDownload download = new PendingDownload(url, userAgent, mimeType, filename);
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                    && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                pendingDownload = download;
                requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, STORAGE_PERMISSION_REQUEST);
            } else {
                enqueueDownload(download);
            }
        });
    }

    private void startBackend() {
        loadingView.setVisibility(View.VISIBLE);
        webView.setVisibility(View.INVISIBLE);
        statusText.setText(R.string.starting_backend);
        backendExecutor.execute(() -> {
            try {
                Python.getInstance().getModule("flowchat_mobile")
                        .callAttr("start", getFilesDir().getAbsolutePath());
                if (!waitUntilHealthy()) throw new IllegalStateException("本地服务启动超时");
                runOnUiThread(() -> webView.loadUrl(LOCAL_ORIGIN + "/"));
            } catch (Exception error) {
                runOnUiThread(() -> showStartupError(error));
            }
        });
    }

    private boolean waitUntilHealthy() {
        for (int attempt = 0; attempt < 120; attempt++) {
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(LOCAL_ORIGIN + "/api/health").openConnection();
                connection.setConnectTimeout(400);
                connection.setReadTimeout(400);
                if (connection.getResponseCode() == 200) return true;
            } catch (Exception ignored) {
                // The Python interpreter and FastAPI imports need a few seconds on first launch.
            } finally {
                if (connection != null) connection.disconnect();
            }
            try {
                Thread.sleep(250);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return false;
    }

    private void showStartupError(Exception error) {
        loadingView.removeAllViews();
        TextView message = new TextView(this);
        message.setText("本地服务没有启动成功\n\n" + error.getClass().getSimpleName()
                + "\n\n无需安装 Python；请重新启动 App。若仍失败，请在项目中提交日志。 ");
        message.setTextColor(Color.rgb(38, 59, 101));
        message.setTextSize(16);
        message.setGravity(Gravity.CENTER);
        loadingView.addView(message);
        Button retry = new Button(this);
        retry.setText("重新启动");
        retry.setOnClickListener(view -> startBackend());
        LinearLayout.LayoutParams retryParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        retryParams.topMargin = dp(18);
        loadingView.addView(retry, retryParams);
    }

    private boolean handleNavigation(Uri uri) {
        if ("flowchat".equals(uri.getScheme()) && "paste-key".equals(uri.getHost())) {
            pasteKeyFromClipboard();
            return true;
        }
        String host = uri.getHost();
        if (("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
                && ("127.0.0.1".equals(host) || "localhost".equals(host))) {
            return false;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, uri));
        } catch (Exception error) {
            Toast.makeText(this, "无法打开外部页面", Toast.LENGTH_SHORT).show();
        }
        return true;
    }

    private void pasteKeyFromClipboard() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData data = clipboard.getPrimaryClip();
        String value = "";
        if (data != null && data.getItemCount() > 0) {
            CharSequence text = data.getItemAt(0).coerceToText(this);
            if (text != null) value = text.toString();
        }
        // JSONObject.quote produces a safe JavaScript string literal. The Key
        // stays inside this process and is never logged or inserted into a URL.
        webView.evaluateJavascript("window.flowchatReceiveClipboard(" + JSONObject.quote(value) + ")", null);
    }

    private void enqueueDownload(PendingDownload item) {
        try {
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(item.url));
            request.setTitle(item.filename);
            request.setMimeType(item.mimeType);
            request.addRequestHeader("User-Agent", item.userAgent);
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, item.filename);
            ((DownloadManager) getSystemService(DOWNLOAD_SERVICE)).enqueue(request);
            Toast.makeText(this, "正在保存到下载目录", Toast.LENGTH_SHORT).show();
        } catch (Exception error) {
            Toast.makeText(this, "下载失败，请稍后重试", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == STORAGE_PERMISSION_REQUEST && pendingDownload != null) {
            PendingDownload item = pendingDownload;
            pendingDownload = null;
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                enqueueDownload(item);
            } else {
                Toast.makeText(this, "需要存储权限才能保存下载文件", Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == FILE_CHOOSER_REQUEST && fileChooserCallback != null) {
            Uri[] result = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                result = new Uri[]{data.getData()};
            }
            fileChooserCallback.onReceiveValue(result);
            fileChooserCallback = null;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pageReady) {
            webView.evaluateJavascript("window.dispatchEvent(new Event('flowchat:resume'))", null);
        }
    }

    @Override
    public void onBackPressed() {
        if (webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (fileChooserCallback != null) fileChooserCallback.onReceiveValue(null);
        webView.destroy();
        backendExecutor.shutdownNow();
        super.onDestroy();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private final class LocalOnlyWebViewClient extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return handleNavigation(request.getUrl());
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return handleNavigation(Uri.parse(url));
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            if (url.startsWith(LOCAL_ORIGIN)) {
                pageReady = true;
                loadingView.setVisibility(View.GONE);
                webView.setVisibility(View.VISIBLE);
            }
        }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
            if (request.isForMainFrame() && request.getUrl().toString().startsWith(LOCAL_ORIGIN)) {
                pageReady = false;
            }
        }
    }

    private final class FlowChatChromeClient extends WebChromeClient {
        @Override
        public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
            if (fileChooserCallback != null) fileChooserCallback.onReceiveValue(null);
            fileChooserCallback = callback;
            Intent intent = params.createIntent();
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            try {
                startActivityForResult(intent, FILE_CHOOSER_REQUEST);
                return true;
            } catch (Exception error) {
                fileChooserCallback = null;
                Toast.makeText(MainActivity.this, "没有可用的文件选择器", Toast.LENGTH_LONG).show();
                return false;
            }
        }
    }

    private static final class PendingDownload {
        final String url;
        final String userAgent;
        final String mimeType;
        final String filename;

        PendingDownload(String url, String userAgent, String mimeType, String filename) {
            this.url = url;
            this.userAgent = userAgent;
            this.mimeType = mimeType;
            this.filename = filename;
        }
    }
}

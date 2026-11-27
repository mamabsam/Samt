package com.sam.nexusbrowser;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.webkit.*;
import android.widget.*;
import android.text.InputType;
import java.io.File;

public class MainActivity extends Activity {
    private WebView web;
    private EditText address;
    private TextView status;
    private DownloadEngine engine;\n    private int requestedConnections = 16;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        engine = new DownloadEngine(this);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(Color.WHITE);

        LinearLayout bar = new LinearLayout(this);
        bar.setPadding(8, 8, 8, 8);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        address = new EditText(this);
        address.setSingleLine(true);
        address.setHint("آدرس سایت را وارد کن");
        address.setTextSize(15);
        address.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        address.setImeOptions(EditorInfo.IME_ACTION_GO);
        bar.addView(address, new LinearLayout.LayoutParams(0, dp(48), 1));
        Button go = new Button(this);
        go.setText("برو");
        bar.addView(go, new LinearLayout.LayoutParams(dp(64), dp(48)));
        page.addView(bar);

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return false;
            }
            @Override public void onPageFinished(WebView view, String url) {
                address.setText(url);
                status.setText("آماده");
            }
            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
                if (request.isForMainFrame()) status.setText("خطا در بازکردن سایت؛ اتصال یا آدرس را بررسی کن");
            }
        });
        web.setDownloadListener((url, userAgent, contentDisposition, mimeType, contentLength) -> {
            String name = URLUtil.guessFileName(url, contentDisposition, mimeType);
            engine.download(url, name, requestedConnections, msg -> runOnUiThread(() -> status.setText(msg)));
        });
        page.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout bottom = new LinearLayout(this);
        bottom.setPadding(10, 4, 10, 4);
        Button back = new Button(this); back.setText("بازگشت");
        Button forward = new Button(this); forward.setText("جلو");
        Button refresh = new Button(this); refresh.setText("تازه‌سازی");
        Button downloads = new Button(this); downloads.setText("دانلودها");
        bottom.addView(back, new LinearLayout.LayoutParams(0, dp(44), 1));
        bottom.addView(forward, new LinearLayout.LayoutParams(0, dp(44), 1));
        bottom.addView(refresh, new LinearLayout.LayoutParams(0, dp(44), 1));
        bottom.addView(downloads, new LinearLayout.LayoutParams(0, dp(44), 1));
        page.addView(bottom);

        status = new TextView(this);
        status.setText("آماده");
        status.setTextSize(12);
        status.setPadding(12, 4, 12, 8);
        page.addView(status);
        setContentView(page);

        go.setOnClickListener(v -> openAddress());
        address.setOnEditorActionListener((v, action, event) -> { openAddress(); return true; });
        back.setOnClickListener(v -> { if (web.canGoBack()) web.goBack(); });
        forward.setOnClickListener(v -> { if (web.canGoForward()) web.goForward(); });
        refresh.setOnClickListener(v -> web.reload());
        downloads.setOnClickListener(v -> showDownloadSettings());
        if (state == null) web.loadUrl("https://example.com");
    }

    private void openAddress() {
        String input = address.getText().toString().trim();
        if (input.isEmpty()) return;
        if (!input.matches("^[a-zA-Z][a-zA-Z0-9+.-]*://.*")) input = "https://" + input;
        if (!input.startsWith("https://") && !input.startsWith("http://")) {
            Toast.makeText(this, "فقط آدرس وب با HTTP یا HTTPS پشتیبانی می‌شود", Toast.LENGTH_SHORT).show();
            return;
        }
        web.loadUrl(input);
    }

    private void showDownloadSettings() {
        final NumberPicker picker = new NumberPicker(this);
        picker.setMinValue(16);
        picker.setMaxValue(236);
        picker.setValue(requestedConnections);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(28, 8, 28, 8);
        wrap.setOrientation(LinearLayout.VERTICAL);
        TextView hint = new TextView(this);
        hint.setText("تعداد اتصال درخواستی دانلود (۱۶ تا ۲۳۶)\nموتور در صورت محدودیت سرور، تعداد واقعی را کمتر می‌کند.");
        wrap.addView(hint);
        wrap.addView(picker);
        new android.app.AlertDialog.Builder(this)
                .setTitle("تنظیم دانلود")
                .setView(wrap)
                .setPositiveButton("ذخیره", (d, w) -> {
                    requestedConnections = picker.getValue();
                    Toast.makeText(this, "تعداد اتصال درخواستی: " + requestedConnections, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("بستن", null)
                .show();
    }
\n    private int dp(int v) { return (int)(v * getResources().getDisplayMetrics().density + 0.5f); }
    @Override public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack(); else super.onBackPressed();
    }
}

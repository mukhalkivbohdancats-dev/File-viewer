package dev.mukhalkivbohdancats.fileviewer;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;
import android.util.Base64;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

public class MainActivity extends Activity {
    private WebView webView;
    private String pendingName;
    private String pendingMime;
    private String pendingBase64;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        webView = new WebView(this);
        setContentView(webView);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        webView.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) {
                deliverPendingFile();
            }
        });
        webView.loadUrl("file:///android_asset/index.html");
        handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        Uri uri = intent.getData();
        if (Intent.ACTION_SEND.equals(intent.getAction())) {
            Object shared = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (shared instanceof Uri) uri = (Uri) shared;
        }
        if (uri == null) return;
        try {
            String name = "shared-file";
            String mime = getContentResolver().getType(uri);
            if (mime == null) mime = intent.getType();
            if (mime == null) mime = "application/octet-stream";
            try (android.database.Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    int column = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                    if (column >= 0) name = cursor.getString(column);
                }
            } catch (Exception ignored) { }
            final int maxBytes = 40 * 1024 * 1024;
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            try (InputStream input = getContentResolver().openInputStream(uri)) {
                if (input == null) throw new Exception("Не вдалося прочитати файл");
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (output.size() + count > maxBytes) {
                        int allowed = maxBytes - output.size();
                        if (allowed > 0) output.write(buffer, 0, allowed);
                        Toast.makeText(this, "Файл завеликий: передано лише перші 40 MB", Toast.LENGTH_LONG).show();
                        break;
                    }
                    output.write(buffer, 0, count);
                }
            }
            pendingName = name;
            pendingMime = mime;
            pendingBase64 = Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP);
            if (webView != null) deliverPendingFile();
        } catch (Exception e) {
            Toast.makeText(this, "Не вдалося відкрити файл: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void deliverPendingFile() {
        if (webView == null || pendingBase64 == null) return;
        String name = JSONObject.quote(pendingName);
        String mime = JSONObject.quote(pendingMime);
        String data = JSONObject.quote(pendingBase64);
        String script = "window.receiveSharedFile && window.receiveSharedFile(" + name + "," + mime + "," + data + ");";
        webView.evaluateJavascript(script, null);
        pendingName = pendingMime = pendingBase64 = null;
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }
}

package dev.mukhalkivbohdancats.fileviewer;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.util.Base64;
import android.widget.Toast;
import org.json.JSONObject;
import java.io.*;
import java.util.concurrent.atomic.AtomicReference;

public class MainActivity extends Activity {
    private WebView webView;
    private String pendingName, pendingMime, pendingBase64;
    private File sharedFile;
    private static final long MAX_FILE = 1024L * 1024L * 1024L;
    private static final int CHUNK = 64 * 1024;

    public class FileBridge {
        @JavascriptInterface public long getSize() { return sharedFile == null ? 0 : sharedFile.length(); }
        @JavascriptInterface public String getName() { return sharedFile == null ? "" : sharedFile.getName(); }
        @JavascriptInterface public String readChunk(long offset, int length) {
            if (sharedFile == null || offset < 0 || length < 1 || length > CHUNK || offset >= sharedFile.length()) return "";
            try (RandomAccessFile file = new RandomAccessFile(sharedFile, "r")) {
                file.seek(offset);
                byte[] data = new byte[(int)Math.min(length, file.length() - offset)];
                file.readFully(data);
                return Base64.encodeToString(data, Base64.NO_WRAP);
            } catch (Exception e) { return ""; }
        }
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        webView = new WebView(this);
        setContentView(webView);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        webView.addJavascriptInterface(new FileBridge(), "AndroidFile");
        webView.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView view, String url) { deliverPendingFile(); }
        });
        webView.loadUrl("file:///android_asset/index.html");
        handleIntent(getIntent());
    }

    @Override protected void onNewIntent(Intent intent) {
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
            try (android.database.Cursor c = getContentResolver().query(uri, null, null, null, null)) {
                if (c != null && c.moveToFirst()) {
                    int col = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME);
                    if (col >= 0 && c.getString(col) != null) name = c.getString(col);
                }
            } catch (Exception ignored) { }

            File temp = new File(getCacheDir(), "opened-file.tmp");
            long total = 0;
            try (InputStream in = getContentResolver().openInputStream(uri);
                 OutputStream out = new BufferedOutputStream(new FileOutputStream(temp))) {
                if (in == null) throw new IOException("Не вдалося прочитати файл");
                byte[] buffer = new byte[64 * 1024];
                int n;
                while ((n = in.read(buffer)) != -1) {
                    total += n;
                    if (total > MAX_FILE) throw new IOException("Максимальний розмір файлу — 1 ГБ");
                    out.write(buffer, 0, n);
                }
            }
            if (sharedFile != null && !sharedFile.equals(temp)) sharedFile.delete();
            sharedFile = temp;
            pendingName = name;
            pendingMime = mime;
            if (total <= 40L * 1024L * 1024L) {
                try (InputStream in = new FileInputStream(temp); ByteArrayOutputStream bytes = new ByteArrayOutputStream()) {
                    byte[] b = new byte[8192]; int n;
                    while ((n = in.read(b)) != -1) bytes.write(b, 0, n);
                    pendingBase64 = Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP);
                }
            } else {
                pendingBase64 = null;
            }
            if (webView != null) deliverPendingFile();
        } catch (Exception e) {
            Toast.makeText(this, "Не вдалося відкрити файл: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private void deliverPendingFile() {
        if (webView == null || pendingName == null) return;
        String name = JSONObject.quote(pendingName);
        String mime = JSONObject.quote(pendingMime);
        String script;
        if (pendingBase64 != null) {
            script = "window.receiveSharedFile && window.receiveSharedFile(" + name + "," + mime + "," + JSONObject.quote(pendingBase64) + ");";
        } else {
            script = "window.receiveLargeFile && window.receiveLargeFile(" + name + "," + mime + "," + (sharedFile == null ? 0 : sharedFile.length()) + ");";
        }
        webView.evaluateJavascript(script, null);
        pendingName = pendingMime = pendingBase64 = null;
    }

    @Override public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }
}

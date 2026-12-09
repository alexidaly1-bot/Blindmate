package app.blindmate;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.webkit.*;
import androidx.core.content.FileProvider;
import androidx.webkit.WebViewAssetLoader;
import android.content.ContentValues;
import android.os.Build;
import android.os.Environment;
import android.util.Base64;
import android.widget.Toast;
import androidx.print.PrintHelper;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

public class MainActivity extends Activity {
    private WebView web;
    private ValueCallback<Uri[]> chooser;
    private Uri photoUri;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.parseColor("#473B7C"));
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 1);
        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this)).build();
        web = new WebView(this);
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                return loader.shouldInterceptRequest(r.getUrl());
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (chooser != null) chooser.onReceiveValue(null);
                chooser = cb;
                Intent pick = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");
                Intent[] extra = new Intent[0];
                try {
                    File f = File.createTempFile("shot", ".jpg", getCacheDir());
                    photoUri = FileProvider.getUriForFile(MainActivity.this, "app.blindmate.files", f);
                    Intent cam = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, photoUri);
                    cam.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                    extra = new Intent[]{cam};
                } catch (Exception e) { photoUri = null; }
                Intent c = Intent.createChooser(pick, "Choose photo").putExtra(Intent.EXTRA_INITIAL_INTENTS, extra);
                startActivityForResult(c, 2);
                return true;
            }
        });
        web.addJavascriptInterface(new Bridge(), "BlindMateApp");
        web.loadUrl("https://appassets.androidplatform.net/assets/index.html");
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (req != 2 || chooser == null) return;
        Uri[] out = null;
        if (res == RESULT_OK) {
            if (data != null && data.getData() != null) out = new Uri[]{data.getData()};
            else if (photoUri != null) out = new Uri[]{photoUri};
        }
        chooser.onReceiveValue(out);
        chooser = null;
    }

    @Override public void onBackPressed() { if (web.canGoBack()) web.goBack(); else super.onBackPressed(); }

    private void say(final String m) { runOnUiThread(() -> Toast.makeText(this, m, Toast.LENGTH_LONG).show()); }

    private File tmp(byte[] data, String name) throws Exception {
        File f = new File(getCacheDir(), name);
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(data); }
        return f;
    }

    /** Called from the web page. Only reachable by the app's own bundled pages. */
    class Bridge {
        @JavascriptInterface public void saveFile(String b64, String name, String mime) {
            try {
                byte[] data = Base64.decode(b64, Base64.DEFAULT);
                boolean img = mime.startsWith("image/");
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                    v.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                    v.put(MediaStore.MediaColumns.RELATIVE_PATH,
                        (img ? Environment.DIRECTORY_PICTURES : Environment.DIRECTORY_DOWNLOADS) + "/BlindMate");
                    Uri col = img ? MediaStore.Images.Media.EXTERNAL_CONTENT_URI : MediaStore.Downloads.EXTERNAL_CONTENT_URI;
                    Uri u = getContentResolver().insert(col, v);
                    try (OutputStream o = getContentResolver().openOutputStream(u)) { o.write(data); }
                    say(img ? "Saved to Pictures/BlindMate" : "Saved to Downloads/BlindMate");
                } else {
                    shareFile(b64, name, mime);
                }
            } catch (Exception e) { say("Could not save: " + e.getMessage()); }
        }

        @JavascriptInterface public void shareFile(String b64, String name, String mime) {
            try {
                File f = tmp(Base64.decode(b64, Base64.DEFAULT), name);
                Uri u = FileProvider.getUriForFile(MainActivity.this, "app.blindmate.files", f);
                Intent i = new Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, u)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                runOnUiThread(() -> startActivity(Intent.createChooser(i, "Share")));
            } catch (Exception e) { say("Could not share: " + e.getMessage()); }
        }

        @JavascriptInterface public void printImage(String b64, String name) {
            try {
                byte[] d = Base64.decode(b64, Base64.DEFAULT);
                final android.graphics.Bitmap bmp = android.graphics.BitmapFactory.decodeByteArray(d, 0, d.length);
                runOnUiThread(() -> {
                    PrintHelper h = new PrintHelper(MainActivity.this);
                    h.setScaleMode(PrintHelper.SCALE_MODE_FIT);
                    h.printBitmap(name, bmp);
                });
            } catch (Exception e) { say("Could not print: " + e.getMessage()); }
        }
    }
}

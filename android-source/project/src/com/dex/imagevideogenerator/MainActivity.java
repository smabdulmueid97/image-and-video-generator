package com.dex.imagevideogenerator;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.webkit.DownloadListener;
import android.webkit.JavascriptInterface;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {

    private static final int FILE_CHOOSER_REQUEST = 1001;

    // Injected after each page load. Intercepts clicks on <a download> links that
    // point at blob: or data: URLs (which Android WebView cannot download by
    // itself), reads the blob in chunks, and streams base64 chunks to the
    // AndroidDownload JavaScript bridge, which saves the file to Downloads.
    private static final String DOWNLOAD_BRIDGE_JS =
            "(function(){if(window.__dexDl)return;window.__dexDl=1;"
            + "document.addEventListener('click',function(e){"
            + "var t=e.target;var a=(t&&t.closest)?t.closest('a[download]'):null;"
            + "if(!a)return;var href=a.href||'';"
            + "if(href.indexOf('blob:')!==0&&href.indexOf('data:')!==0)return;"
            + "e.preventDefault();e.stopPropagation();"
            + "var name=a.getAttribute('download')||'download';"
            + "fetch(href).then(function(r){return r.blob();}).then(function(blob){"
            + "var mime=blob.type||'application/octet-stream';"
            + "AndroidDownload.begin(name,mime);"
            + "var CH=262144;var off=0;"
            + "function next(){if(off>=blob.size){AndroidDownload.finish();return;}"
            + "blob.slice(off,off+CH).arrayBuffer().then(function(buf){"
            + "var bytes=new Uint8Array(buf);var bin='';"
            + "for(var i=0;i<bytes.length;i+=8192){bin+=String.fromCharCode.apply(null,bytes.subarray(i,i+8192));}"
            + "AndroidDownload.append(btoa(bin));off+=CH;next();"
            + "}).catch(function(err){AndroidDownload.abort(''+err);});}"
            + "next();"
            + "}).catch(function(err){AndroidDownload.abort(''+err);});"
            + "},true);})();";

    private WebView webView;
    private ValueCallback<Uri[]> fileChooserCallback;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        webView = new WebView(this);
        setContentView(webView);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowFileAccess(true);
        settings.setAllowContentAccess(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);

        webView.addJavascriptInterface(new DownloadBridge(), "AndroidDownload");
        webView.setDownloadListener(new PageDownloadListener());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                view.evaluateJavascript(DOWNLOAD_BRIDGE_JS, null);
            }
        });
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view,
                                             ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                if (fileChooserCallback != null) {
                    fileChooserCallback.onReceiveValue(null);
                }
                fileChooserCallback = callback;
                Intent intent = params.createIntent();
                if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) {
                    intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                }
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                try {
                    startActivityForResult(intent, FILE_CHOOSER_REQUEST);
                } catch (Exception e) {
                    fileChooserCallback = null;
                    callback.onReceiveValue(null);
                    toast("No file picker available");
                    return false;
                }
                return true;
            }
        });

        webView.loadUrl("file:///android_asset/index.html");
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != FILE_CHOOSER_REQUEST || fileChooserCallback == null) {
            return;
        }
        Uri[] result = null;
        if (resultCode == RESULT_OK && data != null) {
            ClipData clip = data.getClipData();
            if (clip != null && clip.getItemCount() > 0) {
                List<Uri> uris = new ArrayList<Uri>();
                for (int i = 0; i < clip.getItemCount(); i++) {
                    Uri uri = clip.getItemAt(i).getUri();
                    if (uri != null) {
                        uris.add(uri);
                    }
                }
                if (!uris.isEmpty()) {
                    result = uris.toArray(new Uri[0]);
                }
            } else if (data.getData() != null) {
                result = new Uri[]{data.getData()};
            }
        }
        fileChooserCallback.onReceiveValue(result);
        fileChooserCallback = null;
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else {
            super.onBackPressed();
        }
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    private void toast(final String message) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_LONG).show();
            }
        });
    }

    private static String sanitizeFileName(String name) {
        if (name == null || name.trim().isEmpty()) {
            return "download.bin";
        }
        String clean = name.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
        if (clean.isEmpty()) {
            return "download.bin";
        }
        if (clean.length() > 120) {
            clean = clean.substring(0, 120);
        }
        return clean;
    }

    private File uniqueFile(File dir, String name) {
        File file = new File(dir, name);
        if (!file.exists()) {
            return file;
        }
        String base = name;
        String ext = "";
        int dot = name.lastIndexOf('.');
        if (dot > 0) {
            base = name.substring(0, dot);
            ext = name.substring(dot);
        }
        for (int i = 1; i < 1000; i++) {
            File candidate = new File(dir, base + " (" + i + ")" + ext);
            if (!candidate.exists()) {
                return candidate;
            }
        }
        return file;
    }

    private void publishToDownloads(File tempFile, String fileName, String mimeType) {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                saveViaMediaStore(tempFile, fileName, mimeType);
            } else {
                saveLegacy(tempFile, fileName);
            }
            toast("Saved to Downloads: " + fileName);
        } catch (Exception e) {
            toast("Download failed: " + e.getMessage());
        } finally {
            if (tempFile != null && tempFile.exists()) {
                tempFile.delete();
            }
        }
    }

    private void saveViaMediaStore(File tempFile, String fileName, String mimeType) throws Exception {
        ContentResolver resolver = getContentResolver();
        ContentValues values = new ContentValues();
        values.put("display_name", fileName);
        values.put("mime_type", mimeType != null ? mimeType : "application/octet-stream");
        values.put("is_pending", 1);
        Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (uri == null) {
            throw new Exception("Could not create Downloads entry");
        }
        OutputStream out = resolver.openOutputStream(uri);
        if (out == null) {
            throw new Exception("Could not open Downloads entry");
        }
        copyFile(tempFile, out);
        out.close();
        values.clear();
        values.put("is_pending", 0);
        resolver.update(uri, values, null, null);
    }

    private void saveLegacy(File tempFile, String fileName) throws Exception {
        File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        if (dir == null || (!dir.exists() && !dir.mkdirs()) || !dir.canWrite()) {
            dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        }
        if (dir == null) {
            throw new Exception("Downloads folder unavailable");
        }
        if (!dir.exists()) {
            dir.mkdirs();
        }
        File dest = uniqueFile(dir, fileName);
        OutputStream out = new FileOutputStream(dest);
        copyFile(tempFile, out);
        out.close();
    }

    private void copyFile(File source, OutputStream out) throws Exception {
        InputStream in = new FileInputStream(source);
        byte[] buffer = new byte[65536];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
        in.close();
    }

    /** Bridge called from the injected download script. */
    public class DownloadBridge {
        private File tempFile;
        private FileOutputStream out;
        private String fileName;
        private String mimeType;

        @JavascriptInterface
        public synchronized void begin(String name, String mime) {
            abortQuietly();
            fileName = sanitizeFileName(name);
            mimeType = (mime != null && !mime.isEmpty()) ? mime : "application/octet-stream";
            try {
                File dir = new File(getCacheDir(), "downloads");
                if (!dir.exists()) {
                    dir.mkdirs();
                }
                tempFile = File.createTempFile("dl-", ".tmp", dir);
                out = new FileOutputStream(tempFile);
            } catch (Exception e) {
                toast("Download failed: " + e.getMessage());
                abortQuietly();
            }
        }

        @JavascriptInterface
        public synchronized void append(String base64Chunk) {
            if (out == null || base64Chunk == null) {
                return;
            }
            try {
                out.write(Base64.decode(base64Chunk, Base64.DEFAULT));
            } catch (Exception e) {
                toast("Download failed: " + e.getMessage());
                abortQuietly();
            }
        }

        @JavascriptInterface
        public synchronized void finish() {
            if (out == null || tempFile == null) {
                return;
            }
            try {
                out.flush();
                out.close();
            } catch (Exception e) {
                toast("Download failed: " + e.getMessage());
                abortQuietly();
                return;
            }
            File finished = tempFile;
            String name = fileName;
            String mime = mimeType;
            tempFile = null;
            out = null;
            publishToDownloads(finished, name, mime);
        }

        @JavascriptInterface
        public synchronized void abort(String message) {
            abortQuietly();
            toast("Download failed: " + message);
        }

        private void abortQuietly() {
            try {
                if (out != null) {
                    out.close();
                }
            } catch (Exception ignored) {
            }
            out = null;
            if (tempFile != null && tempFile.exists()) {
                tempFile.delete();
            }
            tempFile = null;
        }
    }

    /** Handles non-blob downloads (http/https/data) reported by WebView. */
    private class PageDownloadListener implements DownloadListener {
        @Override
        public void onDownloadStart(String url, String userAgent, String contentDisposition,
                                    String mimeType, long contentLength) {
            if (url == null) {
                return;
            }
            if (url.startsWith("data:")) {
                saveDataUrl(url, contentDisposition, mimeType);
                return;
            }
            if (url.startsWith("blob:")) {
                // Blob downloads are handled by the injected bridge script.
                return;
            }
            try {
                String fileName = sanitizeFileName(
                        URLUtil.guessFileName(url, contentDisposition, mimeType));
                DownloadManager manager =
                        (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
                DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
                request.setMimeType(mimeType);
                request.addRequestHeader("User-Agent", userAgent);
                request.setTitle(fileName);
                request.setNotificationVisibility(
                        DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                request.setDestinationInExternalPublicDir(
                        Environment.DIRECTORY_DOWNLOADS, fileName);
                manager.enqueue(request);
                toast("Downloading: " + fileName);
            } catch (Exception e) {
                toast("Download failed: " + e.getMessage());
            }
        }

        private void saveDataUrl(String url, String contentDisposition, String mimeType) {
            try {
                int comma = url.indexOf(',');
                if (comma < 0) {
                    throw new Exception("Invalid data URL");
                }
                String header = url.substring(5, comma);
                String payload = url.substring(comma + 1);
                String mime = mimeType;
                if (mime == null || mime.isEmpty()) {
                    mime = header.split(";")[0];
                }
                byte[] bytes;
                if (header.contains("base64")) {
                    bytes = Base64.decode(payload, Base64.DEFAULT);
                } else {
                    bytes = Uri.decode(payload).getBytes("UTF-8");
                }
                String fileName = sanitizeFileName(
                        URLUtil.guessFileName(url, contentDisposition, mime));
                File dir = new File(getCacheDir(), "downloads");
                if (!dir.exists()) {
                    dir.mkdirs();
                }
                File temp = File.createTempFile("dl-", ".tmp", dir);
                FileOutputStream fos = new FileOutputStream(temp);
                fos.write(bytes);
                fos.close();
                publishToDownloads(temp, fileName, mime);
            } catch (Exception e) {
                toast("Download failed: " + e.getMessage());
            }
        }
    }
}

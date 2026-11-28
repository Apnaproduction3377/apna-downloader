package com.apna.gallery;

import android.Manifest;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;
import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/**
 * Saves a downloaded video/audio file straight into the Android Gallery
 * using MediaStore, so it shows up in Photos/Gallery with zero extra taps.
 *
 * API 29+: MediaStore insert with RELATIVE_PATH - no permission needed for
 * the app's own inserts. API <29: WRITE_EXTERNAL_STORAGE is requested
 * through Capacitor's permission flow, then the file is written to the
 * public DCIM/Music folder and media-scanned.
 *
 * Any failure rejects the call and the web app falls back to the normal
 * in-app browser download. This plugin never crashes the app.
 */
@CapacitorPlugin(
    name = "ApnaGallery",
    permissions = {
        @Permission(strings = { Manifest.permission.WRITE_EXTERNAL_STORAGE }, alias = "storage")
    }
)
public class ApnaGalleryPlugin extends Plugin {

    @PluginMethod
    public void saveToGallery(PluginCall call) {
        String url = call.getString("url");
        if (url == null || url.isEmpty()) {
            call.reject("No URL provided");
            return;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            if (getPermissionState("storage") != PermissionState.GRANTED) {
                requestPermissionForAlias("storage", call, "onStoragePermission");
                return;
            }
        }
        runSave(call);
    }

    @PermissionCallback
    private void onStoragePermission(PluginCall call) {
        if (getPermissionState("storage") == PermissionState.GRANTED) {
            runSave(call);
        } else {
            call.reject("Storage permission denied");
        }
    }

    private void runSave(final PluginCall call) {
        final String url = call.getString("url");
        final String filename = call.getString("filename", "video.mp4");
        new Thread(() -> {
            try {
                String savedName = saveFile(url, filename);
                JSObject ret = new JSObject();
                ret.put("saved", true);
                ret.put("displayName", savedName);
                call.resolve(ret);
            } catch (Exception e) {
                call.reject(e.getMessage() != null ? e.getMessage() : "Save failed");
            }
        }).start();
    }

    private String saveFile(String urlStr, String filename) throws Exception {
        String lower = filename.toLowerCase(Locale.ROOT);
        boolean isAudio = lower.endsWith(".mp3") || lower.endsWith(".m4a");
        String mime = mimeFor(filename);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentResolver resolver = getContext().getContentResolver();
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, filename);
            values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            values.put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                isAudio ? "Music/APNA Downloader" : "DCIM/APNA Downloader"
            );
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            Uri uri = resolver.insert(
                isAudio
                    ? MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                    : MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                values
            );
            if (uri == null) {
                throw new Exception("Could not create gallery entry");
            }
            try (OutputStream out = resolver.openOutputStream(uri)) {
                if (out == null) {
                    throw new Exception("Could not open gallery file");
                }
                downloadTo(urlStr, out);
            } catch (Exception e) {
                try {
                    resolver.delete(uri, null, null);
                } catch (Exception ignored) {
                    // Best-effort cleanup of the half-written entry.
                }
                throw e;
            }
            values.clear();
            values.put(MediaStore.MediaColumns.IS_PENDING, 0);
            resolver.update(uri, values, null, null);
            return filename;
        } else {
            File dir = new File(
                Environment.getExternalStoragePublicDirectory(
                    isAudio ? Environment.DIRECTORY_MUSIC : Environment.DIRECTORY_DCIM
                ),
                "APNA Downloader"
            );
            if (!dir.exists() && !dir.mkdirs()) {
                throw new Exception("Could not create gallery folder");
            }
            File file = new File(dir, filename);
            try (OutputStream out = new FileOutputStream(file)) {
                downloadTo(urlStr, out);
            }
            MediaScannerConnection.scanFile(
                getContext(),
                new String[] { file.getAbsolutePath() },
                new String[] { mime },
                null
            );
            return filename;
        }
    }

    private void downloadTo(String urlStr, OutputStream out) throws Exception {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(15000);
            conn.setReadTimeout(60000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "APNA Downloader/1.0");
            conn.connect();
            int code = conn.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new Exception("Download failed (HTTP " + code + ")");
            }
            try (InputStream in = new BufferedInputStream(conn.getInputStream())) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                }
            }
            out.flush();
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private String mimeFor(String filename) {
        String lower = filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".mp4")) return "video/mp4";
        if (lower.endsWith(".webm")) return "video/webm";
        if (lower.endsWith(".mov")) return "video/quicktime";
        if (lower.endsWith(".mp3")) return "audio/mpeg";
        if (lower.endsWith(".m4a")) return "audio/mp4";
        return "video/mp4";
    }
}

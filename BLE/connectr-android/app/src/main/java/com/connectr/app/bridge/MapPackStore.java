package com.connectr.app.bridge;

import android.content.Context;
import android.os.SystemClock;
import android.webkit.WebResourceResponse;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Offline map packs (.pmtiles) on device storage + a Range-capable responder for the WebView.
 * Files live in Android/data/com.connectr.app/files/maps/ (also easy to side-load with adb during development).
 * React reads them at  https://appassets.androidplatform.net/maps/<name>  (PMTiles needs HTTP Range requests,
 * which WebViewAssetLoader's asset handler does not support - hence this class).
 */
public final class MapPackStore {
    public interface Events { void emit(String type, String json); }

    private final File dir;
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    public MapPackStore(Context c) {
        File base = c.getExternalFilesDir("maps");
        if (base == null) base = new File(c.getFilesDir(), "maps");
        base.mkdirs();
        dir = base;
    }

    public static boolean validName(String n) { return n != null && n.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,99}"); }

    public String listJson() {
        JSONArray a = new JSONArray();
        File[] files = dir.listFiles();
        if (files != null) for (File f : files) {
            if (!f.isFile() || f.getName().endsWith(".part")) continue;
            try { a.put(new JSONObject().put("name", f.getName()).put("size", f.length()).put("modified", f.lastModified())); }
            catch (Exception ignored) { }
        }
        return a.toString();
    }

    public boolean delete(String name) { return validName(name) && new File(dir, name).delete(); }

    /** Downloads a pack on a background thread; emits mapProgress / mapDone events. sha256 may be null/empty. */
    public void download(final String url, final String name, final String sha256, final Events ev) {
        io.execute(() -> {
            File part = new File(dir, name + ".part"), out = new File(dir, name);
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                c.setConnectTimeout(15_000); c.setReadTimeout(30_000);
                if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode());
                long total = c.getContentLengthLong();
                MessageDigest md = MessageDigest.getInstance("SHA-256");
                try (InputStream in = c.getInputStream(); FileOutputStream os = new FileOutputStream(part)) {
                    byte[] buf = new byte[64 * 1024];
                    long done = 0, last = 0; int n;
                    while ((n = in.read(buf)) > 0) {
                        os.write(buf, 0, n); md.update(buf, 0, n); done += n;
                        long now = SystemClock.elapsedRealtime();
                        if (now - last > 300) {
                            last = now;
                            ev.emit("mapProgress", new JSONObject().put("name", name).put("bytes", done).put("total", total).toString());
                        }
                    }
                }
                StringBuilder hex = new StringBuilder();
                for (byte b : md.digest()) hex.append(String.format("%02x", b));
                if (sha256 != null && !sha256.isEmpty() && !sha256.equalsIgnoreCase(hex.toString())) throw new IOException("CHECKSUM_MISMATCH");
                if (out.exists()) out.delete();
                if (!part.renameTo(out)) throw new IOException("RENAME_FAILED");
                ev.emit("mapDone", new JSONObject().put("name", name).put("ok", true).put("size", out.length()).toString());
            } catch (Exception e) {
                part.delete();
                try { ev.emit("mapDone", new JSONObject().put("name", name).put("ok", false).put("error", String.valueOf(e.getMessage())).toString()); }
                catch (Exception ignored) { }
            }
        });
    }

    public WebResourceResponse serve(String name, String range) {
        if (!validName(name)) return status(400, "Bad Request");
        File f = new File(dir, name);
        if (!f.isFile()) return status(404, "Not Found");
        long len = f.length(), start = 0, end = len - 1;
        boolean partial = false;
        if (range != null && range.startsWith("bytes=")) {
            try {
                String spec = range.substring(6).split(",")[0].trim();
                int dash = spec.indexOf('-');
                String a = spec.substring(0, dash), b = spec.substring(dash + 1);
                if (a.isEmpty()) start = Math.max(0, len - Long.parseLong(b));
                else { start = Long.parseLong(a); if (!b.isEmpty()) end = Math.min(Long.parseLong(b), len - 1); }
                if (start > end || start >= len) return status(416, "Range Not Satisfiable");
                partial = true;
            } catch (Exception e) { return status(416, "Range Not Satisfiable"); }
        }
        try {
            Map<String, String> h = new HashMap<>();
            h.put("Accept-Ranges", "bytes");
            h.put("Content-Length", String.valueOf(end - start + 1));
            if (partial) h.put("Content-Range", "bytes " + start + "-" + end + "/" + len);
            return new WebResourceResponse("application/octet-stream", null, partial ? 206 : 200,
                    partial ? "Partial Content" : "OK", h, new BoundedFileStream(f, start, end - start + 1));
        } catch (IOException e) { return status(500, "Error"); }
    }

    private static WebResourceResponse status(int code, String text) {
        return new WebResourceResponse("text/plain", "utf-8", code, text, new HashMap<String, String>(), new ByteArrayInputStream(new byte[0]));
    }

    private static final class BoundedFileStream extends InputStream {
        private final FileInputStream in; private long remaining;
        BoundedFileStream(File f, long start, long length) throws IOException {
            in = new FileInputStream(f); in.getChannel().position(start); remaining = length;
        }
        @Override public int read() throws IOException {
            if (remaining <= 0) return -1;
            int b = in.read(); if (b >= 0) remaining--; return b;
        }
        @Override public int read(byte[] b, int off, int len) throws IOException {
            if (remaining <= 0) return -1;
            int n = in.read(b, off, (int) Math.min(len, remaining));
            if (n > 0) remaining -= n;
            return n;
        }
        @Override public void close() throws IOException { in.close(); }
    }
}

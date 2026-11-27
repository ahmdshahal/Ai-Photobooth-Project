package com.pv.androidfacefusion;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.print.PrintHelper;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Handles printing the photobooth result.
 *
 * Two modes:
 *  - NATIVE_ANDROID : Android system print dialog (PrintHelper).
 *  - PC_BRIDGE      : POST the JPEG to the Windows "MealBuilderPrintBridge" (Program.cs),
 *                     which sends it to the DNP RX1 HS through the Windows driver.
 *
 * This is the Java port of the Unity PrintManager.cs.
 */
public class PrintManager {

    private static final String TAG = "PrintManager";

    public enum Method { NATIVE_ANDROID, PC_BRIDGE }

    public interface Callback {
        void onSuccess();
        void onError(String message);
    }

    // Same prefs file as MainActivity's admin settings
    private static final String PREFS_NAME = "AdminPrefs";
    private static final String KEY_PRINT_METHOD = "print_method";
    private static final String KEY_PC_BRIDGE_URL = "pc_bridge_url";

    public static final String DEFAULT_PC_BRIDGE_URL = "http://192.168.1.100:5000/print";

    // DNP RX1 HS 4x6" (s4x6) @ 300 dpi. For 5x7 use 1500x2100, for 6x8 use 1800x2400.
    // NOTE: must match the paper size selected in the DNP driver on the Windows PC.
    private static final int PAPER_WIDTH_PX = 1200;
    private static final int PAPER_HEIGHT_PX = 1800;

    // false = fit whole image (white margins if aspect ratio differs, no distortion)
    // true  = fill paper (center-crop, no margins)
    private static final boolean FILL_PAPER = false;

    private static final int JPEG_QUALITY = 95;
    private static final int CONNECT_TIMEOUT_MS = 5_000;
    private static final int READ_TIMEOUT_MS = 20_000;

    private final SharedPreferences prefs;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AtomicBoolean isPrinting = new AtomicBoolean(false);

    public PrintManager(Context context) {
        this.prefs = context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    // ---------------------------------------------------------------- settings

    public Method getMethod() {
        String name = prefs.getString(KEY_PRINT_METHOD, Method.PC_BRIDGE.name());
        try {
            return Method.valueOf(name);
        } catch (IllegalArgumentException e) {
            return Method.PC_BRIDGE;
        }
    }

    public void setMethod(Method method) {
        prefs.edit().putString(KEY_PRINT_METHOD, method.name()).apply();
    }

    public String getBridgeUrl() {
        return prefs.getString(KEY_PC_BRIDGE_URL, DEFAULT_PC_BRIDGE_URL);
    }

    public void setBridgeUrl(String url) {
        prefs.edit().putString(KEY_PC_BRIDGE_URL, normalizeUrl(url)).apply();
    }

    /** "192.168.1.5" -> "http://192.168.1.5:5000/print"; adds scheme/port/path when missing. */
    public static String normalizeUrl(String raw) {
        String url = raw == null ? "" : raw.trim();
        if (url.isEmpty()) return DEFAULT_PC_BRIDGE_URL;
        if (!url.startsWith("http://") && !url.startsWith("https://")) url = "http://" + url;
        String afterScheme = url.substring(url.indexOf("://") + 3);
        if (!afterScheme.contains("/")) {
            if (!afterScheme.contains(":")) url += ":5000";
            url += "/print";
        }
        return url;
    }

    // ---------------------------------------------------------------- print

    /**
     * Print a bitmap with the currently selected method.
     * Callbacks are always delivered on the main thread.
     */
    public void print(Activity activity, Bitmap source, Callback callback) {
        if (source == null || source.isRecycled()) {
            if (callback != null) callback.onError("No image to print.");
            return;
        }

        if (!isPrinting.compareAndSet(false, true)) {
            Log.w(TAG, "Print request ignored: a print is already in progress.");
            if (callback != null) callback.onError("A print is already in progress.");
            return;
        }

        if (getMethod() == Method.NATIVE_ANDROID) {
            try {
                PrintHelper helper = new PrintHelper(activity);
                helper.setScaleMode(PrintHelper.SCALE_MODE_FIT);
                helper.printBitmap("PhotoBooth_Result", source);
                isPrinting.set(false);
                if (callback != null) callback.onSuccess();
            } catch (Exception e) {
                isPrinting.set(false);
                if (callback != null) callback.onError("Native print failed: " + e.getMessage());
            }
            return;
        }

        // PC bridge: scale to paper size on the caller thread so the source can be safely
        // recycled by the UI afterwards, then compress + upload in the background.
        final String url = getBridgeUrl();
        final Bitmap paper;
        try {
            paper = prepareForPaper(source);
        } catch (Throwable t) {
            isPrinting.set(false);
            if (callback != null) callback.onError("Failed to prepare image: " + t.getMessage());
            return;
        }

        executor.execute(() -> {
            String error = null;
            try {
                ByteArrayOutputStream bos = new ByteArrayOutputStream(1024 * 1024);
                paper.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, bos);
                postToBridge(url, bos.toByteArray());
            } catch (Exception e) {
                Log.e(TAG, "PC bridge print failed", e);
                error = describe(e, url);
            } finally {
                paper.recycle();
                isPrinting.set(false);
            }

            final String finalError = error;
            mainHandler.post(() -> {
                if (callback == null) return;
                if (finalError == null) callback.onSuccess();
                else callback.onError(finalError);
            });
        });
    }

    private void postToBridge(String urlString, byte[] jpegBytes) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlString).openConnection();
        try {
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
            conn.setReadTimeout(READ_TIMEOUT_MS);
            conn.setRequestProperty("Content-Type", "image/jpeg");
            conn.setFixedLengthStreamingMode(jpegBytes.length);

            try (OutputStream out = conn.getOutputStream()) {
                out.write(jpegBytes);
            }

            int code = conn.getResponseCode();
            if (code != HttpURLConnection.HTTP_OK) {
                throw new Exception("Bridge returned HTTP " + code + ": " + readBody(conn.getErrorStream()));
            }
            Log.d(TAG, "Bridge response: " + readBody(conn.getInputStream()));
        } finally {
            conn.disconnect();
        }
    }

    /**
     * Checks whether the bridge is reachable. Program.cs only answers POST /print, so any HTTP
     * response (even 404 for GET) means the server is up.
     */
    public void testConnection(String rawUrl, Callback callback) {
        final String url = normalizeUrl(rawUrl);
        executor.execute(() -> {
            String error = null;
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setRequestMethod("GET");
                conn.setConnectTimeout(CONNECT_TIMEOUT_MS);
                conn.setReadTimeout(CONNECT_TIMEOUT_MS);
                conn.getResponseCode(); // any response = reachable
            } catch (Exception e) {
                error = describe(e, url);
            } finally {
                if (conn != null) conn.disconnect();
            }

            final String finalError = error;
            mainHandler.post(() -> {
                if (callback == null) return;
                if (finalError == null) callback.onSuccess();
                else callback.onError(finalError);
            });
        });
    }

    // ---------------------------------------------------------------- helpers

    /** Renders the bitmap onto a portrait PAPER_WIDTH x PAPER_HEIGHT canvas without distortion. */
    private static Bitmap prepareForPaper(Bitmap src) {
        Bitmap work = src;
        boolean rotated = false;

        // Program.cs prints in portrait, so rotate landscape images to use the paper properly.
        if (src.getWidth() > src.getHeight()) {
            Matrix m = new Matrix();
            m.postRotate(90);
            work = Bitmap.createBitmap(src, 0, 0, src.getWidth(), src.getHeight(), m, true);
            rotated = true;
        }

        Bitmap out = Bitmap.createBitmap(PAPER_WIDTH_PX, PAPER_HEIGHT_PX, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        canvas.drawColor(Color.WHITE);

        float scaleX = (float) PAPER_WIDTH_PX / work.getWidth();
        float scaleY = (float) PAPER_HEIGHT_PX / work.getHeight();
        float scale = FILL_PAPER ? Math.max(scaleX, scaleY) : Math.min(scaleX, scaleY);

        float w = work.getWidth() * scale;
        float h = work.getHeight() * scale;
        float left = (PAPER_WIDTH_PX - w) / 2f;
        float top = (PAPER_HEIGHT_PX - h) / 2f;

        Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        canvas.drawBitmap(work, null, new RectF(left, top, left + w, top + h), paint);

        if (rotated) work.recycle();
        return out;
    }

    private static String readBody(InputStream is) {
        if (is == null) return "";
        try (InputStream in = is; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[1024];
            int n;
            while ((n = in.read(buf)) != -1) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    private static String describe(Exception e, String url) {
        if (e instanceof java.net.SocketTimeoutException) {
            return "Timeout connecting to print bridge (" + url + "). Check the PC is on and on the same Wi-Fi.";
        }
        if (e instanceof java.net.ConnectException || e instanceof java.net.UnknownHostException) {
            return "Cannot reach print bridge (" + url + "). Check IP, port 5000 firewall, and that the bridge is running.";
        }
        return e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
    }
}
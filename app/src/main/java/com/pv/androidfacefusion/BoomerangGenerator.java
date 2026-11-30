package com.pv.androidfacefusion;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.arthenica.ffmpegkit.FFmpegKit;
import com.arthenica.ffmpegkit.ReturnCode;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;

/**
 * Builds a looping "boomerang" MP4 (forward + backward, repeated) from a list of photos using FFmpegKit.
 * All callbacks are delivered on the main thread.
 */
public class BoomerangGenerator {

    public interface Callback {
        void onSuccess(File videoFile);
        void onError(String message);
    }

    private static final String TAG = "BoomerangGenerator";

    private static final int LOOP_COUNT = 3;
    private static final int FRAME_RATE = 3;
    private static final int MAX_FRAME_SIZE = 1080;
    private static final int JPEG_QUALITY = 85;

    private final Context context;
    private final ExecutorService executor;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    public BoomerangGenerator(Context context, ExecutorService executor) {
        this.context = context.getApplicationContext();
        this.executor = executor;
    }

    public void generate(List<Bitmap> photos, Callback callback) {
        if (photos == null || photos.size() < 2) {
            postError(callback, "At least 2 photos are required.");
            return;
        }

        // Copy the list so the caller can reset/clear its own list while we are rendering
        final List<Bitmap> source = new ArrayList<>(photos);

        try {
            executor.execute(() -> render(source, callback));
        } catch (RejectedExecutionException e) {
            postError(callback, "Boomerang could not be started.");
        }
    }

    private void render(List<Bitmap> source, Callback callback) {
        try {
            File framesDir = new File(context.getCacheDir(), "boomerang_frames");
            if (!framesDir.exists()) framesDir.mkdirs();

            File[] oldFiles = framesDir.listFiles();
            if (oldFiles != null) {
                for (File f : oldFiles) f.delete();
            }

            // Compress each unique photo only once
            List<byte[]> jpegs = new ArrayList<>();
            for (Bitmap photo : source) {
                jpegs.add(toJpeg(photo));
            }

            // 0,1,2,...,n-1,n-2,...,1 (repeat)
            List<Integer> pattern = new ArrayList<>();
            for (int i = 0; i < source.size(); i++) pattern.add(i);
            for (int i = source.size() - 2; i > 0; i--) pattern.add(i);

            int frameNumber = 1;
            for (int loop = 0; loop < LOOP_COUNT; loop++) {
                for (int index : pattern) {
                    File frame = new File(framesDir, String.format(Locale.US, "frame_%03d.jpg", frameNumber++));
                    try (FileOutputStream fos = new FileOutputStream(frame)) {
                        fos.write(jpegs.get(index));
                    }
                }
            }

            File outputDir = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES);
            if (outputDir == null) outputDir = context.getFilesDir();
            if (!outputDir.exists()) outputDir.mkdirs();

            final File outputFile = new File(outputDir, "Boomerang_" + System.currentTimeMillis() + ".mp4");
            String framesPattern = new File(framesDir, "frame_%03d.jpg").getAbsolutePath();

            String command = String.format(Locale.US,
                    "-framerate %d -i %s -vf \"scale=%d:-2\" -c:v libx264 -pix_fmt yuv420p -preset ultrafast %s",
                    FRAME_RATE, framesPattern, MAX_FRAME_SIZE, outputFile.getAbsolutePath());

            FFmpegKit.executeAsync(command, session -> {
                if (ReturnCode.isSuccess(session.getReturnCode())) {
                    mainHandler.post(() -> {
                        if (callback != null) callback.onSuccess(outputFile);
                    });
                } else {
                    Log.e(TAG, "FFmpeg failed: " + session.getFailStackTrace());
                    postError(callback, "Failed to generate Boomerang.");
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "Boomerang render error", e);
            postError(callback, "Error Boomerang: " + e.getMessage());
        }
    }

    private static byte[] toJpeg(Bitmap original) {
        Bitmap frame = original;
        boolean resized = false;
        if (frame.getWidth() > MAX_FRAME_SIZE || frame.getHeight() > MAX_FRAME_SIZE) {
            frame = ImageUtils.resizeImage(frame, MAX_FRAME_SIZE);
            resized = frame != original;
        }

        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        frame.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, bos);

        if (resized) frame.recycle();
        return bos.toByteArray();
    }

    private void postError(Callback callback, String message) {
        mainHandler.post(() -> {
            if (callback != null) callback.onError(message);
        });
    }
}
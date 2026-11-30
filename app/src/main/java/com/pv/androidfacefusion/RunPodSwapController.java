package com.pv.androidfacefusion;

import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Online (RunPod) face swap: submits a job, polls its status, and returns the result bitmap.
 * All Listener callbacks are delivered on the main thread, and exactly one of
 * onCompleted / onError is called per start().
 */
public class RunPodSwapController {

    public interface Listener {
        /** The job was accepted by the server (good moment to show the "processing" animation). */
        void onJobStarted();

        void onCompleted(Bitmap result);

        void onError(String message);
    }

    private static final String TAG = "RunPod";

    private static final String AUTH_HEADER = "Bearer " + BuildConfig.RUNPOD_API_KEY;
    private static final String ENDPOINT_ID = BuildConfig.RUNPOD_ENDPOINT_ID;

    private static final int MAX_POLL_ATTEMPTS = 150;
    private static final long POLL_INTERVAL_MS = 2000;
    private static final int MAX_SOURCE_SIZE = 1024;

    private final ExecutorService executor;
    private final Listener listener;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private Runnable pollRunnable;
    private Call<RunPodModels.Response> currentCall;
    private int pollCount;
    private volatile boolean active;

    public RunPodSwapController(ExecutorService executor, Listener listener) {
        this.executor = executor;
        this.listener = listener;
    }

    public boolean isActive() {
        return active;
    }

    public void start(Bitmap source, Bitmap target) {
        cancel();
        active = true;

        try {
            executor.execute(() -> submit(source, target));
        } catch (RejectedExecutionException e) {
            fail("Face swap could not be started.");
        }
    }

    /** Stops polling and ignores any response still in flight. No listener callback is fired. */
    public void cancel() {
        active = false;
        stopPolling();
        if (currentCall != null) {
            currentCall.cancel();
            currentCall = null;
        }
    }

    // ------------------------------------------------------------ submit job

    private void submit(Bitmap source, Bitmap target) {
        try {
            Bitmap processedSource = source;
            if (processedSource.getWidth() > MAX_SOURCE_SIZE || processedSource.getHeight() > MAX_SOURCE_SIZE) {
                processedSource = ImageUtils.resizeImage(processedSource, MAX_SOURCE_SIZE);
            }

            String targetBase64 = ImageUtils.bitmapToBase64(target);
            String sourceBase64 = ImageUtils.bitmapToBase64(processedSource);

            RunPodModels.Request request = new RunPodModels.Request(sourceBase64, targetBase64);

            Call<RunPodModels.Response> call = ApiClient.getRunPodApi().startJob(ENDPOINT_ID, AUTH_HEADER, request);
            currentCall = call;
            call.enqueue(new Callback<RunPodModels.Response>() {
                @Override
                public void onResponse(Call<RunPodModels.Response> call, Response<RunPodModels.Response> response) {
                    if (!active) return;

                    if (!response.isSuccessful() || response.body() == null) {
                        fail("Error Server: " + response.code());
                        return;
                    }

                    String jobId = response.body().id;
                    if (jobId == null || jobId.isEmpty()) {
                        fail("Failed get Job ID");
                        return;
                    }

                    Log.i(TAG, "Job started, ID: " + jobId);
                    mainHandler.post(() -> {
                        if (!active) return;
                        listener.onJobStarted();
                        startPolling(jobId);
                    });
                }

                @Override
                public void onFailure(Call<RunPodModels.Response> call, Throwable t) {
                    if (call.isCanceled()) return;
                    fail("Connection Failed: " + t.getMessage());
                }
            });
        } catch (Exception e) {
            Log.e(TAG, "Submit error", e);
            fail("There's an error while processing: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------ polling (every 2 seconds)

    private void startPolling(String jobId) {
        pollCount = 0;

        pollRunnable = new Runnable() {
            @Override
            public void run() {
                if (!active) return;

                pollCount++;
                if (pollCount > MAX_POLL_ATTEMPTS) {
                    Log.d(TAG, "Process takes too long");
                    fail("The process takes too long (Timeout)");
                    return;
                }

                Call<RunPodModels.Response> call = ApiClient.getRunPodApi().checkStatus(ENDPOINT_ID, jobId, AUTH_HEADER);
                currentCall = call;
                call.enqueue(new Callback<RunPodModels.Response>() {
                    @Override
                    public void onResponse(Call<RunPodModels.Response> call, Response<RunPodModels.Response> response) {
                        if (!active) return;
                        handleStatus(response);
                    }

                    @Override
                    public void onFailure(Call<RunPodModels.Response> call, Throwable t) {
                        if (call.isCanceled()) return;
                        // Temporary network error: try again until timeout
                        Log.e(TAG, "Network failure while polling: " + t.getMessage());
                        scheduleNextPoll();
                    }
                });
            }
        };

        mainHandler.post(pollRunnable);
    }

    private void handleStatus(Response<RunPodModels.Response> response) {
        if (!response.isSuccessful() || response.body() == null) {
            Log.e(TAG, "Status error: " + response.code() + " - " + response.message());
            fail("Check Status Error: " + response.code());
            return;
        }

        RunPodModels.Response body = response.body();
        String status = body.status;

        if ("COMPLETED".equalsIgnoreCase(status)) {
            stopPolling();
            if (body.output == null || body.output.image == null) {
                fail("The server returned no image.");
                return;
            }
            decodeResult(body.output.image);

        } else if ("FAILED".equalsIgnoreCase(status) || "CANCELLED".equalsIgnoreCase(status)) {
            String error = (body.output != null && body.output.error != null)
                    ? body.output.error : "Failed to process";
            Log.e(TAG, "Face swap online failed: " + error);
            fail("Face swap online failed: " + error);

        } else {
            // IN_QUEUE or IN_PROGRESS
            Log.i(TAG, "Face swap in progress (" + status + ")");
            scheduleNextPoll();
        }
    }

    private void decodeResult(String base64Image) {
        try {
            // Decoding a large Base64 JPEG is heavy, keep it off the main thread
            executor.execute(() -> {
                Bitmap result = null;
                try {
                    result = ImageUtils.base64ToBitmap(base64Image);
                } catch (Exception e) {
                    Log.e(TAG, "Decode result failed", e);
                }

                final Bitmap decoded = result;
                mainHandler.post(() -> {
                    if (!active) return;
                    if (decoded == null) {
                        fail("Failed to decode the result image.");
                        return;
                    }
                    active = false;
                    Log.i(TAG, "Face swap completed!");
                    listener.onCompleted(decoded);
                });
            });
        } catch (RejectedExecutionException e) {
            fail("Failed to decode the result image.");
        }
    }

    private void scheduleNextPoll() {
        if (active && pollRunnable != null) {
            mainHandler.postDelayed(pollRunnable, POLL_INTERVAL_MS);
        }
    }

    private void stopPolling() {
        if (pollRunnable != null) {
            mainHandler.removeCallbacks(pollRunnable);
        }
    }

    private void fail(String message) {
        mainHandler.post(() -> {
            if (!active) return;
            active = false;
            stopPolling();
            listener.onError(message);
        });
    }
}
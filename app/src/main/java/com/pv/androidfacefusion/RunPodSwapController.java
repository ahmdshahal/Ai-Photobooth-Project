package com.pv.androidfacefusion;

import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Online (RunPod) face swap.
 *
 * start()      : swap one photo.
 * startBatch() : swap N photos (each with its own template). All N jobs are submitted at once and
 *                polled independently, so the total time is roughly that of the slowest job, not the sum.
 *
 * All Listener callbacks are delivered on the main thread. Exactly one of onCompleted / onError
 * is called per start; if any single job fails the whole batch fails and the rest are cancelled.
 * Results are returned in the same order as the input photos.
 */
public class RunPodSwapController {

    public interface Listener {
        /** The first job was accepted by the server (good moment to show the "processing" animation). */
        void onJobStarted();

        /** One swapped bitmap per input photo, same order as the input. */
        void onCompleted(List<Bitmap> results);

        /**
         * @param photoIndex index (in the batch) of the photo that failed, or -1 when the failure
         *                   is not tied to one photo (e.g. the batch could not be started)
         */
        void onError(String message, int photoIndex);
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

    private final List<Job> jobs = new ArrayList<>();
    private Bitmap[] results;
    private int total;
    private int doneCount;
    private boolean startedNotified;

    private volatile boolean active;
    private volatile int session;

    public RunPodSwapController(ExecutorService executor, Listener listener) {
        this.executor = executor;
        this.listener = listener;
    }

    public boolean isActive() {
        return active;
    }

    public void start(Bitmap source, Bitmap target) {
        startBatch(Collections.singletonList(source), Collections.singletonList(target));
    }

    public void startBatch(List<Bitmap> sources, List<Bitmap> targets) {
        cancel();

        if (sources == null || targets == null || sources.isEmpty() || sources.size() != targets.size()) {
            mainHandler.post(() -> listener.onError("Photo or template data is invalid.", -1));
            return;
        }

        final int mySession = ++session;
        final List<Bitmap> src = new ArrayList<>(sources);
        final List<Bitmap> tgt = new ArrayList<>(targets);

        total = src.size();
        results = new Bitmap[total];
        doneCount = 0;
        startedNotified = false;
        active = true;

        for (int i = 0; i < total; i++) {
            final Job job = new Job(i, mySession);
            final Bitmap s = src.get(i);
            final Bitmap t = tgt.get(i);
            jobs.add(job);

            try {
                executor.execute(() -> job.submit(s, t));
            } catch (RejectedExecutionException e) {
                fail(mySession, -1, "Face swap could not be started.");
                return;
            }
        }
    }

    /** Stops all polling and ignores any response still in flight. No listener callback is fired. */
    public void cancel() {
        active = false;
        for (Job job : new ArrayList<>(jobs)) job.cancel();
        jobs.clear();
    }

    // ------------------------------------------------------------ batch bookkeeping (main thread)

    private void onJobAccepted(int mySession) {
        if (mySession != session || !active || startedNotified) return;
        startedNotified = true;
        listener.onJobStarted();
    }

    private void onJobDone(int mySession, int index, Bitmap bitmap) {
        if (mySession != session || !active) return;

        results[index] = bitmap;
        doneCount++;
        Log.i(TAG, "Photo " + (index + 1) + "/" + total + " done");

        if (doneCount == total) {
            active = false;
            List<Bitmap> out = new ArrayList<>(total);
            Collections.addAll(out, results);
            jobs.clear();
            Log.i(TAG, "Face swap completed!");
            listener.onCompleted(out);
        }
    }

    private void fail(int mySession, int photoIndex, String message) {
        mainHandler.post(() -> {
            if (mySession != session || !active) return;
            cancel();
            listener.onError(message, photoIndex);
        });
    }

    // ------------------------------------------------------------ one job

    private class Job {
        private final int index;
        private final int mySession;

        private Runnable pollRunnable;
        private Call<RunPodModels.Response> currentCall;
        private int pollCount;
        private volatile boolean cancelled;

        Job(int index, int mySession) {
            this.index = index;
            this.mySession = mySession;
        }

        private boolean isLive() {
            return !cancelled && active && mySession == session;
        }

        private String label(String message) {
            return total > 1 ? "Photo " + (index + 1) + ": " + message : message;
        }

        private void failJob(String message) {
            fail(mySession, index, label(message));
        }

        void cancel() {
            cancelled = true;
            if (pollRunnable != null) mainHandler.removeCallbacks(pollRunnable);
            if (currentCall != null) currentCall.cancel();
        }

        // ---- submit (background thread)

        void submit(Bitmap source, Bitmap target) {
            if (!isLive()) return;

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
                        if (!isLive()) return;

                        if (!response.isSuccessful() || response.body() == null) {
                            failJob("Error Server: " + response.code());
                            return;
                        }

                        String jobId = response.body().id;
                        if (jobId == null || jobId.isEmpty()) {
                            failJob("Failed get Job ID");
                            return;
                        }

                        Log.i(TAG, "Job " + (index + 1) + " started, ID: " + jobId);
                        mainHandler.post(() -> {
                            if (!isLive()) return;
                            onJobAccepted(mySession);
                            startPolling(jobId);
                        });
                    }

                    @Override
                    public void onFailure(Call<RunPodModels.Response> call, Throwable t) {
                        if (call.isCanceled() || !isLive()) return;
                        failJob("Connection Failed: " + t.getMessage());
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Submit error", e);
                failJob("There's an error while processing: " + e.getMessage());
            }
        }

        // ---- polling (main thread, every 2 seconds)

        void startPolling(String jobId) {
            pollCount = 0;

            pollRunnable = new Runnable() {
                @Override
                public void run() {
                    if (!isLive()) return;

                    pollCount++;
                    if (pollCount > MAX_POLL_ATTEMPTS) {
                        Log.d(TAG, "Process takes too long");
                        failJob("The process takes too long (Timeout)");
                        return;
                    }

                    Call<RunPodModels.Response> call =
                            ApiClient.getRunPodApi().checkStatus(ENDPOINT_ID, jobId, AUTH_HEADER);
                    currentCall = call;
                    call.enqueue(new Callback<RunPodModels.Response>() {
                        @Override
                        public void onResponse(Call<RunPodModels.Response> call, Response<RunPodModels.Response> response) {
                            if (!isLive()) return;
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
                failJob("Check Status Error: " + response.code());
                return;
            }

            RunPodModels.Response body = response.body();
            String status = body.status;

            if ("COMPLETED".equalsIgnoreCase(status)) {
                if (body.output == null || body.output.image == null) {
                    failJob("The server returned no image.");
                    return;
                }
                decodeResult(body.output.image);

            } else if ("FAILED".equalsIgnoreCase(status) || "CANCELLED".equalsIgnoreCase(status)) {
                String error = (body.output != null && body.output.error != null)
                        ? body.output.error : "Failed to process";
                Log.e(TAG, "Face swap online failed: " + error);
                failJob("Face swap online failed: " + error);

            } else {
                // IN_QUEUE or IN_PROGRESS
                Log.i(TAG, "Job " + (index + 1) + " in progress (" + status + ")");
                scheduleNextPoll();
            }
        }

        private void decodeResult(String base64Image) {
            try {
                // Decoding a large Base64 JPEG is heavy, keep it off the main thread
                executor.execute(() -> {
                    Bitmap decoded = null;
                    try {
                        decoded = ImageUtils.base64ToBitmap(base64Image);
                    } catch (Exception e) {
                        Log.e(TAG, "Decode result failed", e);
                    }

                    final Bitmap result = decoded;
                    mainHandler.post(() -> {
                        if (!isLive()) return;
                        if (result == null) {
                            failJob("Failed to decode the result image.");
                            return;
                        }
                        onJobDone(mySession, index, result);
                    });
                });
            } catch (RejectedExecutionException e) {
                failJob("Failed to decode the result image.");
            }
        }

        private void scheduleNextPoll() {
            if (isLive() && pollRunnable != null) {
                mainHandler.postDelayed(pollRunnable, POLL_INTERVAL_MS);
            }
        }
    }
}
package com.pv.androidfacefusion;

import android.graphics.Bitmap;
import android.graphics.RectF;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Main face fusion processor that coordinates face detection, embedding, and swapping
 */
public class FaceFusionProcessor {
    private static final String TAG = "FaceFusionProcessor";

    private FaceDetector faceDetector;
    private FaceEmbedder faceEmbedder;
    private FaceSwapper faceSwapper;

    public FaceFusionProcessor(FaceDetector detector, FaceEmbedder embedder, FaceSwapper swapper) {
        this.faceDetector = detector;
        this.faceEmbedder = embedder;
        this.faceSwapper = swapper;
    }

    /**
     * Process face fusion: swap source face into target image
     * Uses proper similarity transformation for alignment
     */
    public Bitmap processFaceFusion(Bitmap sourceImage, Bitmap targetImage) throws Exception {
        return processFaceFusion(sourceImage, targetImage, 0);
    }

    /**
     * Process face fusion for selected target face indices (multi-selection)
     */
    public Bitmap processFaceFusion(Bitmap sourceImage, Bitmap targetImage, Set<Integer> selectedFaceIndices) throws Exception {
        if (selectedFaceIndices == null || selectedFaceIndices.isEmpty()) {
            return processFaceFusionMultiple(sourceImage, targetImage);
        }

        Log.d(TAG, "Starting face fusion process for " + selectedFaceIndices.size() + " selected face(s)...");

        // Detect source face
        List<FaceDetector.Face> sourceFaces = faceDetector.detectFaces(sourceImage);
        if (sourceFaces.isEmpty()) {
            throw new Exception("No face detected in source image. Please use an image with a clear, frontal face.");
        }
        FaceDetector.Face sourceFace = sourceFaces.get(0);

        // Align source face and extract embedding
        Bitmap alignedSourceFace = ImageUtils.alignFace(sourceImage, sourceFace.landmarks, 112);
        float[] sourceEmbedding = faceEmbedder.getEmbedding(alignedSourceFace);

        // Detect target faces
        List<FaceDetector.Face> targetFaces = faceDetector.detectFaces(targetImage);
        if (targetFaces.isEmpty()) {
            throw new Exception("No face detected in target image.");
        }

        Bitmap result = targetImage.copy(Bitmap.Config.ARGB_8888, true);

        for (int i = 0; i < targetFaces.size(); i++) {
            if (!selectedFaceIndices.contains(i)) {
                continue; // Skip faces that are not selected by user
            }

            Log.d(TAG, "Processing selected target face index: " + i);
            FaceDetector.Face targetFace = targetFaces.get(i);

            Bitmap alignedTargetFace = ImageUtils.alignFace(result, targetFace.landmarks, 128);
            Bitmap swappedFace = faceSwapper.swapFace(alignedTargetFace, sourceEmbedding, result);

            Bitmap blended = ImageUtils.blendFaces(result, swappedFace, targetFace.landmarks, 128);
            if (result != targetImage) {
                result.recycle();
            }
            result = blended;

            alignedTargetFace.recycle();
            swappedFace.recycle();
        }

        alignedSourceFace.recycle();
        Log.d(TAG, "Multi-select face fusion completed!");
        return result;
    }

    /**
     * Process face fusion where each target face index is mapped to a specific library face embedding
     */
    public Bitmap processFaceFusionWithMapping(Bitmap targetImage, Map<Integer, float[]> targetIndexToEmbeddingMap) throws Exception {
        if (targetIndexToEmbeddingMap == null || targetIndexToEmbeddingMap.isEmpty()) {
            throw new Exception("No target face mappings selected.");
        }

        Log.d(TAG, "Starting mapped face fusion for " + targetIndexToEmbeddingMap.size() + " target face mapping(s)...");

        // Detect target faces
        List<FaceDetector.Face> targetFaces = faceDetector.detectFaces(targetImage);
        if (targetFaces.isEmpty()) {
            throw new Exception("No face detected in target image.");
        }

        Bitmap result = targetImage.copy(Bitmap.Config.ARGB_8888, true);

        for (int i = 0; i < targetFaces.size(); i++) {
            if (!targetIndexToEmbeddingMap.containsKey(i)) {
                continue; // Skip target faces that have no replacement selected
            }

            float[] sourceEmbedding = targetIndexToEmbeddingMap.get(i);
            if (sourceEmbedding == null) continue;

            Log.d(TAG, "Processing target face " + i + " with custom mapped face embedding");
            FaceDetector.Face targetFace = targetFaces.get(i);

            Bitmap alignedTargetFace = ImageUtils.alignFace(result, targetFace.landmarks, 128);
            Bitmap swappedFace = faceSwapper.swapFace(alignedTargetFace, sourceEmbedding, result);

            Bitmap blended = ImageUtils.blendFaces(result, swappedFace, targetFace.landmarks, 128);
            if (result != targetImage) {
                result.recycle();
            }
            result = blended;

            alignedTargetFace.recycle();
            swappedFace.recycle();
        }

        Log.d(TAG, "Mapped face fusion completed!");
        return result;
    }

    /**
     * Process face fusion for a specific target face index (-1 for all faces, or 0..N-1 for single face)
     */
    public Bitmap processFaceFusion(Bitmap sourceImage, Bitmap targetImage, int targetFaceIndex) throws Exception {
        if (targetFaceIndex == -1) {
            return processFaceFusionMultiple(sourceImage, targetImage);
        }

        Log.d(TAG, "Starting face fusion process for target face index: " + targetFaceIndex);
        Log.d(TAG, "Source image size: " + sourceImage.getWidth() + "x" + sourceImage.getHeight());
        Log.d(TAG, "Target image size: " + targetImage.getWidth() + "x" + targetImage.getHeight());

        // Step 1: Detect faces in source image
        Log.d(TAG, "Detecting faces in source image...");
        List<FaceDetector.Face> sourceFaces = faceDetector.detectFaces(sourceImage);
        Log.d(TAG, "Found " + sourceFaces.size() + " face(s) in source image");

        if (sourceFaces.isEmpty()) {
            throw new Exception("No face detected in source image. Please use an image with a clear, frontal face.");
        }

        FaceDetector.Face sourceFace = sourceFaces.get(0); // Use first face
        Log.d(TAG, "Source face bbox: " + sourceFace.bbox.toString() + ", score: " + sourceFace.score);

        // Step 2: Detect faces in target image
        Log.d(TAG, "Detecting faces in target image...");
        List<FaceDetector.Face> targetFaces = faceDetector.detectFaces(targetImage);
        Log.d(TAG, "Found " + targetFaces.size() + " face(s) in target image");

        if (targetFaces.isEmpty()) {
            String suggestion = "";
            if (targetImage.getWidth() < 300 || targetImage.getHeight() < 300) {
                suggestion = " The target image is quite small (" + targetImage.getWidth() + "x" +
                        targetImage.getHeight() + "). Try using a larger image with a clearer face.";
            }
            throw new Exception("No face detected in target image. Please use an image with a clear, frontal face." + suggestion);
        }

        if (targetFaceIndex < 0 || targetFaceIndex >= targetFaces.size()) {
            Log.w(TAG, "Target face index " + targetFaceIndex + " out of bounds (found " + targetFaces.size() + " faces), defaulting to 0");
            targetFaceIndex = 0;
        }

        FaceDetector.Face targetFace = targetFaces.get(targetFaceIndex);
        Log.d(TAG, "Selected target face " + targetFaceIndex + " bbox: " + targetFace.bbox.toString() + ", score: " + targetFace.score);

        // Step 3: Align source face for embedding (112x112 for ArcFace)
        Log.d(TAG, "Aligning source face for recognition...");
        Bitmap alignedSourceFace = ImageUtils.alignFace(sourceImage, sourceFace.landmarks, 112);

        // Step 4: Get source face embedding
        Log.d(TAG, "Computing source face embedding...");
        float[] sourceEmbedding = faceEmbedder.getEmbedding(alignedSourceFace);

        // Step 5: Align selected target face for swapping (128x128 for INSwapper)
        Log.d(TAG, "Aligning selected target face for swapping...");
        Bitmap alignedTargetFace = ImageUtils.alignFace(targetImage, targetFace.landmarks, 128);

        // Step 6: Swap face
        Log.d(TAG, "Swapping face...");
        Bitmap swappedFace = faceSwapper.swapFace(alignedTargetFace, sourceEmbedding, targetImage);

        // Step 7: Blend swapped face back using inverse transformation
        Log.d(TAG, "Blending face with inverse transformation...");
        Bitmap result = ImageUtils.blendFaces(targetImage, swappedFace, targetFace.landmarks, 128);

        // Cleanup
        alignedSourceFace.recycle();
        alignedTargetFace.recycle();
        swappedFace.recycle();

        Log.d(TAG, "Face fusion completed successfully!");
        return result;
    }

    /**
     * Detect faces in target image
     */
    public List<FaceDetector.Face> detectTargetFaces(Bitmap targetImage) throws Exception {
        return faceDetector.detectFaces(targetImage);
    }

    /**
     * Process face fusion with multiple target faces
     */
    public Bitmap processFaceFusionMultiple(Bitmap sourceImage, Bitmap targetImage) throws Exception {
        Log.d(TAG, "Starting multiple face fusion process...");

        // Detect source face
        List<FaceDetector.Face> sourceFaces = faceDetector.detectFaces(sourceImage);
        if (sourceFaces.isEmpty()) {
            throw new Exception("No face detected in source image");
        }
        FaceDetector.Face sourceFace = sourceFaces.get(0);

        // Align source face and extract embedding (no cropping)
        Bitmap alignedSourceFace = ImageUtils.alignFace(sourceImage, sourceFace.landmarks, 112);
        float[] sourceEmbedding = faceEmbedder.getEmbedding(alignedSourceFace);

        // Detect all target faces
        List<FaceDetector.Face> targetFaces = faceDetector.detectFaces(targetImage);
        if (targetFaces.isEmpty()) {
            throw new Exception("No face detected in target image");
        }

        Bitmap result = targetImage.copy(Bitmap.Config.ARGB_8888, true);

        // Swap all detected faces
        for (int i = 0; i < targetFaces.size(); i++) {
            Log.d(TAG, "Processing target face " + (i + 1) + " of " + targetFaces.size());
            FaceDetector.Face targetFace = targetFaces.get(i);

            // Align target face for swapping (no cropping)
            Bitmap alignedTargetFace = ImageUtils.alignFace(result, targetFace.landmarks, 128);
            Bitmap swappedFace = faceSwapper.swapFace(alignedTargetFace, sourceEmbedding, result);

            // Blend back with inverse transformation
            Bitmap blended = ImageUtils.blendFaces(result, swappedFace, targetFace.landmarks, 128);
            if (result != targetImage) {
                result.recycle();
            }
            result = blended;

            alignedTargetFace.recycle();
            swappedFace.recycle();
        }

        alignedSourceFace.recycle();

        Log.d(TAG, "Multiple face fusion completed!");
        return result;
    }

    // ---------------------------------------------------------------------------------------
    // Group swap: several people in the photo -> several faces in the template
    // ---------------------------------------------------------------------------------------

    /**
     * Online worker only ("min_face_size" in RunPodModels): faces smaller than this percentage of the
     * photo's shorter side are ignored by the server.
     * Careful: a face is only ~7-10% of the photo's width when 2-3 people stand shoulder to shoulder
     * about 1.3-2 m from the tablet, so a high value silently drops real guests.
     */
    public static final float MIN_SOURCE_FACE_PERCENT = 10f;

    // Offline guest selection (see selectGuestFaces)
    /** Faces smaller than this share of the photo's shorter side are never used. */
    private static final float GUEST_MIN_ABS_PERCENT = 4f;
    /** A face must be at least this fraction of the biggest face in the photo (drops people far behind). */
    private static final float GUEST_MIN_RELATIVE = 0.45f;

    public static class GroupResult {
        /** Swapped template, or null when the template has no detectable face. */
        public final Bitmap bitmap;
        /** Guest faces that were usable (big enough, at most the number of template faces). */
        public final int sourceFaces;
        public final int targetFaces;
        public final int swapped;

        GroupResult(Bitmap bitmap, int sourceFaces, int targetFaces, int swapped) {
            this.bitmap = bitmap;
            this.sourceFaces = sourceFaces;
            this.targetFaces = targetFaces;
            this.swapped = swapped;
        }
    }

    /**
     * Swaps every guest in sourceImage into the template, matched by position:
     * the leftmost guest goes on the leftmost template face, and so on.
     *
     * - More template faces than guests: the extra template faces are left untouched.
     * - More guests than template faces: only the largest N guests are used.
     * - Small faces in the background of the guest photo are ignored.
     *
     * @throws Exception when no face is found in sourceImage (the caller should ask for a retake)
     */
    public GroupResult processFaceFusionGroup(Bitmap sourceImage, Bitmap targetImage) throws Exception {
        final long t0 = System.currentTimeMillis();

        List<FaceDetector.Face> allSourceFaces = faceDetector.detectFaces(sourceImage);
        if (allSourceFaces == null || allSourceFaces.isEmpty()) {
            throw new Exception("No face detected in source image. Please use an image with a clear, frontal face.");
        }
        Log.i("FacePerf", "guest photo " + sourceImage.getWidth() + "x" + sourceImage.getHeight()
                + ": " + allSourceFaces.size() + " face(s) detected");

        List<FaceDetector.Face> detectedTargets = faceDetector.detectFaces(targetImage);
        if (detectedTargets == null || detectedTargets.isEmpty()) {
            Log.w("FacePerf", "NO FACE DETECTED IN THE TEMPLATE (" + targetImage.getWidth() + "x"
                    + targetImage.getHeight() + ")");
            return new GroupResult(null, allSourceFaces.size(), 0, 0);
        }

        List<FaceDetector.Face> targetFaces = new ArrayList<>(detectedTargets);
        sortLeftToRight(targetFaces);

        List<FaceDetector.Face> guests = selectGuestFaces(allSourceFaces, sourceImage, targetFaces.size());
        Log.i("FacePerf", "group swap: " + guests.size() + " guest face(s) -> " + targetFaces.size() + " template face(s)");
        final long t1 = System.currentTimeMillis();

        // Embedding of every guest, computed from the original photo
        List<float[]> embeddings = new ArrayList<>();
        for (FaceDetector.Face guest : guests) {
            Bitmap alignedSource = ImageUtils.alignFace(sourceImage, guest.landmarks, 112);
            embeddings.add(faceEmbedder.getEmbedding(alignedSource));
            alignedSource.recycle();
        }

        final long t2 = System.currentTimeMillis();
        int count = Math.min(guests.size(), targetFaces.size());
        Bitmap result = targetImage.copy(Bitmap.Config.ARGB_8888, true);

        for (int i = 0; i < count; i++) {
            FaceDetector.Face targetFace = targetFaces.get(i);

            Bitmap alignedTarget = ImageUtils.alignFace(result, targetFace.landmarks, 128);
            Bitmap swappedFace = faceSwapper.swapFace(alignedTarget, embeddings.get(i), result);

            Bitmap blended = ImageUtils.blendFaces(result, swappedFace, targetFace.landmarks, 128);
            if (result != targetImage) {
                result.recycle();
            }
            result = blended;

            alignedTarget.recycle();
            swappedFace.recycle();
        }

        final long t3 = System.currentTimeMillis();
        // Send these lines when comparing speed/quality settings: adb logcat -s FacePerf
        Log.i("FacePerf", "template " + targetImage.getWidth() + "x" + targetImage.getHeight()
                + " | swapped " + count + "/" + targetFaces.size()
                + " | detection " + (t1 - t0) + " ms, embeddings " + (t2 - t1) + " ms, swap+blend "
                + (t3 - t2) + " ms (" + (count > 0 ? (t3 - t2) / count : 0) + " ms/face), total " + (t3 - t0) + " ms");

        return new GroupResult(result, guests.size(), targetFaces.size(), count);
    }

    /**
     * Picks the guests that will be swapped.
     *
     * Size is judged relative to the biggest face, not only against a fixed share of the photo:
     * guests standing together have similar face sizes, while people in the background are much
     * smaller. A fixed threshold alone drops real guests when the group stands a bit far away.
     */
    private static List<FaceDetector.Face> selectGuestFaces(List<FaceDetector.Face> faces, Bitmap image, int maxCount) {
        float shorterSide = Math.min(image.getWidth(), image.getHeight());
        float floorPx = shorterSide * GUEST_MIN_ABS_PERCENT / 100f;

        FaceDetector.Face largest = faces.get(0);
        for (FaceDetector.Face face : faces) {
            if (size(face) > size(largest)) largest = face;
        }
        float minPx = Math.max(floorPx, size(largest) * GUEST_MIN_RELATIVE);

        List<FaceDetector.Face> kept = new ArrayList<>();
        for (FaceDetector.Face face : faces) {
            boolean keep = size(face) >= minPx;
            Log.i("FacePerf", String.format(Locale.US, "  guest face %.0f px (%.1f%% of shorter side), score %.2f -> %s",
                    size(face), 100f * size(face) / shorterSide, face.score, keep ? "keep" : "drop"));
            if (keep) kept.add(face);
        }

        // Single guest standing far away: still use the largest face
        if (kept.isEmpty()) {
            kept.add(largest);
        }

        kept.sort((a, b) -> Float.compare(area(b), area(a)));
        if (kept.size() > maxCount) {
            kept = new ArrayList<>(kept.subList(0, maxCount));
        }

        sortLeftToRight(kept);
        return kept;
    }

    private static float size(FaceDetector.Face face) {
        return Math.max(face.bbox.width(), face.bbox.height());
    }

    private static float area(FaceDetector.Face face) {
        return face.bbox.width() * face.bbox.height();
    }

    private static void sortLeftToRight(List<FaceDetector.Face> faces) {
        faces.sort((a, b) -> Float.compare(a.bbox.centerX(), b.bbox.centerX()));
    }
}
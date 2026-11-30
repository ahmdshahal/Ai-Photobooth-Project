package com.pv.androidfacefusion;

import com.google.gson.annotations.SerializedName;

public class RunPodModels {
    public static class Request {
        public InputData input;

        public Request(String sourceBase64, String targetBase64) {
            this.input = new InputData();
            this.input.sourceImage = sourceBase64;
            this.input.targetImage = targetBase64;
        }

        public static class InputData {
            @SerializedName("source_image")
            public String sourceImage;

            @SerializedName("target_image")
            public String targetImage;

            @SerializedName("face_swapper_model")
            public String faceSwapperModel = "hyperswap_1a_256";

            @SerializedName("output_format")
            public String outputFormat = "JPEG";

            // Multi-face: the worker swaps every face of the source photo (sorted left to right) into the
            // faces of the template (also left to right) when source_indexes/target_indexes are "-1".
            @SerializedName("source_indexes")
            public String sourceIndexes = "-1";

            @SerializedName("target_indexes")
            public String targetIndexes = "-1";

            // Ignore small faces in the background of the guest photo (percentage of the shorter side).
            @SerializedName("min_face_size")
            public float minFaceSize = FaceFusionProcessor.MIN_SOURCE_FACE_PERCENT;
        }
    }

    public static class Response {
        public String id;
        public String status; // IN_QUEUE, IN_PROGRESS, COMPLETED, FAILED
        public OutputData output;

        public static  class OutputData {
            public String image;
            public String error;
        }
    }
}
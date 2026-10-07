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

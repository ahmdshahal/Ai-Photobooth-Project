package com.pv.androidfacefusion;

import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public class ApiClient {
    private static final String BASE_URL = "https://api.runpod.ai/v2/";
    private static Retrofit retrofit = null;

    public static RunPodApi getRunPodApi() {
        if (retrofit == null) {
            retrofit = new Retrofit.Builder()
                    .baseUrl(BASE_URL)
                    .addConverterFactory(GsonConverterFactory.create())
                    .build();
        }
        return  retrofit.create(RunPodApi.class);
    }
}

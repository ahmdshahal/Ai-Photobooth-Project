package com.pv.androidfacefusion;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.POST;
import retrofit2.http.Path;

public interface RunPodApi {
    @POST("{endpoint_id}/run")
    Call<RunPodModels.Response> startJob(
            @Path("endpoint_id") String endpointId,
            @Header("Authorization") String authHeader,
            @Body RunPodModels.Request request
    );

    @GET("{endpoint_id}/status/{job_id}")
    Call<RunPodModels.Response> checkStatus(
            @Path("endpoint_id") String endpointId,
            @Path("job_id") String jobId,
            @Header("Authorization") String authHeader
    );
}

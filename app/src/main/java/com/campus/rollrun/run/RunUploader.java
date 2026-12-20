package com.campus.rollrun.run;

import com.campus.rollrun.net.*;
import java.io.IOException;
import java.util.Map;
import retrofit2.Response;

/** Synchronous repository, called from the UI IO executor. */
public final class RunUploader {
    public enum Status { UPLOADED, RETRIED }
    public static final class Result {
        public final Status status;
        public final String message;
        Result(Status status, String message) { this.status = status; this.message = message; }
    }
    private final CampusApi api;
    public RunUploader(CampusApi api) { this.api = api; }

    public Result upload(Map<String,Object> body, String salt) throws IOException, ApiException {
        BasicBean<Long> time = execute(api.serverTime().execute());
        if (time.data == null) throw new ApiException(200, -1, "Missing server time");
        Number stop = (Number)body.get("startTime");
        if (stop == null || Math.abs(stop.longValue() - time.data) > 300_000) throw new ApiException(200, -2, "Device/server clock differs by >5min");
        Number sportType = (Number) body.get("sportType");
        boolean indoor = sportType != null && sportType.intValue() == 5;
        BasicBean<Object> saved = execute((indoor ? api.saveIndoorRecord(body) : api.saveRunRecord(body)).execute());
        if (saved.isSuccess()) return new Result(Status.UPLOADED, saved.describe());
        if (indoor || saved.message == null || !saved.message.contains("验证签名失败")) {
            throw new ApiException(200, saved.error, saved.describe());
        }
        Map<String,Object> retry = RunPayloadBuilder.originalSignRetry(body, salt);
        BasicBean<String> recovered = execute(api.retryOriginalSign(retry).execute());
        if (!recovered.isSuccess()) throw new ApiException(200, recovered.error, recovered.describe());
        return new Result(Status.RETRIED, recovered.describe());
    }

    private static <T> BasicBean<T> execute(Response<BasicBean<T>> response) throws IOException, ApiException {
        if (!response.isSuccessful() || response.body() == null) throw new ApiException(response.code(), -1, "HTTP " + response.code());
        return response.body();
    }
}

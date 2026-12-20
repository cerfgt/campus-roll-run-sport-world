package com.campus.rollrun.run;

import static org.junit.Assert.*;
import com.campus.rollrun.net.*;
import com.google.gson.JsonObject;
import java.util.*;
import java.util.concurrent.TimeUnit;
import okhttp3.mockwebserver.*;
import org.junit.Test;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public class RunUploaderTest {
    @Test public void uploadsThenRetriesOnceWithOriginalSign() throws Exception {
        MockWebServer server = new MockWebServer();
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":1700000000000}"));
        server.enqueue(new MockResponse().setBody("{\"error\":10001,\"message\":\"验证签名失败\"}"));
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":\"accepted\"}"));
        server.start();
        CampusApi api = new Retrofit.Builder().baseUrl(server.url("/")).addConverterFactory(GsonConverterFactory.create()).build().create(CampusApi.class);
        Track track = new TrackGenerator(8).generate(Arrays.asList(new GeoPoint(30.65, 104.08), new GeoPoint(30.66, 104.09)), 600_000, 1300, 1_699_999_800_000L, 1_700_000_000_000L);
        Map<String,Object> body = new RunPayloadBuilder("salt").build(track, 42, 7, "run-uuid", "device-uuid", 1_700_000_000_000L);
        RunUploader.Result result = new RunUploader(api).upload(body, "salt");
        assertEquals(RunUploader.Status.RETRIED, result.status);
        assertEquals(3, server.getRequestCount());
        assertEquals("/api/v3/getserver/gmttime", server.takeRequest(1, TimeUnit.SECONDS).getPath());
        server.takeRequest(1, TimeUnit.SECONDS);
        RecordedRequest retry = server.takeRequest(1, TimeUnit.SECONDS);
        assertEquals("/api/runnings/upload/originalSign", retry.getPath());
        String text = retry.getBody().readUtf8();
        com.google.gson.JsonObject retryBody = new com.google.gson.JsonParser().parseString(text).getAsJsonObject();
        assertEquals(2, retryBody.size());
        assertEquals(body.get("uuid"), retryBody.get("uuid").getAsString());
        assertEquals(body.get("originalSign") + "salt", retryBody.get("originalSign").getAsString());
        server.shutdown();
    }

    @Test public void doesNotRetryUnrelatedFailure() throws Exception {
        MockWebServer server = new MockWebServer();
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":1700000000000}"));
        server.enqueue(new MockResponse().setBody("{\"error\":10001,\"message\":\"bad sign\"}"));
        server.start();
        CampusApi api = new Retrofit.Builder().baseUrl(server.url("/")).addConverterFactory(GsonConverterFactory.create()).build().create(CampusApi.class);
        Track track = new TrackGenerator(8).generate(Arrays.asList(new GeoPoint(30.65, 104.08), new GeoPoint(30.66, 104.09)), 600_000, 1300, 1_699_999_800_000L, 1_700_000_000_000L);
        Map<String,Object> body = new RunPayloadBuilder("salt").build(track, 42, 7, "run-uuid", "device-uuid", 1_700_000_000_000L);
        assertThrows(ApiException.class, () -> new RunUploader(api).upload(body, "salt"));
        assertEquals(2, server.getRequestCount());
        server.shutdown();
    }

    @Test public void indoorPayloadUsesIndoorEndpoint() throws Exception {
        MockWebServer server = new MockWebServer();
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":1700000000000}"));
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":123}"));
        server.start();
        CampusApi api = new Retrofit.Builder().baseUrl(server.url("/")).addConverterFactory(GsonConverterFactory.create()).build().create(CampusApi.class);
        Track track = new TrackGenerator(8).generate(Arrays.asList(new GeoPoint(30.65, 104.08), new GeoPoint(30.66, 104.09)), 600_000, 1300, 1_700_000_000_000L, 1_700_000_000_000L);
        Map<String,Object> body = new RunPayloadBuilder("salt").build(track,
                RunModeConfig.fallback(RunMode.INDOOR), Collections.emptyList(), 42, 7,
                "indoor-uuid", "device-uuid", 1_700_000_000_000L);
        RunUploader.Result result = new RunUploader(api).upload(body, "salt");
        assertEquals(RunUploader.Status.UPLOADED, result.status);
        server.takeRequest(1, TimeUnit.SECONDS);
        RecordedRequest save = server.takeRequest(1, TimeUnit.SECONDS);
        assertEquals("/api/v68/indoor/save/record", save.getPath());
        JsonObject sent = new com.google.gson.JsonParser().parseString(save.getBody().readUtf8()).getAsJsonObject();
        assertEquals(5, sent.get("sportType").getAsInt());
        assertFalse(sent.has("originalSign"));
        server.shutdown();
    }

    @Test public void rejectsStaleClockWithoutCallingSave() throws Exception {
        MockWebServer server = new MockWebServer(); server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":1700000000000}")); server.start();
        CampusApi api = new Retrofit.Builder().baseUrl(server.url("/")).addConverterFactory(GsonConverterFactory.create()).build().create(CampusApi.class);
        Map<String,Object> b = new LinkedHashMap<>(); b.put("stopTime", 1_699_999_000_000L);
        assertThrows(ApiException.class, () -> new RunUploader(api).upload(b, "salt"));
        assertEquals(1, server.getRequestCount()); server.shutdown();
    }
}

package com.campus.rollrun.jumprope;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.campus.rollrun.net.CampusApi;
import com.google.gson.Gson;

import org.junit.Test;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public final class JumpRopeUploaderTest {
    @Test public void realHttpRoundTripUploadsRecordVideoAndLink() throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":{\"id\":4567}}"));
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":" + new Gson().toJson("{\"signedUrl\":\""
                + server.url("/put/video") + "\",\"actualSignedRequestHeaders\":{\"x-test-sign\":\"ok\"}}") + "}"));
        server.enqueue(new MockResponse().setResponseCode(200));
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":\"ok\"}"));
        CampusApi api = new Retrofit.Builder().baseUrl(server.url("/"))
                .client(new OkHttpClient()).addConverterFactory(GsonConverterFactory.create(new Gson()))
                .build().create(CampusApi.class);
        File video = File.createTempFile("jump", ".mp4");
        try (FileOutputStream output = new FileOutputStream(video)) { output.write(new byte[]{1,2,3,4,5}); }
        JumpRopeUploader uploader = new JumpRopeUploader(api, new OkHttpClient());
        long id = uploader.upload(JumpRopePayload.create(2, true, 120, 60_000L, 1234L, "uuid", 0));
        uploader.attachVideo(id, video.getAbsolutePath());
        RecordedRequest record = server.takeRequest(1, TimeUnit.SECONDS);
        assertEquals("/api/v65/sport/ai/record/upload", record.getPath());
        assertTrue(record.getBody().readUtf8().contains("\"score\":\"120\""));
        RecordedRequest auth = server.takeRequest(1, TimeUnit.SECONDS);
        assertTrue(auth.getBody().readUtf8().contains("gxapp-vedio"));
        RecordedRequest put = server.takeRequest(1, TimeUnit.SECONDS);
        assertEquals("PUT", put.getMethod());
        assertEquals("ok", put.getHeader("x-test-sign"));
        assertEquals(5, put.getBodySize());
        RecordedRequest link = server.takeRequest(1, TimeUnit.SECONDS);
        String body = link.getBody().readUtf8();
        assertTrue(body.contains("\"id\":\"4567\""));
        assertTrue(body.contains("https://gxapp-vedio.iydsj.com/ydsj/app/ai-video/"));
        assertTrue(video.delete());
        server.shutdown();
    }

    @Test public void loadsServerCatalogAndPreservesSportIdAndDurationSemantics() throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":{\"list\":["
                + "{\"id\":102,\"name\":\"平板支撑定制\",\"imgUrl\":\"\"},"
                + "{\"id\":2,\"name\":\"跳绳\",\"imgUrl\":\"\"}]}}"));
        CampusApi api = new Retrofit.Builder().baseUrl(server.url("/"))
                .client(new OkHttpClient()).addConverterFactory(GsonConverterFactory.create(new Gson()))
                .build().create(CampusApi.class);
        JumpRopeUploader uploader = new JumpRopeUploader(api, new OkHttpClient());
        java.util.List<AiSport> sports = uploader.listSports();
        assertEquals(2, sports.size());
        assertEquals(102, sports.get(0).sportId);
        assertEquals("平板支撑定制", sports.get(0).displayName);
        assertTrue(sports.get(0).onlyTime);
        assertEquals("JumpRope", sports.get(1).sdkName);
        RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
        assertEquals("GET", request.getMethod());
        assertEquals("/api/v1/sport/ai/list", request.getPath());
        server.shutdown();
    }
}

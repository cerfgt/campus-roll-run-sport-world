package com.campus.rollrun.jumprope;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.campus.rollrun.net.CampusApi;
import com.google.gson.Gson;

import org.junit.Test;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * D4 抓取链路：sport/ai/info（number/frequency）+ aiTask（taskId）+ aiConfig（{id,effectTime} 契约）。
 * 全部走真实 HTTP（MockWebServer），同时校验请求体与响应解析。
 */
public final class AiServerTargetLoaderTest {

    private static CampusApi api(MockWebServer server) {
        return new Retrofit.Builder().baseUrl(server.url("/"))
                .client(new OkHttpClient())
                .addConverterFactory(GsonConverterFactory.create(new Gson()))
                .build().create(CampusApi.class);
    }

    @Test public void loadsTargetProfileFromSportDetailAndTaskStatus() throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"message\":\"成功\",\"data\":{"
                + "\"id\":2,\"name\":\"跳绳\",\"type\":\"1\",\"number\":100,\"frequency\":120,"
                + "\"attention\":\"\",\"method\":\"\",\"model\":0,\"modelId\":0,\"video\":null,\"topImg\":null}}"));
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"message\":\"成功\",\"data\":{"
                + "\"id\":\"880123\",\"name\":\"十月任务\",\"status\":1,\"leftDate\":3,\"successDate\":0}}"));
        JumpRopeUploader uploader = new JumpRopeUploader(api(server), new OkHttpClient());

        AiTargetProfile profile = uploader.loadTargetProfile(2);

        assertEquals(2, profile.sportId);
        assertEquals(100, profile.targetCount());
        assertEquals(120, profile.serverFrequency);
        assertEquals(50_000L, profile.durationMillis());
        assertEquals(880123L, profile.taskId);
        assertTrue(profile.rawJson.contains("\"number\":100"));

        RecordedRequest detail = server.takeRequest(1, TimeUnit.SECONDS);
        assertEquals("/api/v1/sport/ai/info?id=2", detail.getPath());
        RecordedRequest task = server.takeRequest(1, TimeUnit.SECONDS);
        assertEquals("/api/v592/sport/ai/aiTask", task.getPath());
        server.shutdown();
    }

    /** V64 F1：服务端 model=1（纯时长）时，number=秒 经 loadTargetProfile 换算为 ms（V62 实采形状）。 */
    @Test public void durationSportModelOneConvertsSecondsThroughLoader() throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"message\":\"成功\",\"data\":{"
                + "\"id\":19,\"name\":\"平板支撑\",\"type\":\"1\",\"number\":180,\"frequency\":3,"
                + "\"model\":1,\"modelId\":19}}"));
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":{"
                + "\"id\":\"666\",\"name\":\"任务\",\"status\":1,\"leftDate\":3}}"));
        JumpRopeUploader uploader = new JumpRopeUploader(api(server), new OkHttpClient());

        AiTargetProfile profile = uploader.loadTargetProfile(19);

        assertEquals(19, profile.sportId);
        assertTrue(profile.onlyTime);          // server model=1 判定纯时长
        assertEquals(180L, profile.serverNumber); // 服务端原文（秒）不被改写
        assertEquals(180_000L, profile.durationMillis());
        assertEquals(0, profile.targetCount());
        assertEquals(666L, profile.taskId);
        assertTrue(profile.rawJson.contains("\"number\":180"));

        JumpRopePayload payload = JumpRopePayload.forServerTarget(
                AiSportCatalog.require(19), AiSportMode.DURATION, profile, 1L);
        assertEquals(180_000L, payload.score);
        assertEquals(180_000L, payload.timeConsume);
        assertEquals(0L, payload.speed);
        server.shutdown();
    }

    /** V64 F1 反例：计数类 sport 收到 model=1 时也按纯时长处理（服务端字段优先），不会按次数上传。 */
    @Test public void serverModelOneOverridesCountCatalogEntry() throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":{"
                + "\"id\":2,\"name\":\"跳绳\",\"type\":\"1\",\"number\":180,\"frequency\":3,"
                + "\"model\":1,\"modelId\":2}}"));
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":{\"id\":\"666\"}}"));
        JumpRopeUploader uploader = new JumpRopeUploader(api(server), new OkHttpClient());

        AiTargetProfile profile = uploader.loadTargetProfile(2);

        assertTrue(profile.onlyTime);
        assertEquals(0, profile.targetCount());
        assertEquals(180_000L, profile.durationMillis());
        server.shutdown();
    }

    @Test public void detailWithoutMetricsFailsClosed() throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":{"
                + "\"id\":2,\"name\":\"跳绳\",\"type\":\"1\",\"number\":0,\"frequency\":0}}"));
        JumpRopeUploader uploader = new JumpRopeUploader(api(server), new OkHttpClient());
        try {
            uploader.loadTargetProfile(2);
            throw new AssertionError("accepted response without target metrics");
        } catch (java.io.IOException expected) {
            assertTrue(expected.getMessage(), expected.getMessage().contains("missing target metrics"));
        }
        server.shutdown();
    }

    @Test public void aiConfigSendsOriginalContractIdAndEffectTime() throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":{"
                + "\"taskId\":880123,\"reductionConfig\":{"
                + "\"boyReductionNum\":2,\"girlReductionNum\":2,\"modelType\":1,\"type\":1}}}"));
        JumpRopeUploader uploader = new JumpRopeUploader(api(server), new OkHttpClient());

        com.campus.rollrun.net.AiConfigData config = uploader.loadAiConfig(880123L, "2026-12-07 00:00:00");

        assertEquals(880123, config.taskId);
        assertEquals(2, config.reductionConfig.boyReductionNum);
        RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
        assertEquals("/api/v1/sport/ai/config", request.getPath());
        String body = request.getBody().readUtf8();
        assertTrue(body, body.contains("\"id\":880123"));
        assertTrue(body, body.contains("\"effectTime\":\"2026-12-07 00:00:00\""));
        server.shutdown();
    }
}

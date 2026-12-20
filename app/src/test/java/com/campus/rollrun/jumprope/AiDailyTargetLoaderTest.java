package com.campus.rollrun.jumprope;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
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
 * V78 D4 主链路：每日达标数来自 {@code GET api/v1/ai/sport/score/info}
 * （原厂 CommonServer.java:197-199 getAISportScoreInfo → SportRecord.scoreList[].goalCount）。
 * sport/ai/info 的 number（历史总数，用户实测 752）仅作 frequency 来源与兜底。
 * 全部走真实 HTTP（MockWebServer），逐请求校验路径与解析。
 */
public final class AiDailyTargetLoaderTest {

    private static CampusApi api(MockWebServer server) {
        return new Retrofit.Builder().baseUrl(server.url("/"))
                .client(new OkHttpClient())
                .addConverterFactory(GsonConverterFactory.create(new Gson()))
                .build().create(CampusApi.class);
    }

    private static MockResponse detail(int number, int frequency, int model) {
        return new MockResponse().setBody("{\"error\":10000,\"message\":\"成功\",\"data\":{"
                + "\"id\":2,\"name\":\"跳绳\",\"type\":\"1\",\"number\":" + number
                + ",\"frequency\":" + frequency + ",\"attention\":\"\",\"method\":\"\","
                + "\"model\":" + model + ",\"modelId\":0,\"video\":null,\"topImg\":null}}");
    }

    private static MockResponse task(String id) {
        return new MockResponse().setBody("{\"error\":10000,\"data\":{"
                + "\"id\":\"" + id + "\",\"name\":\"十二月任务\",\"status\":1,\"leftDate\":3}}");
    }

    private static MockResponse scoreInfo(String scoreListJson) {
        return new MockResponse().setBody("{\"error\":10000,\"data\":{"
                + "\"calendarList\":[],\"finishCount\":2,\"goalCount\":7,\"goalSportCount\":5,"
                + "\"scoreDate\":\"2026-12-15\",\"systemDate\":1799999999999,"
                + "\"taskEndDate\":1797440000000,\"taskStartDate\":1795700000000,"
                + "\"scoreList\":[" + scoreListJson + "]}}");
    }

    /** 计数类：目标=score/info 每日达标数 goalCount=100，而非 sport/ai/info number=752。 */
    @Test public void countSportLoadsDailyGoalFromScoreInfo() throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        server.enqueue(detail(752, 120, 0));
        server.enqueue(task("880123"));
        server.enqueue(scoreInfo("{\"sportId\":2,\"sportName\":\"跳绳\",\"finishCount\":300,"
                + "\"goalCount\":100,\"model\":0}"));
        JumpRopeUploader uploader = new JumpRopeUploader(api(server), new OkHttpClient());

        AiTargetProfile profile = uploader.loadDailyTargetProfile(2, "2026-12-15");

        assertEquals(AiTargetProfile.SOURCE_SCORE_INFO, profile.source);
        assertTrue(profile.hasDailyGoal());
        assertEquals(100, profile.targetCount());      // 每日达标数，不是 752
        assertEquals(100L, profile.dailyGoalCount);
        assertEquals(50_000L, profile.durationMillis()); // 100 次 ÷ 120 次/分 = 50 秒
        assertEquals(120L, profile.speed());
        assertEquals(880123L, profile.taskId);
        assertEquals("2026-12-15", profile.dailyScoreDate);

        RecordedRequest detailReq = server.takeRequest(1, TimeUnit.SECONDS);
        assertEquals("/api/v1/sport/ai/info?id=2", detailReq.getPath());
        RecordedRequest taskReq = server.takeRequest(1, TimeUnit.SECONDS);
        assertEquals("/api/v592/sport/ai/aiTask", taskReq.getPath());
        RecordedRequest scoreReq = server.takeRequest(1, TimeUnit.SECONDS);
        assertEquals("/api/v1/ai/sport/score/info?taskId=880123&scoreDate=2026-12-15", scoreReq.getPath());

        // D5 跳过等待：score=每日达标数、timeConsume=达标时长、speed=服务端 frequency。
        JumpRopePayload payload = JumpRopePayload.forServerTarget(
                AiSportCatalog.require(2), AiSportMode.COUNT, profile, 1L);
        assertEquals(100L, payload.score);
        assertEquals(50_000L, payload.timeConsume);
        assertEquals(120L, payload.speed);
        assertEquals(880123, payload.taskId);
        server.shutdown();
    }

    /** 纯时长类：score/info goalCount=分钟（原厂 Score.OooO0Oo ×60 秒）→ 3 分钟 = 180000ms。 */
    @Test public void durationSportLoadsDailyGoalMinutes() throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":{"
                + "\"id\":19,\"name\":\"平板支撑\",\"type\":\"1\",\"number\":180,\"frequency\":3,"
                + "\"model\":1,\"modelId\":19}}"));
        server.enqueue(task("666"));
        server.enqueue(scoreInfo("{\"sportId\":19,\"sportName\":\"平板支撑\",\"finishCount\":60000,"
                + "\"goalCount\":3,\"model\":1}"));
        JumpRopeUploader uploader = new JumpRopeUploader(api(server), new OkHttpClient());

        AiTargetProfile profile = uploader.loadDailyTargetProfile(19, "2026-12-15");

        assertEquals(AiTargetProfile.SOURCE_SCORE_INFO, profile.source);
        assertTrue(profile.onlyTime);
        assertEquals(0, profile.targetCount());
        assertEquals(180_000L, profile.durationMillis()); // 3 分钟 ×60000
        assertEquals(0L, profile.speed());

        JumpRopePayload payload = JumpRopePayload.forServerTarget(
                AiSportCatalog.require(19), AiSportMode.DURATION, profile, 1L);
        assertEquals(180_000L, payload.score);
        assertEquals(180_000L, payload.timeConsume);
        assertEquals(0L, payload.speed);
        server.shutdown();
    }

    /** score/info 无该运动条目 → 兜底 number 并标注 server_number_fallback（原厂若无则保留现状）。 */
    @Test public void missingScoreEntryFallsBackToSportDetailNumber() throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        server.enqueue(detail(752, 120, 0));
        server.enqueue(task("880123"));
        server.enqueue(scoreInfo("{\"sportId\":19,\"sportName\":\"平板支撑\",\"finishCount\":0,"
                + "\"goalCount\":3,\"model\":1}"));
        JumpRopeUploader uploader = new JumpRopeUploader(api(server), new OkHttpClient());

        AiTargetProfile profile = uploader.loadDailyTargetProfile(2, "2026-12-15");

        assertEquals(AiTargetProfile.SOURCE_NUMBER_FALLBACK, profile.source);
        assertFalse(profile.hasDailyGoal());
        assertEquals(752, profile.targetCount());       // 兜底=历史总数（现状），已标注
        assertEquals(376_000L, profile.durationMillis()); // 752 次 ÷ 120 次/分 = 376 秒
        server.shutdown();
    }

    /** score/info HTTP 500 → 同样兜底 number。 */
    @Test public void scoreInfoHttpFailureFallsBackToSportDetailNumber() throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        server.enqueue(detail(752, 120, 0));
        server.enqueue(task("880123"));
        server.enqueue(new MockResponse().setResponseCode(500).setBody("boom"));
        JumpRopeUploader uploader = new JumpRopeUploader(api(server), new OkHttpClient());

        AiTargetProfile profile = uploader.loadDailyTargetProfile(2, "2026-12-15");

        assertEquals(AiTargetProfile.SOURCE_NUMBER_FALLBACK, profile.source);
        assertEquals(752, profile.targetCount());
        server.shutdown();
    }

    /** score/info 条目 model 与运动类别漂移（计数运动收到 model=1 条目）→ fail-closed 退兜底。 */
    @Test public void dailyGoalModelMismatchFallsBackToSportDetailNumber() throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        server.enqueue(detail(752, 120, 0));
        server.enqueue(task("880123"));
        server.enqueue(scoreInfo("{\"sportId\":2,\"sportName\":\"跳绳\",\"finishCount\":60000,"
                + "\"goalCount\":3,\"model\":1}"));
        JumpRopeUploader uploader = new JumpRopeUploader(api(server), new OkHttpClient());

        AiTargetProfile profile = uploader.loadDailyTargetProfile(2, "2026-12-15");

        assertEquals(AiTargetProfile.SOURCE_NUMBER_FALLBACK, profile.source);
        assertEquals(752, profile.targetCount());
        server.shutdown();
    }

    /** 无当前任务（taskId=0）→ 不请求 score/info（仅 2 个请求），兜底 number。 */
    @Test public void missingTaskIdSkipsScoreInfoRequest() throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        server.enqueue(detail(752, 120, 0));
        server.enqueue(task(""));
        JumpRopeUploader uploader = new JumpRopeUploader(api(server), new OkHttpClient());

        AiTargetProfile profile = uploader.loadDailyTargetProfile(2, "2026-12-15");

        assertEquals(AiTargetProfile.SOURCE_NUMBER_FALLBACK, profile.source);
        assertEquals(0L, profile.taskId);
        assertEquals(752, profile.targetCount());
        server.takeRequest(1, TimeUnit.SECONDS); // 消费 detail
        server.takeRequest(1, TimeUnit.SECONDS); // 消费 aiTask
        assertNull(server.takeRequest(1, TimeUnit.SECONDS)); // 第 3 个请求不存在
        server.shutdown();
    }

    /** scoreDate 缺省=今天，格式=原厂 dateFormat1（yyyy-MM-dd，AppExtendKt.OooOO0O）。 */
    @Test public void defaultScoreDateIsTodayInOriginalFormat() {
        assertTrue(JumpRopeUploader.todayScoreDate().matches("\\d{4}-\\d{2}-\\d{2}"));
    }

    private static void assertFalse(boolean value) {
        org.junit.Assert.assertFalse(value);
    }
}

package com.campus.rollrun.net;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.Query;

/**
 * V97 单测：userScore 端点标注对齐原厂 7.3.80。
 *
 * <p>基准：{@code work/kanban/v78_ai_daily/smali_out/dex7/com/zjwh/android_wh_physicalfitness/net/CommonServer.smali}
 * <ul>
 *   <li>{@code :4890} 抽象方法 {@code getUserScore(Ljava/lang/String;Lkotlin/coroutines/OooO0OO;)Ljava/lang/Object;}</li>
 *   <li>{@code :4897} 参数 {@code p1} 带 {@code @retrofit2/http/Query("sid")}</li>
 *   <li>{@code :4920} 注解 {@code @retrofit2/http/GET("api/v1/runnings/getUserScore")}</li>
 * </ul>
 *
 * <p>修复前本实现误标 {@code @POST("api/v1/runnings/getUserScore")} 且无参 → 真机回读
 * HTTP 200 但 {@code error=-10000}「Request method 'POST' not supported」。
 *
 * <p>测试断言：注解为 {@code @GET}、路径精确、唯一参数为 {@code @Query("sid") String}；
 * 且 MockWebServer 实测发出的是 {@code GET /api/v1/runnings/getUserScore?sid=9505}。
 */
public final class UserScoreContractTest {

    // ---------- 1) 注解契约 ----------

    @Test public void userScoreIsGetToV1RunningsGetUserScore() throws Exception {
        Method m = CampusApi.class.getMethod("userScore", String.class);
        GET get = m.getAnnotation(GET.class);
        assertNotNull("CampusApi.userScore 必须带 @GET（原厂 CommonServer.smali:4920）", get);
        assertEquals("api/v1/runnings/getUserScore", get.value());
        assertNull("userScore 绝不能是 @POST", m.getAnnotation(POST.class));
    }

    @Test public void userScoreTakesSingleSidQueryParam() throws Exception {
        Method m = CampusApi.class.getMethod("userScore", String.class);
        assertEquals("userScore 必须恰有 1 个参数（sid）", 1, m.getParameterCount());
        Parameter p = m.getParameters()[0];
        assertEquals("参数类型必须是 String（原厂 Ljava/lang/String;）", String.class, p.getType());
        Query q = p.getAnnotation(Query.class);
        assertNotNull("参数必须带 @Query（原厂 :4897 @Query）", q);
        assertEquals("查询参数名必须是 sid", "sid", q.value());
        assertNull("参数不得是 @Body（GET 无 body）", p.getAnnotation(Body.class));
    }

    @Test public void userScoreAnnotationIsRetrofitGet() throws Exception {
        Method m = CampusApi.class.getMethod("userScore", String.class);
        Annotation a = m.getAnnotation(GET.class);
        assertEquals("retrofit2.http.GET", a.annotationType().getName());
    }

    /** 反例守卫：路径少写 v1 前缀是原实现在 v70230 附近的常见笔误面，绝不接受。 */
    @Test public void userScorePathHasV1PrefixAndNotPostVariant() throws Exception {
        GET get = CampusApi.class.getMethod("userScore", String.class).getAnnotation(GET.class);
        assertTrue("路径必须含 api/v1 前缀，实际=" + get.value(), get.value().startsWith("api/v1/"));
        assertFalse("路径不得缺少 v1 段", get.value().equals("api/runnings/getUserScore"));
        assertEquals("api/v1/runnings/getUserScore", get.value());
    }

    // ---------- 2) 线上报文契约（MockWebServer） ----------

    @Test(timeout = 20_000)
    public void userScoreSendsGetWithSidQuery() throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        try {
            server.enqueue(new MockResponse()
                    .setBody("{\"error\":10000,\"message\":\"成功\",\"data\":{}}"));
            CampusApi api = new Retrofit.Builder()
                    .baseUrl(server.url("/"))
                    .addConverterFactory(GsonConverterFactory.create())
                    .build()
                    .create(CampusApi.class);

            BasicBean<Object> bean = api.userScore("9505").execute().body();
            assertNotNull("响应必须能解出 BasicBean", bean);
            assertEquals(10000, bean.error);
            assertTrue(bean.isSuccess());

            RecordedRequest sent = server.takeRequest();
            assertNotNull(sent);
            assertEquals("必须是 GET（修复前是 POST）", "GET", sent.getMethod());
            assertEquals("/api/v1/runnings/getUserScore?sid=9505", sent.getPath());
            assertEquals("GET 不得带请求体", 0, sent.getBodySize());
        } finally {
            server.shutdown();
        }
    }
}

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
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import retrofit2.Call;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;
import retrofit2.http.Body;
import retrofit2.http.POST;

/**
 * V91 单测：退出登录（释放服务端账号会话）。
 *
 * 1) logout 接口契约 —— 路径必须是 api/v6/user/logout、方法必须 @POST、**不得有 @Body 参数**
 *    （原厂 CommonServer.getLogout:428 无 body，鉴权/签名/信封全走拦截器链）；
 * 2) 线上报文契约 —— MockWebServer 实测发出 POST /api/v6/user/logout 且 body 为空；
 * 3) 逻辑 —— 服务端成功 / 业务失败 / 异常 / 无本地会话 四种情形都必须本地清会话
 *    （失败只记录原因，绝不阻断本地清理）。
 */
public final class LogoutContractTest {

    // ---------- 1) 注解契约 ----------

    @Test public void logoutIsPostToV6UserLogoutWithoutBody() throws Exception {
        Method m = CampusApi.class.getMethod("logout");
        POST post = m.getAnnotation(POST.class);
        assertNotNull("CampusApi.logout 必须带 @POST", post);
        assertEquals("api/v6/user/logout", post.value());

        assertEquals("logout 不得有参数（含 @Body）", 0, m.getParameterCount());
        for (Parameter p : m.getParameters()) {
            assertNull("logout 不得有 @Body 参数: " + p, p.getAnnotation(Body.class));
        }
        assertEquals("返回值必须是 Call", Call.class, m.getReturnType());
        String generic = String.valueOf(m.getGenericReturnType());
        assertTrue("返回值必须是 Call<BasicBean<String>>，实际=" + generic, generic.contains("BasicBean"));
        assertTrue("泛型实参必须是 String，实际=" + generic, generic.contains("String"));
    }

    /** 反例守卫：绝不能误用另外两个相近接口（userLogout=注销账号 / signout=签到签退）。 */
    @Test public void logoutPathIsNotOneOfTheLookalikeEndpoints() throws Exception {
        POST post = CampusApi.class.getMethod("logout").getAnnotation(POST.class);
        assertFalse("不得使用 api/v61300/user/userLogout", post.value().contains("v61300"));
        assertFalse("不得使用 api/v20/signin/index/signout", post.value().contains("signin"));
        assertEquals("api/v6/user/logout", post.value());
    }

    @Test public void logoutAnnotationIsRetrofitPost() throws Exception {
        Method m = CampusApi.class.getMethod("logout");
        Annotation a = m.getAnnotation(POST.class);
        assertEquals("retrofit2.http.POST", a.annotationType().getName());
    }

    // ---------- 2) 线上报文契约（MockWebServer） ----------

    @Test(timeout = 20_000)
    public void logoutSendsEmptyPostToV6UserLogout() throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        try {
            server.enqueue(new MockResponse()
                    .setBody("{\"error\":10000,\"message\":\"成功\",\"data\":\"\"}"));
            CampusApi api = new Retrofit.Builder()
                    .baseUrl(server.url("/"))
                    .addConverterFactory(GsonConverterFactory.create())
                    .build()
                    .create(CampusApi.class);

            BasicBean<String> bean = api.logout().execute().body();
            assertNotNull("响应必须能解出 BasicBean", bean);
            assertEquals(10000, bean.error);
            assertTrue(bean.isSuccess());

            RecordedRequest sent = server.takeRequest();
            assertNotNull(sent);
            assertEquals("POST", sent.getMethod());
            assertEquals("/api/v6/user/logout", sent.getPath());
            assertEquals("logout 请求体必须为空（无 @Body）", 0, sent.getBodySize());
        } finally {
            server.shutdown();
        }
    }

    // ---------- 3) 逻辑：服务端失败也必须本地清会话 ----------

    private static UserInfo user(String token, int uid) {
        UserInfo u = new UserInfo();
        u.token = token;
        u.uid = uid;
        u.unid = 3;
        u.nickname = "nick";
        u.weight = 55.0f;
        return u;
    }

    /** 计数式假落盘通道；返回的计数器在建好登录态后已归零。 */
    private static SessionStore loggedInStore(AtomicInteger writes) {
        SessionStore store = new SessionStore(action -> {
            if (writes != null) writes.incrementAndGet();
            return true;
        });
        store.saveLogin(user("tok_v91", 42), "userA", "passA");
        assertTrue("前置：必须是已登录态", store.loggedIn());
        assertFalse("前置：凭据已保存", store.username().isEmpty());
        if (writes != null) writes.set(0); // 只统计 logout 触发的落盘
        return store;
    }

    /** 排空 SessionStore 的单线程落盘执行器，确保异步写已完成（只影响测试时序）。 */
    private static void drain(SessionStore store) throws Exception {
        store.io().submit(() -> { }).get(5, TimeUnit.SECONDS);
    }

    @Test(timeout = 10_000)
    public void serverExceptionStillClearsLocalSession() throws Exception {
        AtomicInteger writes = new AtomicInteger();
        SessionStore store = loggedInStore(writes);

        LoginRepository.LogoutResult r = LoginRepository.runLogout(() -> {
            throw new IllegalStateException("network down");
        }, store);
        drain(store);

        assertTrue("必须尝试过服务端", r.attempted);
        assertFalse("服务端未成功", r.serverReleased);
        assertNotNull("必须记录失败原因", r.reason);
        assertTrue("原因应含异常类型，实际=" + r.reason, r.reason.contains("IllegalStateException"));
        assertTrue("失败也必须落盘本地清理", writes.get() >= 1);
        assertFalse("本地 token 必须已清", store.loggedIn());
        assertEquals("", store.token());
        assertEquals("", store.username());
        assertEquals("", store.password());
        assertEquals("", store.nickname());
    }

    @Test(timeout = 10_000)
    public void serverBusinessErrorStillClearsLocalSession() throws Exception {
        AtomicInteger writes = new AtomicInteger();
        SessionStore store = loggedInStore(writes);

        LoginRepository.LogoutResult r = LoginRepository.runLogout(() -> false, store);
        drain(store);

        assertTrue(r.attempted);
        assertFalse("error!=10000 视为未释放", r.serverReleased);
        assertNotNull("业务错误也要记录原因", r.reason);
        assertTrue("业务错误同样必须落盘清理", writes.get() >= 1);
        assertFalse("业务错误同样必须本地清会话", store.loggedIn());
        assertEquals("", store.token());
    }

    @Test(timeout = 10_000)
    public void serverSuccessClearsLocalSession() throws Exception {
        AtomicBoolean called = new AtomicBoolean(false);
        AtomicInteger writes = new AtomicInteger();
        SessionStore store = loggedInStore(writes);

        LoginRepository.LogoutResult r = LoginRepository.runLogout(() -> {
            called.set(true);
            return true;
        }, store);
        drain(store);

        assertTrue("必须先调服务端", called.get());
        assertTrue(r.serverReleased);
        assertNull("成功时无失败原因", r.reason);
        assertFalse(store.loggedIn());
        assertEquals("", store.token());
    }

    @Test(timeout = 10_000)
    public void noLocalSessionSkipsServerCall() {
        SessionStore store = new SessionStore(action -> true);
        // 调用方（logout/logoutBlocking）在无本地会话时传 null 传输口 = 不发请求
        LoginRepository.LogoutResult r = LoginRepository.runLogout(null, store);
        assertFalse("无本地会话时不得尝试服务端", r.attempted);
        assertFalse(r.serverReleased);
        assertNotNull("应说明跳过原因", r.reason);
        assertTrue("跳过原因应说明无会话，实际=" + r.reason, r.reason.contains("跳过"));
        assertFalse(store.loggedIn());
    }

    /** 顺序契约：服务端调用发生在本地清理之前（token 在调用时仍在）。 */
    @Test(timeout = 10_000)
    public void serverCallHappensBeforeLocalClear() {
        SessionStore store = loggedInStore(null);
        final String[] tokenDuringCall = new String[1];
        LoginRepository.runLogout(() -> {
            tokenDuringCall[0] = store.token();
            return true;
        }, store);
        assertEquals("调服务端时本地 token 必须还在（先服务端、后本地）",
                "tok_v91", tokenDuringCall[0]);
        assertEquals("", store.token());
        assertFalse(store.loggedIn());
    }
}

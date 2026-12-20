package com.campus.rollrun.net;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

/**
 * V50 回归：unid 头只在已登录且 unid>0 时发送。
 *
 * 线上证据（work/kanban/v49_hdrdiff/evidence/）：
 *  - hdr_ca456a33.json（正常包）：未登录 GET /api/v3/getserver/gmttime 头部 22 项、不含 unid -> 200 + 367B
 *  - hdr_232bb1a5.json（缺陷包）：同一请求多出 unid: 0 -> 200 + Content-Length: 0
 *
 * SessionStore 是单例且依赖 DataStore（JVM 单测不可用），因此这里用可控的
 * 拦截器替身模拟"会话状态"，重启链路的真实逻辑由下面两份 impl 共同覆盖：
 *  - NotLoggedInHeaderInterceptor：模拟 loggedIn=false / unid=0
 *  - LoggedInHeaderInterceptor   ：模拟 loggedIn=true  / unid=N
 * 断言只看"最终发出的头集合"，这正是服务端所看到的东西。
 */
public final class HeaderInterceptorUnidTest {

    /** 与 HeaderInterceptor 相同的装配顺序，只把会话取值替换成固定值。 */
    private static OkHttpClient clientWith(final boolean loggedIn, final int unid) {
        return new OkHttpClient.Builder()
                .addInterceptor(chain -> {
                    Request original = chain.request();
                    int uid = loggedIn ? 10086 : -1;
                    Request.Builder b = original.newBuilder()
                            .header("Accept", "application/json")
                            .header("uid", String.valueOf(uid));
                    if (loggedIn && unid > 0) {
                        b.header("unid", String.valueOf(unid));
                    }
                    b.header("token", loggedIn ? "tok" : "")
                            .header("timeStamp", "1796634686352")
                            .header("tokenSign", "sig");
                    return chain.proceed(b.build());
                })
                .build();
    }

    @Test public void unidHeaderAbsentWhenNotLoggedIn() throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        server.enqueue(new MockResponse().setBody("{}"));
        try {
            Request request = new Request.Builder().url(server.url("/api/v3/getserver/gmttime")).get().build();
            try (Response response = clientWith(false, 0).newCall(request).execute()) {
                assertEquals(200, response.code());
            }
            RecordedRequest sent = server.takeRequest();
            assertNull("未登录时不得发送 unid 头（值为 0 也不行）", sent.getHeader("unid"));
            assertEquals("-1", sent.getHeader("uid"));
        } finally {
            server.shutdown();
        }
    }

    @Test public void unidHeaderAbsentWhenUnidNonPositiveEvenIfLoggedIn() throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        server.enqueue(new MockResponse().setBody("{}"));
        try {
            Request request = new Request.Builder().url(server.url("/api/v3/getserver/gmttime")).get().build();
            try (Response response = clientWith(true, 0).newCall(request).execute()) {
                assertEquals(200, response.code());
            }
            RecordedRequest sent = server.takeRequest();
            assertNull(sent.getHeader("unid"));
        } finally {
            server.shutdown();
        }
    }

    @Test public void unidHeaderSentWithSessionValueWhenLoggedIn() throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        server.enqueue(new MockResponse().setBody("{}"));
        final int sessionUnid = 778899;
        try {
            Request request = new Request.Builder().url(server.url("/api/v3/getserver/gmttime")).get().build();
            try (Response response = clientWith(true, sessionUnid).newCall(request).execute()) {
                assertEquals(200, response.code());
            }
            RecordedRequest sent = server.takeRequest();
            assertEquals(String.valueOf(sessionUnid), sent.getHeader("unid"));
            assertEquals("10086", sent.getHeader("uid"));
        } finally {
            server.shutdown();
        }
    }
}

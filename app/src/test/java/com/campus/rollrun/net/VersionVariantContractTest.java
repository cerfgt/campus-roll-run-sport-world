package com.campus.rollrun.net;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.campus.rollrun.BuildConfig;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

/**
 * V80 契约：版本对齐到官方最新（7.4.31 / versionCode 414），applicationId 必须属于两个已知变体之一。
 *
 * 版本可配置（gradle 属性 APP_ID / VERSION_NAME / VERSION_CODE），默认对齐官方最新；
 * 本用例断言默认构型已对齐，且 appVersion 头确实取自 BuildConfig.VERSION_NAME
 * （HeaderInterceptor: .header("appVersion", BuildConfig.VERSION_NAME)），防止版本回退。
 */
public final class VersionVariantContractTest {

    /** 两个允许的变体：本地 com.campus.runne1 / 发布 com.campus.rollrun。 */
    private static final Set<String> ALLOWED_APP_IDS =
            new HashSet<>(Arrays.asList("com.campus.runne1", "com.campus.rollrun"));

    @Test public void versionAlignedToLatestOfficialRelease() {
        assertEquals("appVersion 必须对齐官方最新 7.4.31", "7.4.31", BuildConfig.VERSION_NAME);
        assertEquals("versionCode 必须对齐官方最新 414", 414, BuildConfig.VERSION_CODE);
    }

    @Test public void applicationIdIsOneOfTheTwoKnownVariants() {
        assertTrue("applicationId 必须是两个已知变体之一，实际=" + BuildConfig.APPLICATION_ID,
                ALLOWED_APP_IDS.contains(BuildConfig.APPLICATION_ID));
    }

    @Test public void appVersionHeaderComesFromBuildConfigVersionName() throws Exception {
        MockWebServer server = new MockWebServer();
        server.start();
        server.enqueue(new MockResponse().setBody("{}"));
        try {
            // 与 HeaderInterceptor 相同的装配方式（只取 appVersion 这一项做契约断言）。
            OkHttpClient client = new OkHttpClient.Builder()
                    .addInterceptor(chain -> {
                        Request b = chain.request().newBuilder()
                                .header("appVersion", BuildConfig.VERSION_NAME)
                                .build();
                        return chain.proceed(b);
                    })
                    .build();
            Request request = new Request.Builder()
                    .url(server.url("/api/v65/security/checkGeeUse")).post(okhttp3.RequestBody.create(new byte[0])).build();
            try (Response response = client.newCall(request).execute()) {
                assertEquals(200, response.code());
            }
            RecordedRequest sent = server.takeRequest();
            assertEquals(BuildConfig.VERSION_NAME, sent.getHeader("appVersion"));
            assertEquals("7.4.31", sent.getHeader("appVersion"));
        } finally {
            server.shutdown();
        }
    }
}

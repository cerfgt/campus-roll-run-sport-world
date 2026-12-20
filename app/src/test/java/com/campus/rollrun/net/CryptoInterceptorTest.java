package com.campus.rollrun.net;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import org.junit.After;
import org.junit.Test;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

public final class CryptoInterceptorTest {
    @After public void resetFixture() {
        CryptoInterceptor.useFixtureCipher(null);
    }

    private static void installIdentityCipher() {
        CryptoInterceptor.useFixtureCipher(new CryptoInterceptor.Cipher() {
            @Override public byte[] encrypt(byte[] plain) {
                return Base64.getEncoder().encode(plain);
            }
            @Override public byte[] decrypt(byte[] cipher) {
                return Base64.getDecoder().decode(cipher);
            }
        });
    }

    /**
     * 登录链路回归（V60 契约）：checkGeeUse / login / geevalidate 的 body 必须走信封加密。
     * V60 / V59 单变量实验已证：登录三端点不在明文白名单内，加密 body 服务器正常受理
     * （checkGeeUse 加密后返回非空密文及正常业务响应；diff 见
     * work/kanban/v60_enc_login/evidence/CryptoInterceptor.diff）。
     * 陈旧事实（12-05，v5_login_ds 11307 明文论）已被 V60/V59 实测推翻，本测试随之改写。
     */
    @Test public void loginPhaseBodiesAreEnvelopeEncrypted() throws Exception {
        installIdentityCipher();
        String[] loginPaths = {
                "/api/v65/security/checkGeeUse",
                "/api/v70100/login",
                "/api/v70270/security/geevalidate",
        };
        for (String path : loginPaths) {
            MockWebServer server = new MockWebServer();
            server.start();
            server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":false}"));
            try {
                OkHttpClient client = new OkHttpClient.Builder()
                        .addInterceptor(new CryptoInterceptor(null)).build();
                String plain = "{\"username\":\"13800138000\",\"uuid\":\"u\",\"unid\":\"\",\"type\":\"2\"}";
                RequestBody body = RequestBody.create(plain,
                        MediaType.get("application/json; charset=utf-8"));
                Request request = new Request.Builder().url(server.url(path)).post(body).build();
                try (Response response = client.newCall(request).execute()) {
                    // 响应解密失败回退原文（原包 :245-258），明文 mock 原样透传
                    assertEquals("{\"error\":10000,\"data\":false}", response.body().string());
                }
                RecordedRequest sent = server.takeRequest();
                String sentBody = sent.getBody().readUtf8();
                // 新契约：登录三端点不在 PLAIN_PATHS，body 必须是信封密文形态（fixture 下为 Base64），
                // 且解开后还原原始 JSON —— 即端到端走的是 Cipher.encrypt 而非明文直发。
                assertTrue("login path " + path + " body must not be plaintext, got: " + sentBody,
                        !sentBody.equals(plain));
                assertEquals(plain, new String(Base64.getDecoder().decode(sentBody),
                        StandardCharsets.UTF_8));
                // headerSign 仍然携带（与原包一致），服务器在登录期不校验它
                assertTrue(sent.getHeader("headerSign") != null
                        && !sent.getHeader("headerSign").isEmpty());
            } finally {
                server.shutdown();
            }
        }
    }

    /** 登录后的业务接口仍然走信封加密，并用 Cipher 解密响应。 */
    @Test public void businessBodiesAreStillEncrypted() throws Exception {
        installIdentityCipher();
        MockWebServer server = new MockWebServer();
        server.start();
        String json = "{\"error\":10000,\"data\":true}";
        server.enqueue(new MockResponse().setBody(Base64.getEncoder().encodeToString(
                json.getBytes(StandardCharsets.UTF_8))));
        try {
            OkHttpClient client = new OkHttpClient.Builder()
                    .addInterceptor(new CryptoInterceptor(null)).build();
            RequestBody body = RequestBody.create("{\"hello\":\"world\"}",
                    MediaType.get("application/json; charset=utf-8"));
            Request request = new Request.Builder().url(server.url("/api/v70400/run/upload"))
                    .header("X-Fixture", "present").post(body).build();
            try (Response response = client.newCall(request).execute()) {
                assertEquals(json, response.body().string());
            }
            RecordedRequest sent = server.takeRequest();
            String headerJson = new String(Base64.getDecoder().decode(sent.getHeader("headerSign")),
                    StandardCharsets.UTF_8);
            assertTrue(headerJson.contains("present"));
            assertEquals("{\"hello\":\"world\"}", new String(Base64.getDecoder().decode(
                    sent.getBody().readByteArray()), StandardCharsets.UTF_8));
        } finally {
            server.shutdown();
        }
    }

}

package com.campus.rollrun.net;

import android.content.Context;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;

/**
 * CommonEncryptionInterceptor 对应实现（原包 net/CommonEncryptionInterceptor.java）。
 *
 * 原包用易盾 NetSecKit（libnetseckit-4.2.4.so / SM2）对 application/json body 整体加密，
 * 响应解密失败回退原文（:245-258）。
 *
 * 本实现策略（速查表 §2.3）：
 * - 默认使用原包 NetSecKit；首次请求时懒初始化，覆盖进程重启后的已登录会话。
 * - 白名单路径 body/response 保持明文（与原包一致）。
 * - debug fixture 可注入 Cipher，避免本地协议测试加载 ARM native 库。
 */
public final class CryptoInterceptor implements Interceptor {

    /** 加解密算法挂点；生产实现由 NetSecEnvelope 提供。 */
    public interface Cipher {
        byte[] encrypt(byte[] plain) throws IOException;
        byte[] decrypt(byte[] cipher) throws IOException;
    }

    /** body 明文白名单（net/CommonServerManager.java:24-53）。 */
    private static final Set<String> PLAIN_PATHS = new HashSet<>(Arrays.asList(
            // V60 / V59 单变量实测：checkGeeUse、login、geevalidate 使用信封加密，
            // 不列入明文白名单；checkGeeUse 加密后返回非空密文及正常业务响应。
            "api/v76/datacollection/verify",
            "api/v70260/datacollection/ad/pv",
            "api/v76/startup/pv",
            "api/v76/datacollection/err_log",
            "api/v76/datacollection/share",
            "api/v76/datacollection/pv",
            "api/v620/datacollection/geetest/deviceVerify",
            "api/yqb/v650/encryptData",
            "api/baodai/v650/encryptData",
            "policyBase/baseAPI/sportResource",
            "policyBase/baseAPI/sportMyPagePolicy",
            "ec-scene/api/getPidAndTid",
            "api/lujijin/v61200/encryptData",
            "api/bingbird/v1/unionlogin",
            "api/v70100/run/facecheck/save",
            "api/v70240/run/pv",
            "api/v70380/run/alipay/auth"
    ));

    private static volatile Cipher cipher; // null = production NetSecKit
    private final Context context;

    public CryptoInterceptor(Context context) {
        this.context = context == null ? null : context.getApplicationContext();
    }

    /** Explicit opt-in for local protocol fixtures only; real builds always use NetSecKit. */
    public static void useFixtureCipher(Cipher c) {
        if (!com.campus.rollrun.BuildConfig.DEBUG) throw new IllegalStateException("fixture cipher is debug-only");
        cipher = c;
    }

    /** body/response 明文白名单判定：请求路径去掉前导 '/' 后与 PLAIN_PATHS 精确匹配。 */
    private static boolean isPlainPath(String path) {
        if (path == null) return false;
        String p = path.startsWith("/") ? path.substring(1) : path;
        return PLAIN_PATHS.contains(p);
    }

    private Cipher requireCipher() throws IOException {
        Cipher c = cipher;
        if (c == null) {
            if (context == null) throw new IOException("NetSecKit context unavailable");
            NetSecEnvelope.initialize(context);
        }
        return c == null ? new Cipher() {
            @Override public byte[] encrypt(byte[] plain) throws IOException {
                return NetSecEnvelope.encrypt(plain);
            }
            @Override public byte[] decrypt(byte[] raw) throws IOException {
                return NetSecEnvelope.decrypt(raw);
            }
        } : c;
    }

    @Override public Response intercept(Chain chain) throws IOException {
        Cipher c = requireCipher();
        Request request = chain.request();
        java.util.Map<String, String> headerMap = new java.util.LinkedHashMap<>();
        for (java.util.Map.Entry<String, java.util.List<String>> entry : request.headers().toMultimap().entrySet()) {
            if (!entry.getValue().isEmpty()) headerMap.put(entry.getKey(), entry.getValue().get(0));
        }
        String headerJson = new com.google.gson.Gson().toJson(headerMap);
        String headerSign = new String(c.encrypt(headerJson.getBytes(StandardCharsets.UTF_8)),
                StandardCharsets.UTF_8);
        request = request.newBuilder().header("headerSign", headerSign).build();

        String path = request.url().encodedPath();
        RequestBody body = request.body();
        if (body != null && !isPlainPath(path)
                && body.contentType() != null
                && "application".equals(body.contentType().type())
                && "json".equals(body.contentType().subtype())) {
            Buffer buffer = new Buffer();
            body.writeTo(buffer);
            byte[] plain = buffer.readByteArray();
            byte[] encrypted = c.encrypt(plain);
            RequestBody newBody = RequestBody.create(encrypted, body.contentType());
            request = request.newBuilder()
                    .method(request.method(), newBody)
                    .header("Content-Type", body.contentType().toString())
                    .build();
        }

        Response response = chain.proceed(request);
        ResponseBody respBody = response.body();
        if (respBody == null || isPlainPath(path)) return response;

        byte[] raw = respBody.bytes();
        byte[] decoded;
        try {
            decoded = c.decrypt(raw);
        } catch (Exception e) {
            decoded = raw; // 解密失败回退原文（原包 :245-258）
        }
        MediaType type = respBody.contentType();
        ResponseBody newResp = ResponseBody.create(decoded, type);
        return response.newBuilder().body(newResp).build();
    }
}

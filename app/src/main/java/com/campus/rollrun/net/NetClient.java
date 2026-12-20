package com.campus.rollrun.net;

import android.content.Context;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;
import java.util.concurrent.TimeUnit;

import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.X509TrustManager;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.Route;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * OkHttp/Retrofit 装配（拦截器顺序原包 net/OooO0OO.java:22-28）：
 *   Error(401) → Header(全集) → Crypto(白名单/回退) → 网络。
 * TrustManager 全空 + HostnameVerifier 恒 true（与原包一致，支持自签 MITM）。
 * Authenticator：401 时用本地保存凭据静默重登一次（上限 1 次），新 token 重放请求。
 */
public final class NetClient {
    /** 主业务网关（Common）。 */
    public static final String BASE_COMMON = "https://run.gxapp.iydsj.com/";
    public static final String BASE_DISCOVERY = "https://discovery.gxapp.iydsj.com/";
    public static final String BASE_PARTNER = "https://partner.iydsj.com/";
    public static final String BASE_DATAPOINT = "https://datapoint.gxapp.iydsj.com/";

    private static volatile NetClient instance;

    private final OkHttpClient client;
    private final CampusApi common;
    private final CampusApi discovery;
    private final CampusApi partner;
    private final CampusApi datapoint;
    private final SessionStore session;
    private volatile LoginRepository loginRepo;

    public static NetClient get(Context context) {
        if (instance == null) {
            synchronized (NetClient.class) {
                if (instance == null) instance = new NetClient(context.getApplicationContext());
            }
        }
        return instance;
    }

    private NetClient(Context context) {
        session = SessionStore.get(context);
        client = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .writeTimeout(20, TimeUnit.SECONDS)
                .addInterceptor(new ErrorInterceptor(context))
                .addInterceptor(new HeaderInterceptor(context))
                .addInterceptor(new CryptoInterceptor(context))
                .sslSocketFactory(trustAllSocketFactory(), trustAllManager())
                .hostnameVerifier((hostname, sslSession) -> true)
                .authenticator(this::reauthenticate)
                .build();
        Gson gson = new GsonBuilder().serializeNulls().create();
        common = retrofit(BASE_COMMON, gson).create(CampusApi.class);
        discovery = retrofit(BASE_DISCOVERY, gson).create(CampusApi.class);
        partner = retrofit(BASE_PARTNER, gson).create(CampusApi.class);
        datapoint = retrofit(BASE_DATAPOINT, gson).create(CampusApi.class);
    }

    private Retrofit retrofit(String base, Gson gson) {
        return new Retrofit.Builder()
                .baseUrl(base)
                .client(client)
                .addConverterFactory(GsonConverterFactory.create(gson))
                .build();
    }

    public CampusApi common() { return common; }
    public CampusApi discovery() { return discovery; }
    public CampusApi partner() { return partner; }
    public CampusApi datapoint() { return datapoint; }
    public OkHttpClient okHttp() { return client; }
    public void setLoginRepo(LoginRepository repo) { this.loginRepo = repo; }

    /** 401 静默重登：有本地凭据则重登一次并回放请求；否则返回 null 交 ErrorInterceptor 全局登出。 */
    private Request reauthenticate(Route route, Response response) throws IOException {
        if (responseCount(response) >= 2) return null;
        if (response.request().url().encodedPath().contains("api/v70100/login")) return null;
        LoginRepository repo = loginRepo;
        if (repo == null || !session.hasCredentials()) return null;
        UserInfo fresh;
        try {
            fresh = repo.silentReLoginBlocking();
        } catch (Exception e) {
            return null;
        }
        if (fresh == null || fresh.token == null || fresh.token.isEmpty()) return null;
        long ts = System.currentTimeMillis();
        return response.request().newBuilder()
                .header("token", fresh.token)
                .header("uid", String.valueOf(fresh.uid))
                .header("timeStamp", String.valueOf(ts))
                .header("tokenSign", Signature.tokenSign(ts, fresh.token, fresh.uid, SaltProvider.key5()))
                .build();
    }

    private static int responseCount(Response response) {
        int n = 1;
        while ((response = response.priorResponse()) != null) n++;
        return n;
    }

    private static X509TrustManager trustAllManager() {
        return new X509TrustManager() {
            @Override public void checkClientTrusted(X509Certificate[] chain, String authType) {}
            @Override public void checkServerTrusted(X509Certificate[] chain, String authType) {}
            @Override public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
        };
    }

    private static SSLSocketFactory trustAllSocketFactory() {
        try {
            SSLContext sc = SSLContext.getInstance("TLS");
            sc.init(null, new javax.net.ssl.TrustManager[]{trustAllManager()}, new SecureRandom());
            return sc.getSocketFactory();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}

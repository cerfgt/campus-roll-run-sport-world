package com.campus.rollrun.net;

import android.content.Context;

import java.io.IOException;
import java.util.UUID;

import okhttp3.Interceptor;
import okhttp3.Request;
import okhttp3.Response;

/**
 * HeaderInterceptor（原包 net/OooO0OO.java 装配顺序第 3）。
 * 默认全量表 + verify-lite 子表（api/v76/datacollection/verify）。
 * timeStamp 与 tokenSign 同源；nonce 每请求新 UUID。
 */
public final class HeaderInterceptor implements Interceptor {
    private final Context context;
    private final SessionStore session;

    public HeaderInterceptor(Context context) {
        this.context = context.getApplicationContext();
        this.session = SessionStore.get(context);
    }

    @Override public Response intercept(Chain chain) throws IOException {
        Request original = chain.request();
        String path = original.url().encodedPath();
        boolean verifyLite = path.contains("api/v76/datacollection/verify");

        long ts = System.currentTimeMillis();
        String token = session.token();
        int uid = session.loggedIn() ? session.uid() : -1;
        String salt = verifyLite ? SaltProvider.verifySalt() : SaltProvider.key5();

        Request.Builder b = original.newBuilder()
                .header("Accept", "application/json")
                .header("appVersion", com.campus.rollrun.BuildConfig.VERSION_NAME)
                .header("osType", "0")
                .header("DeviceId", session.deviceId())
                .header("osVersion", Device.osVersion())
                .header("deviceName", Device.deviceName())
                .header("uid", String.valueOf(uid));
        // V50: 未登录/unid<=0 时完全不发 unid 头（对齐正常包 ca456a33 的线上头集：
        // 22 头、无 unid）。发 unid=0 会让服务端返回 200+Content-Length:0，
        // 把同会话后续请求（checkGeeUse/login/geevalidate）全部打空。
        // 证据：work/kanban/v49_hdrdiff/evidence/hdr_ca456a33.json vs hdr_232bb1a5.json
        if (session.loggedIn() && session.unid() > 0) {
            b.header("unid", String.valueOf(session.unid()));
        }
        b.header("token", token)
                .header("timeStamp", String.valueOf(ts))
                .header("tokenSign", Signature.tokenSign(ts, token, uid, salt))
                .header("nonce", UUID.randomUUID().toString());

        if (!verifyLite) {
            b.header("IMEI", "")
                    .header("androidId", "")
                    .header("blMac", "")
                    .header("wifiMac", "")
                    .header("logicPixel", Device.logicPixel(context))
                    .header("physicPixel", Device.physicPixel(context))
                    .header("cpuModel", Device.cpuModel())
                    .header("isRoot", String.valueOf(Device.isRoot()))
                    .header("appUpdateTime", String.valueOf(Device.updateTime(context)))
                    .header("appInstallTime", String.valueOf(Device.installTime(context)))
                    .header("CustomDeviceId", "");
        }
        return chain.proceed(b.build());
    }
}

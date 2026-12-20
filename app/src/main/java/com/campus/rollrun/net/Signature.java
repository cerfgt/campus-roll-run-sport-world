package com.campus.rollrun.net;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * 签名算法还原（原包 core/o00O00O.java:98-121, core/HttpUtil.java:99-127）。
 *
 * 排序串：剔除 value==null 与 key.equalsIgnoreCase("signature")，按 key.compareToIgnoreCase
 * 升序，join("k=v", "&")，末尾不接 &。
 * signature   = md5Lower(sorted + KEY5)
 * tokenSign   = md5Lower("timeStamp=..&token=..&uid=.." + salt)
 * originalSign= sorted（无盐无 MD5）
 */
public final class Signature {
    /** native 失败回退盐；datacollection/verify 的 tokenSign 恒用此盐（资源 0x7f13038e）。 */
    public static final String FIXED_SALT = "***REDACTED***";  // 发布版占位：运行时从配置注入
    /** 设备 md5Old 用固定串（资源 0x7f13038d）。 */
    public static final String MD5_KEY = "05df15504f394eab8dd3ab8180006a83";

    private Signature() {}

    public static String sortedString(Map<String, ?> map) {
        TreeMap<String, String> sorted = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        for (Map.Entry<String, ?> e : map.entrySet()) {
            if (e.getKey() == null || e.getValue() == null) continue;
            if ("signature".equalsIgnoreCase(e.getKey())) continue;
            sorted.put(e.getKey(), String.valueOf(e.getValue()));
        }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : sorted.entrySet()) {
            if (sb.length() > 0) sb.append('&');
            sb.append(e.getKey()).append('=').append(e.getValue());
        }
        return sb.toString();
    }

    public static String signature(Map<String, ?> map, String salt) {
        return md5Lower(sortedString(map) + salt);
    }

    public static String originalSign(Map<String, ?> map) {
        return sortedString(map);
    }

    public static String tokenSign(long timeStampMs, String token, int uid, String salt) {
        return md5Lower("timeStamp=" + timeStampMs + "&token=" + (token == null ? "" : token)
                + "&uid=" + uid + salt);
    }

    public static String sendCodeSign(String phone, int type, String uuid, String salt) {
        Map<String, Object> m = new TreeMap<>();
        m.put("phone", phone);
        m.put("type", type);
        m.put("uuid", uuid);
        return signature(m, salt);
    }

    public static String md5Lower(String s) {
        return md5(s, false);
    }

    public static String md5Upper(String s) {
        return md5(s, true);
    }

    private static String md5(String s, boolean upper) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] d = md.digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(d.length * 2);
            for (byte b : d) sb.append(String.format(Locale.US, "%02x", b));
            String hex = sb.toString();
            return upper ? hex.toUpperCase(Locale.US) : hex;
        } catch (Exception e) {
            throw new IllegalStateException("MD5 unavailable", e);
        }
    }

    /** 生成设备指纹回退值：大写 MD5(currentTimeMillis + MD5_KEY)。 */
    public static String md5Old() {
        return md5Upper(System.currentTimeMillis() + MD5_KEY);
    }
}

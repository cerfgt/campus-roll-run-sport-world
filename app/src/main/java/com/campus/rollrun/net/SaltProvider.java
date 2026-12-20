package com.campus.rollrun.net;

/**
 * KEY5（SportJniUtils.getSecretKey(5)）盐提供器。
 * 原包 native 盐运行期解密、静态不可读；本新包用三种方式获取：
 * 1. BuildConfig 编译期注入（`NETLAYER_KEY5` gradle 属性，Frida 取出后离线编译）。
 * 2. SharedPreferences 运行期覆盖（设置页可粘入）。
 * 3. 回退占位盐（发布版不含真实盐值，需自行配置）。
 */
public final class SaltProvider {
    private static volatile String runtimeOverride;

    private SaltProvider() {}

    public static void setRuntimeKey5(String key5) { runtimeOverride = key5; }

    /** body 签名 / tokenSign / sendCode sign 用盐。 */
    public static String key5() {
        if (runtimeOverride != null && !runtimeOverride.isEmpty()) return runtimeOverride;
        String injected = com.campus.rollrun.BuildConfig.NETLAYER_KEY5;
        if (injected != null && !injected.isEmpty()) return injected;
        return Signature.FIXED_SALT;
    }

    /** datacollection/verify 的 tokenSign 恒用固定盐。 */
    public static String verifySalt() { return Signature.FIXED_SALT; }
}

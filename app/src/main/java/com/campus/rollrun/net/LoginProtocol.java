package com.campus.rollrun.net;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Login-specific protocol rules, kept free of Android dependencies for regression tests. */
public final class LoginProtocol {
    private LoginProtocol() {}

    public static JsonObject checkGeeUseBody(String username, String uuid) {
        JsonObject body = new JsonObject();
        body.addProperty("username", username);
        body.addProperty("uuid", uuid);
        body.addProperty("unid", "");
        // 契约修正：原包 getCodeDialog 用 String.valueOf(type) 生成字符串 "2"（LoginViewModel.Oooo00O(uuid,username,"",2)
        // → CommonApiManager$getCodeDialog$1 里 OooO0Oo(this.$type)=String）。必须发字符串，发整数会触发 11307 参数不一致。
        body.addProperty("type", "2");
        return body;
    }

    public static boolean isDirectLogin(JsonObject checkResponse) {
        return checkResponse.has("data") && !checkResponse.get("data").isJsonNull()
                && checkResponse.get("data").getAsBoolean();
    }

    /** checkGeeUse 显式分支（V80）：解码后的 BasicBean 决定登录路径。 */
    public static final int BRANCH_ERROR = 0;   // error != 10000：明确业务错误
    public static final int BRANCH_DIRECT = 1;  // data == true：直登
    public static final int BRANCH_GT4 = 2;     // data == false：弹 GT4 极验
    public static final int BRANCH_EMPTY = 3;   // 空响应 / 解密失败

    /**
     * 三分支判定（纯逻辑，便于单测）。{@code bean == null} 表示空响应或信封解密失败；
     * {@code !isSuccess()} 表示 error 非成功码（含解密失败回退原文时的 error=0）。
     */
    public static int classifyCheckGeeUse(BasicBean<Boolean> bean) {
        if (bean == null) return BRANCH_EMPTY;
        if (bean.error <= 0 && bean.message == null && bean.data == null) return BRANCH_EMPTY;
        if (!bean.isSuccess()) return BRANCH_ERROR;
        return (bean.data != null && bean.data) ? BRANCH_DIRECT : BRANCH_GT4;
    }

    public static JsonObject geeValidateBody(String sdkResult, String uuid, String username)
            throws ApiException {
        try {
            JsonObject r = JsonParser.parseString(sdkResult).getAsJsonObject();
            JsonObject body = new JsonObject();
            copyRequired(r, body, "lot_number", "lotNumber");
            copyRequired(r, body, "captcha_output", "captchaOutput");
            copyRequired(r, body, "pass_token", "passToken");
            copyRequired(r, body, "gen_time", "genTime");
            body.addProperty("isOffline", false);
            body.addProperty("osType", 0);
            body.addProperty("businessType", 0);
            body.addProperty("uuid", uuid);
            body.addProperty("username", username);
            return body;
        } catch (ApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ApiException(-1, -1, "极验四元组无效");
        }
    }

    private static void copyRequired(JsonObject r, JsonObject out, String source, String target)
            throws ApiException {
        if (!r.has(source) || r.get(source).isJsonNull()
                || r.get(source).getAsString().isEmpty()) {
            throw new ApiException(-1, -1, "极验四元组缺少 " + source);
        }
        out.addProperty(target, r.get(source).getAsString());
    }

    public static void verifySession(String token, int uid) throws ApiException {
        if (token == null || token.isEmpty()) {
            throw new ApiException(-1, -1, "登录响应缺少 token");
        }
        if (uid <= 0) {
            throw new ApiException(-1, -1, "登录响应缺少有效 uid");
        }
    }
}

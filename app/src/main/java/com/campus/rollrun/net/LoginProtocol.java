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

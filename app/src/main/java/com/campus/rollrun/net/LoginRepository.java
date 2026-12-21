package com.campus.rollrun.net;

import android.content.Context;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.campus.rollrun.run.RunModeCatalog;
import com.campus.rollrun.run.RunModeRepository;

import android.util.Base64;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import retrofit2.Response;

/**
 * 登录/会话仓库（速查表 §4 + §7）。
 * - 登录：POST api/v70100/login，Basic base64(username:password)，body loginType/device_model/os_version/uuid。
 * - 业务错误码 18001/18002/18003 自动走 discovery 域设备绑定恢复链。
 * - 成功：token/uid 存 DataStore（SessionStore）。
 * - 401：NetClient Authenticator 调 silentReLoginBlocking() 自动刷新（原包无 refresh 端点，重登即刷新）。
 */
public final class LoginRepository {
    private final NetClient net;
    private final SessionStore session;
    private final Context context;

    public interface Callback {
        void onSuccess(UserInfo user);
        void onError(String message, Throwable cause);
    }

    public LoginRepository(Context context) {
        this.context = context.getApplicationContext();
        Gt4Diag.init(this.context);
        this.net = NetClient.get(context);
        this.session = SessionStore.get(context);
        this.net.setLoginRepo(this);
    }

    public interface CaptchaLauncher {
        void launch(CaptchaCallback callback);
    }

    public interface CaptchaCallback {
        void onVerified(String sdkResult);
        void onFailure(String message);
    }

    public void loginWithCaptcha(String username, String password, int loginType,
                                 CaptchaLauncher launcher, Callback callback) {
        session.io().execute(() -> {
            try {
                NetSecEnvelope.initialize(context);
                String uuid = SessionStore.newNonce();
                Map<String, Object> check = new Gson().fromJson(
                        LoginProtocol.checkGeeUseBody(username, uuid).toString(), Map.class);
                Response<BasicBean<Boolean>> resp = net.common().checkGeeUse(check).execute();
                BasicBean<Boolean> bean = resp.body();

                // V80 显式三分支（原 requireSuccess 会在 error!=10000 时抛异常，
                // 导致「业务错误」与「解密失败/空响应」不可区分）：
                //   error != 10000 → 明确业务错误；data==true → 直登；data==false → 弹 GT4；
                //   空响应/解密失败 → 明确报错。
                int branch = LoginProtocol.classifyCheckGeeUse(bean);
                Gt4Diag.append("checkGeeUse",
                        "http=" + resp.code() + " branch=" + branch
                                + " decoded=" + (bean == null ? "<null/undecryptable>"
                                : bean.describe() + " data=" + bean.data));
                if (branch == LoginProtocol.BRANCH_EMPTY) {
                    callback.onError("checkGeeUse 空响应/解密失败 (HTTP " + resp.code() + ")", null);
                    return;
                }
                if (branch == LoginProtocol.BRANCH_ERROR) {
                    callback.onError("登录校验失败: " + bean.describe(), null);
                    return;
                }
                if (branch == LoginProtocol.BRANCH_DIRECT) {
                    Gt4Diag.append("checkGeeUse", "direct=true -> 直登");
                    finishLogin(username, password, loginType, uuid, callback);
                } else {
                    Gt4Diag.append("checkGeeUse", "direct=false -> 弹 GT4");
                    new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> launcher.launch(
                            new CaptchaCallback() {
                                @Override public void onVerified(String sdkResult) {
                                    Gt4Diag.append("gt4", "onVerified callback");
                                    session.io().execute(() -> {
                                        try {
                                            JsonObject body = LoginProtocol.geeValidateBody(
                                                    sdkResult, uuid, username);
                                            Map<String, Object> verify = new Gson().fromJson(
                                                    body.toString(), Map.class);
                                            // V11-P4 D3: 服务器成功时 geevalidate 回 data=""（空串非 null），
                                            // 原 isEmpty() 判空会把成功当失败。此处只要求 error==10000（requireSuccess 已强制）。
                                            requireSuccess(net.common().geeValidate(verify).execute());
                                            Gt4Diag.append("geevalidate", "error==10000 -> finishLogin");
                                            finishLogin(username, password, loginType, uuid, callback);
                                        } catch (Exception e) {
                                            Gt4Diag.exception("geevalidate", e);
                                            callback.onError(e.getMessage(), e);
                                        }
                                    });
                                }
                                @Override public void onFailure(String message) {
                                    Gt4Diag.append("gt4", "onFailure: " + message);
                                    callback.onError("极验验证失败: " + message, null);
                                }
                            }));
                }
            } catch (Exception e) {
                Gt4Diag.exception("checkGeeUse", e);
                callback.onError(e.getMessage(), e);
            }
        });
    }

    private void finishLogin(String username, String password, int loginType, String uuid,
                             Callback callback) {
        try {
            callback.onSuccess(loginWithUuid(username, password, loginType, uuid));
        } catch (Exception e) {
            callback.onError(e.getMessage(), e);
        }
    }

    private UserInfo loginWithUuid(String username, String password, int loginType, String uuid)
            throws IOException, ApiException {
        Response<BasicBean<UserInfo>> resp = net.common()
                .login(basicAuth(username, password), loginBody(loginType, uuid)).execute();
        BasicBean<UserInfo> bean = unwrap(resp);
        if (!bean.isSuccess() || bean.data == null) {
            throw new ApiException(resp.code(), bean.error, bean.describe());
        }
        LoginProtocol.verifySession(bean.data.token, bean.data.uid);
        session.saveLogin(bean.data, username, password);
        java.util.Map<String, Object> openBody = new java.util.HashMap<>();
        // V38-D1 实测修正：openRunModes 从 **body** 读取 unid（header 注入无效→10146；body={"unid":N}→10000+真实跑法列表）
        openBody.put("unid", bean.data.unid);
        Object openModes = requireSuccess(net.common().openRunModes(openBody).execute());
        RunModeCatalog catalog = new RunModeRepository(net.common())
                .refreshWithOpenModes(bean.data.unid, openModes);
        session.saveRunModes(catalog.toJson());
        return bean.data;
    }
    @Deprecated
    public void login(String username, String password, int loginType, Callback callback) {
        session.io().execute(() -> {
            try {
                UserInfo user = loginBlocking(username, password, loginType);
                callback.onSuccess(user);
            } catch (ApiException e) {
                callback.onError(e.getMessage(), e);
            } catch (Exception e) {
                callback.onError(e.getClass().getSimpleName() + ": " + e.getMessage(), e);
            }
        });
    }

    /** 同步登录（含 18001/18002/18003 设备恢复链），供 UI 后台线程与 Authenticator 复用。 */
    public UserInfo loginBlocking(String username, String password, int loginType)
            throws IOException, ApiException {
        String uuid = SessionStore.newNonce();
        Map<String, Object> body = loginBody(loginType, uuid);
        String basic = basicAuth(username, password);

        Response<BasicBean<UserInfo>> resp = net.common().login(basic, body).execute();
        BasicBean<UserInfo> bean = unwrap(resp);

        // 设备绑定恢复链（速查表 §7.2）
        if (bean.error == 18001 || bean.error == 18002 || bean.error == 18003
                || (bean.error != 10000 && bean.error != 10006 && bean.error != 11019)) {
            UserInfo recovered = recoverDevice(bean.error, username, password, loginType, uuid);
            if (recovered != null) {
                session.saveLogin(recovered, username, password);
                return recovered;
            }
        }
        if (!bean.isSuccess()) throw new ApiException(resp.code(), bean.error, bean.describe());
        session.saveLogin(bean.data, username, password);
        return bean.data;
    }

    /** Authenticator 用：已登录会话不允许绕过重新触发的极验风控。 */
    public UserInfo silentReLoginBlocking() throws IOException, ApiException {
        throw new ApiException(401, 401, "需要重新打开登录页完成安全验证");
    }

    private UserInfo recoverDevice(int error, String username, String password, int loginType, String uuid)
            throws IOException {
        Map<String, Object> body = loginBody(loginType, uuid);
        String basic = basicAuth(username, password);
        Response<BasicBean<UserInfo>> resp;
        if (error == 18002) {
            resp = net.discovery().switchApply(basic, body).execute();
        } else if (error == 18003) {
            resp = net.discovery().switchConfirm(basic, body).execute();
        } else {
            resp = net.discovery().bindDevice(basic, body).execute(); // 18001 + 兜底
        }
        BasicBean<UserInfo> bean = resp.body();
        if (bean != null && bean.isSuccess()) return bean.data;
        return null;
    }

    private Map<String, Object> loginBody(int loginType, String uuid) {
        Map<String, Object> body = new HashMap<>();
        body.put("loginType", loginType);
        body.put("device_model", Device.deviceName());
        body.put("os_version", Device.osVersion());
        body.put("uuid", uuid);
        return body;
    }

    public static String basicAuth(String username, String password) {
        String raw = username + ":" + password;
        return "Basic " + Base64.encodeToString(raw.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
    }

    private static <T> BasicBean<T> unwrap(Response<BasicBean<T>> resp) throws ApiException {
        if (resp.code() == 401) throw new ApiException(401, 401, "token 失效");
        BasicBean<T> body = resp.body();
        if (body == null) {
            throw new ApiException(resp.code(), -1, "HTTP " + resp.code() + " 空响应");
        }
        return body;
    }

    public static <T> T requireSuccess(Response<BasicBean<T>> resp) throws ApiException {
        BasicBean<T> body = unwrap(resp);
        if (!body.isSuccess()) throw new ApiException(resp.code(), body.error, body.describe());
        return body.data;
    }
}

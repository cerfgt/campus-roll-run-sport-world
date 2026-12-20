package com.campus.rollrun.net;

import java.io.IOException;

import okhttp3.Interceptor;
import okhttp3.Response;

/**
 * ErrorInterceptor：401 → 全局 token 失效事件（清 session + 跳 LoginActivity）。
 * 其他 HTTP 错误交给上层 Result wrapper 处理。
 * 注意：401 的静默重登由 OkHttp Authenticator 先处理；Authenticator 失败（无凭据）
 * 后才走到这里触发全局登出。
 */
public final class ErrorInterceptor implements Interceptor {
    private final SessionStore session;

    public ErrorInterceptor(android.content.Context context) {
        this.session = SessionStore.get(context);
    }

    @Override public Response intercept(Chain chain) throws IOException {
        Response response = chain.proceed(chain.request());
        if (response.code() == 401) {
            session.clearSession();
            SessionEvents.fireTokenExpired();
        }
        return response;
    }
}

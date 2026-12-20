package com.campus.rollrun.net;

/** 全局会话事件总线（401 → 全局登出 → 跳登录）。 */
public final class SessionEvents {
    public interface Listener { void onTokenExpired(); }
    private static volatile Listener listener;

    public static void setListener(Listener l) { listener = l; }

    public static void fireTokenExpired() {
        Listener l = listener;
        if (l != null) l.onTokenExpired();
    }

    private SessionEvents() {}
}

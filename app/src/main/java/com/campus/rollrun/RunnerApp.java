package com.campus.rollrun;

import android.app.Application;
import android.content.Intent;
import com.amap.api.maps.MapsInitializer;

import com.campus.rollrun.net.LoginRepository;
import com.campus.rollrun.net.NetClient;
import com.campus.rollrun.net.SessionEvents;
import com.campus.rollrun.net.SessionStore;

/** 应用入口：初始化网络层/会话；401 全局事件 → 清 session + 跳登录。 */
public final class RunnerApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        SessionStore.get(this);
        MapsInitializer.updatePrivacyShow(this, true, true);
        MapsInitializer.updatePrivacyAgree(this, true);
        new LoginRepository(this);
        SessionEvents.setListener(() -> {
            Intent i = new Intent(this, LoginActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(i);
        });
    }
}

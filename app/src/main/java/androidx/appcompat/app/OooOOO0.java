package androidx.appcompat.app;

import android.os.Build;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

/**
 * 明文补齐类（V105）。
 *
 * <p>为什么需要它：{@code sdks/libs/gt4-classes.jar} 中的 GeeTest SDK 是从原厂（已混淆）运行时
 * dex dump 出来的，其 {@code com.geetest.captcha.d} 在 API 33+ 分支里引用了原厂被改名的
 * {@code androidx.appcompat.app.OooOOO0.OooO00o(OnBackInvokedDispatcher, int, OnBackInvokedCallback)}
 * —— 用于把 GT4 弹窗接入系统返回键（OnBackInvokedCallback）。我方的 androidx 是明文、且没有这个
 * 混淆名类，于是 Android 13+ 设备一走到该分支就 {@code NoClassDefFoundError}，GT4 弹窗根本创建
 * 不出来（Android 12 及以下因 SDK_INT<33 提前 return，所以不会触发 —— 这就是香橙派/华为正常、
 * vivo(API35) 崩的原因）。
 *
 * <p>本类按调用签名写出明文等价实现：直接把回调注册到系统 {@link OnBackInvokedDispatcher}。
 * 通过 proguard 规则保留类名/方法名，使 SDK 的混淆引用可解析。
 */
public final class OooOOO0 {

    private OooOOO0() {
    }

    /** @see android.window.OnBackInvokedDispatcher#registerOnBackInvokedCallback */
    public static void OooO00o(OnBackInvokedDispatcher dispatcher, int priority, OnBackInvokedCallback callback) {
        if (Build.VERSION.SDK_INT < 33) {
            return;
        }
        if (dispatcher == null || callback == null) {
            return;
        }
        try {
            dispatcher.registerOnBackInvokedCallback(priority, callback);
        } catch (Throwable ignored) {
            // 注册失败不能影响 GT4 弹窗本身，吞掉即可
        }
    }
}

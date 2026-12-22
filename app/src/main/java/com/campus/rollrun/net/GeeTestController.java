package com.campus.rollrun.net;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;

import com.geetest.captcha.GTCaptcha4Client;
import com.geetest.captcha.GTCaptcha4Config;

/**
 * Thin GeeTest4 passthrough: shows the official dialog and forwards the SDK verdict.
 *
 * <p>V73 (user ruling): all in-app automation — WebView frame probing, DOM refresh clicking,
 * synthesised touch dispatch and the retry policy — has been removed. The SDK drives the
 * challenge end to end; solving is left to an external driver.
 */
public final class GeeTestController {
    /** Kept only so {@link GapModel} and its callers still compile; no longer consulted. */
    public interface Model {
        /** Return missing-piece X offset in image pixels, or -1 for an unrecognised frame. */
        int locateGap(Bitmap background);
    }

    private final Activity activity;
    private GTCaptcha4Client client;

    public GeeTestController(Activity activity, Model model) {
        this.activity = activity;
    }

    private final StringBuilder trace = new StringBuilder();
    private int attempt = 0;

    private void tr(String s) {
        trace.append(s).append("\n");
        Gt4Diag.append("gt4", s);
    }

    public void verify(LoginRepository.CaptchaCallback callback) {
        attempt++;
        answered = false;
        final int myAttempt = attempt;
        tr("== attempt#" + attempt + " abi="
                + (android.os.Build.SUPPORTED_ABIS.length > 0 ? android.os.Build.SUPPORTED_ABIS[0] : "?")
                + " sdk=" + android.os.Build.VERSION.SDK_INT
                + " act=" + activity.getClass().getSimpleName()
                + " finishing=" + activity.isFinishing()
                + (android.os.Build.VERSION.SDK_INT >= 17 ? (" destroyed=" + activity.isDestroyed()) : ""));

        // WebView 可用性（GT4 弹窗是 WebView 承载的，被禁/被替换会静默卡死）
        try {
            String wv = "";
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                android.content.pm.PackageInfo pi = android.webkit.WebView.getCurrentWebViewPackage();
                wv = pi == null ? "<none>" : (pi.packageName + "@" + pi.versionName);
            }
            tr("webview=" + wv);
        } catch (Throwable t) { tr("webview=<err " + t.getClass().getSimpleName() + ">"); }

        GTCaptcha4Config config = new GTCaptcha4Config.Builder()
                .setDebug(false).setLanguage("zh").setTimeOut(15000)
                .setCanceledOnTouchOutside(false)
                .setDialogShowListener(new GTCaptcha4Client.OnDialogShowListener() {
                    @Override public void actionBeforeDialogShow(Dialog d) { tr("dialog beforeShow"); }
                    @Override public void actionAfterDialogShow(Dialog d) {
                        tr("dialog afterShow shown=" + (d != null && d.isShowing()));
                    }
                    @Override public void onDialogFocusChanged(Dialog d, boolean focused) { tr("dialog focus=" + focused); }
                }).build();
        try {
            if (client != null) { try { client.destroy(); } catch (Throwable ignored) { } }
            client = GTCaptcha4Client.getClient(activity)
                    .init(activity.getString(com.campus.rollrun.R.string.gt4_captcha_login), config)
                    .addOnSuccessListener((status, result) -> {
                        answered = true;
                        tr("sdk onSuccess status=" + status + " len=" + (result == null ? -1 : result.length()));
                        if (status) callback.onVerified(result);
                        else callback.onFailure("challenge answer rejected");
                    }).addOnFailureListener(msg -> {
                        answered = true;
                        tr("sdk onFailure: " + msg);
                        callback.onFailure(msg);
                    });
            tr("init ok -> verifyWithCaptcha()");
            client.verifyWithCaptcha();
            tr("verifyWithCaptcha returned");
        } catch (Throwable e) {
            answered = true;
            tr("EXCEPTION " + e.getClass().getSimpleName() + ": " + e.getMessage());
            Gt4Diag.exception("gt4", e);
            callback.onFailure(e.getClass().getSimpleName() + ": " + e.getMessage());
            return;
        }

        // 12s 无回调 → 重试一次；再 12s 无回调 → 把诊断直接弹给用户看（不需要导出日志文件）
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(() -> {
            if (answered || myAttempt != attempt) return;
            if (myAttempt == 1) {
                tr("WATCHDOG#1 12s no callback -> retry");
                verify(callback);
            } else {
                tr("WATCHDOG#2 12s no callback -> show diag on screen");
                showDiag();
                answered = true;
                callback.onFailure("GT4 无回调（已重试一次）");
            }
        }, 12000);
    }

    private void showDiag() {
        try {
            activity.runOnUiThread(() -> {
                try {
                    new android.app.AlertDialog.Builder(activity)
                            .setTitle("GT4 诊断（请截图给开发）")
                            .setMessage(trace.toString())
                            .setPositiveButton("确定", null)
                            .show();
                } catch (Throwable ignored) { }
            });
        } catch (Throwable ignored) { }
    }

    private volatile boolean answered = false;

    public void destroy() {
        if (client != null) client.destroy();
        client = null;
    }
}

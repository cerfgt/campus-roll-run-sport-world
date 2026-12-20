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

    public void verify(LoginRepository.CaptchaCallback callback) {
        GTCaptcha4Config config = new GTCaptcha4Config.Builder()
                .setDebug(false).setLanguage("zh").setTimeOut(15000)
                .setCanceledOnTouchOutside(false)
                .setDialogShowListener(new GTCaptcha4Client.OnDialogShowListener() {
                    @Override public void actionBeforeDialogShow(Dialog d) {}
                    @Override public void actionAfterDialogShow(Dialog d) {}
                    @Override public void onDialogFocusChanged(Dialog d, boolean focused) {}
                }).build();
        client = GTCaptcha4Client.getClient(activity)
                .init(activity.getString(com.campus.rollrun.R.string.gt4_captcha_login), config)
                .addOnSuccessListener((status, result) -> {
                    if (status) {
                        callback.onVerified(result);
                    } else {
                        callback.onFailure("challenge answer rejected");
                    }
                }).addOnFailureListener(callback::onFailure);
        try {
            client.verifyWithCaptcha();
        } catch (Exception e) {
            callback.onFailure(e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    public void destroy() {
        if (client != null) client.destroy();
        client = null;
    }
}

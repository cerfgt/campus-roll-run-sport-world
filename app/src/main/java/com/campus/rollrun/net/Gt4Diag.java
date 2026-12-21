package com.campus.rollrun.net;

import android.content.Context;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * V80 登录诊断落盘（DEBUG 构建专用）。
 *
 * V87 D3：targetSdk=34 下直接写 {@code /sdcard/Download/gt4_diag.txt} 会被
 * scoped storage 静默拦截（清单无存储权限）。改为写入 app 专属外部目录
 * {@code getExternalFilesDir(null)}（无需任何存储权限，adb 可读），失败时回退到
 * app 私有 {@code getFilesDir()}。登录流程在构造 LoginRepository 时调用 init(context)。
 *
 * 每次 checkGeeUse / GT4 / login 关键节点追加一行：
 * 解密后 error/message/data、direct 判定、GT4 回调、异常栈。
 * RELEASE 构建为 no-op（不落任何诊断）。
 *
 * 不写入任何凭据：只记录业务码与布尔/字符串形态，不打印 token/nonce/headerSign/手机号。
 */
public final class Gt4Diag {
    public static final String NAME = "gt4_diag.txt";

    private static volatile File dir;

    private Gt4Diag() {}

    public static void init(Context context) {
        if (!com.campus.rollrun.BuildConfig.DEBUG) return; // RELEASE: 整个类在 R8 后为 no-op
        if (context == null) return;
        try {
            Context app = context.getApplicationContext();
            File ext = app.getExternalFilesDir(null);
            File d = ext != null ? ext : app.getFilesDir();
            if (d != null) {
                if (!d.exists()) d.mkdirs();
                dir = d;
            }
        } catch (Throwable ignored) {
            // Diagnostics must never break the login flow.
        }
    }

    public static String path() {
        File d = dir;
        return d == null ? null : new File(d, NAME).getAbsolutePath();
    }

    public static void append(String tag, String detail) {
        if (!com.campus.rollrun.BuildConfig.DEBUG) return;
        try {
            File d = dir;
            if (d == null) return;
            FileWriter w = new FileWriter(new File(d, NAME), true);
            w.write(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date())
                    + " [" + tag + "] " + detail + "\n");
            w.close();
        } catch (Throwable ignored) {
            // Diagnostics must never break the login flow.
        }
    }

    public static void exception(String tag, Throwable t) {
        if (!com.campus.rollrun.BuildConfig.DEBUG) return;
        if (t == null) {
            append(tag, "exception: <null>");
            return;
        }
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        append(tag, "exception: " + sw);
    }
}

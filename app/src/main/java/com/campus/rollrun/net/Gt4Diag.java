package com.campus.rollrun.net;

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
 * 每次 checkGeeUse / GT4 / login 关键节点追加一行到 {@code /sdcard/Download/gt4_diag.txt}：
 * 解密后 error/message/data、direct 判定、GT4 回调、异常栈。
 * RELEASE 构建为 no-op（不落任何诊断）。
 *
 * 不写入任何凭据：只记录业务码与布尔/字符串形态，不打印 token/nonce/headerSign/手机号。
 */
public final class Gt4Diag {
    public static final String PATH = "/sdcard/Download/gt4_diag.txt";

    private Gt4Diag() {}

    public static void append(String tag, String detail) {
        if (!com.campus.rollrun.BuildConfig.DEBUG) return;
        try {
            File f = new File(PATH);
            File parent = f.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            FileWriter w = new FileWriter(f, true);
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

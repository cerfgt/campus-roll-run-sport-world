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
    private static volatile Context appCtx;
    private static volatile android.net.Uri dlUri;

    private Gt4Diag() {}

    public static void init(Context context) {
        if (!com.campus.rollrun.BuildConfig.DEBUG
                && !com.campus.rollrun.BuildConfig.DEBUG_DIAG) return; // RELEASE: 整个类在 R8 后为 no-op；V99 RELEASE-DIAG 放行
        if (context == null) return;
        try {
            Context app = context.getApplicationContext();
            appCtx = app;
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
        if (!com.campus.rollrun.BuildConfig.DEBUG
                && !com.campus.rollrun.BuildConfig.DEBUG_DIAG) return;
        try {
            File d = dir;
            if (d == null) return;
            FileWriter w = new FileWriter(new File(d, NAME), true);
            String line = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date())
                    + " [" + tag + "] " + detail + "\n";
            w.write(line);
            w.close();
            appendDownload(line);
        } catch (Throwable ignored) {
            // Diagnostics must never break the login flow.
        }
    }

    public static void exception(String tag, Throwable t) {
        if (!com.campus.rollrun.BuildConfig.DEBUG
                && !com.campus.rollrun.BuildConfig.DEBUG_DIAG) return;
        if (t == null) {
            append(tag, "exception: <null>");
            return;
        }
        StringWriter sw = new StringWriter();
        t.printStackTrace(new PrintWriter(sw));
        append(tag, "exception: " + sw);
    }

    /** V100: also mirror the diagnostic line into /sdcard/Download/gt4_diag.txt (MediaStore, API 29+). */
    private static void appendDownload(String line) {
        try {
            if (appCtx == null) return;
            if (android.os.Build.VERSION.SDK_INT < 29) return;
            if (dlUri == null) dlUri = findOrCreateDownloadUri();
            if (dlUri == null) return;
            java.io.OutputStream os = appCtx.getContentResolver().openOutputStream(dlUri, "wa");
            if (os == null) return;
            os.write(line.getBytes("UTF-8"));
            os.close();
        } catch (Throwable ignored) {
            try {
                if (dlUri != null && appCtx != null) {
                    java.io.OutputStream os2 = appCtx.getContentResolver().openOutputStream(dlUri, "wt");
                    if (os2 != null) { os2.write(line.getBytes("UTF-8")); os2.close(); }
                }
            } catch (Throwable ignored2) { }
        }
    }

    private static android.net.Uri findOrCreateDownloadUri() {
        try {
            android.content.ContentResolver cr = appCtx.getContentResolver();
            android.net.Uri coll = android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI;
            android.database.Cursor c = cr.query(coll, new String[]{android.provider.MediaStore.MediaColumns._ID},
                    android.provider.MediaStore.MediaColumns.DISPLAY_NAME + "=? AND " + android.provider.MediaStore.MediaColumns.RELATIVE_PATH + " LIKE ?",
                    new String[]{NAME, "Download%"}, null);
            if (c != null) {
                try {
                    if (c.moveToFirst()) {
                        long id = c.getLong(0);
                        return android.content.ContentUris.withAppendedId(coll, id);
                    }
                } finally { c.close(); }
            }
            android.content.ContentValues cv = new android.content.ContentValues();
            cv.put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, NAME);
            cv.put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "text/plain");
            cv.put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS);
            return cr.insert(coll, cv);
        } catch (Throwable t) {
            return null;
        }
    }
}

package com.campus.rollrun.net;

import android.os.Build;
import android.util.DisplayMetrics;
import android.content.Context;
import android.content.pm.PackageInfo;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.util.Locale;

/**
 * header 全集 + 设备指纹生成（GLM 速查表 §1 / §6）。
 * - DeviceId 优先 DataStore deviceOAID（安装时 md5Old 生成一次固存）。
 * - isRoot 六项检测原样复刻。
 */
public final class Device {

    private Device() {}

    public static String deviceName() {
        String manufacturer = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.trim();
        String model = Build.MODEL == null ? "" : Build.MODEL.trim();
        String name;
        if (model.toLowerCase(Locale.US).startsWith(manufacturer.toLowerCase(Locale.US))) {
            name = model;
        } else {
            name = (manufacturer + " " + model).trim();
        }
        if (name.isEmpty()) return "unknown";
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }

    public static String osVersion() { return Build.VERSION.RELEASE; }

    public static String cpuModel() {
        return Build.SUPPORTED_ABIS.length > 0 ? Build.SUPPORTED_ABIS[0] : "";
    }

    public static String physicPixel(Context c) {
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        return dm.widthPixels + "x" + dm.heightPixels;
    }

    public static String logicPixel(Context c) {
        DisplayMetrics dm = c.getResources().getDisplayMetrics();
        return Math.round(dm.widthPixels / dm.density) + "x" + Math.round(dm.heightPixels / dm.density);
    }

    public static long installTime(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.firstInstallTime;
        } catch (Exception e) { return 0L; }
    }

    public static long updateTime(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.lastUpdateTime;
        } catch (Exception e) { return 0L; }
    }

    /** 六项 root 检测（任一命中 = 1）。 */
    public static int isRoot() {
        if (Build.TAGS != null && Build.TAGS.contains("test-keys")) return 1;
        if (new File("/system/app/Superuser.apk").exists()) return 1;
        String[] dirs = {"/system/bin", "/system/xbin", "/system/sbin", "/sbin", "/vendor/bin"};
        for (String d : dirs) if (new File(d, "su").exists()) return 1;
        if (execHasOutput("/system/xbin/which", "su")) return 1;
        if (execHasOutput("busybox", "df")) return 1;
        try {
            File f = new File("/data/su_test");
            if (f.exists() && f.canWrite()) {
                java.nio.file.Files.write(f.toPath(), "test_ok".getBytes());
                String s = new String(java.nio.file.Files.readAllBytes(f.toPath()));
                if ("test_ok".equals(s.trim())) return 1;
            }
        } catch (Exception ignored) {}
        return 0;
    }

    private static boolean execHasOutput(String... cmd) {
        Process p = null;
        try {
            p = new ProcessBuilder(cmd).start();
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            String line = r.readLine();
            r.close();
            return line != null && !line.trim().isEmpty();
        } catch (Exception e) {
            return false;
        } finally {
            if (p != null) p.destroy();
        }
    }
}

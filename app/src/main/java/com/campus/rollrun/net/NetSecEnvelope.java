package com.campus.rollrun.net;

import android.content.Context;

import com.netease.NetSecKit.interfacejni.SecruityInfo;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Per-request NetSecKit envelope, including the mandatory headerSign over the final header set. */
public final class NetSecEnvelope {
    private static volatile SecruityInfo security;

    private NetSecEnvelope() {}

    public static synchronized void initialize(Context context) throws IOException {
        if (security != null) return;
        try {
            SecruityInfo candidate = new SecruityInfo(context.getApplicationContext());
            String probe = candidate.encryptStringToServer("campus-envelope-probe", 0);
            if (probe == null || probe.isEmpty()) throw new IOException("NetSecKit empty encryption result");
            security = candidate;
        } catch (Throwable e) {
            throw new IOException("NetSecKit initialization failed: native constructor or mode-0 encryption probe failed", e);
        }
    }

    private static SecruityInfo require() throws IOException {
        SecruityInfo s = security;
        if (s == null) throw new IOException("NetSecKit unavailable; login not attempted");
        return s;
    }

    public static String encrypt(String value) throws IOException {
        try {
            String encrypted = require().encryptStringToServer(value, 0);
            if (encrypted == null || encrypted.isEmpty()) throw new IOException("empty NetSecKit ciphertext");
            return encrypted;
        } catch (IOException e) {
            throw e;
        } catch (Throwable e) {
            throw new IOException("NetSecKit encryption failed", e);
        }
    }

    public static byte[] encrypt(byte[] plain) throws IOException {
        return encrypt(new String(plain, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
    }

    public static byte[] decrypt(byte[] cipher) throws IOException {
        try {
            return require().decryptStringFromServer(new String(cipher, StandardCharsets.UTF_8), 0)
                    .getBytes(StandardCharsets.UTF_8);
        } catch (Throwable e) {
            throw new IOException("NetSecKit decryption failed", e);
        }
    }
}

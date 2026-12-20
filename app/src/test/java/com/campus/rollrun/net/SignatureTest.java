package com.campus.rollrun.net;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** 签名算法 JVM 单测（与原包 core/o00O00O.java 行为对照）。 */
public final class SignatureTest {

    @Test public void sortedStringCaseInsensitiveAndSkipsSignature() {
        Map<String, Object> m = new HashMap<>();
        m.put("B", 2);
        m.put("a", 1);
        m.put("signature", "xxx");
        m.put("Signature", "yyy");
        m.put("c", null);
        assertEquals("a=1&B=2", Signature.sortedString(m));
    }

    @Test public void tokenSignKeyOrder() {
        // 三键排序后 = timeStamp,token,uid；盐固定串，MD5 小写。
        String s = Signature.tokenSign(1700000000000L, "tok", 100, "SALT");
        assertEquals(Signature.md5Lower("timeStamp=1700000000000&token=tok&uid=100SALT"), s);
        assertEquals(s, s.toLowerCase());
    }

    @Test public void md5KnownVector() {
        assertEquals("900150983cd24fb0d6963f7d28e17f72", Signature.md5Lower("abc"));
        assertEquals("900150983CD24FB0D6963F7D28E17F72", Signature.md5Upper("abc"));
    }

    @Test public void signatureAppendsSaltWithoutSeparator() {
        Map<String, Object> m = new TreeMap<>();
        m.put("k", "v");
        assertEquals(Signature.md5Lower("k=v&" + Signature.FIXED_SALT),
                Signature.signature(m, Signature.FIXED_SALT));
        assertEquals("k=v", Signature.originalSign(m));
    }

    @Test public void sendCodeSignSorted() {
        String sig = Signature.sendCodeSign("13800138000", 1, "uuid-1", "S");
        assertEquals(Signature.md5Lower("phone=13800138000&type=1&uuid=uuid-1S"), sig);
    }

    @Test public void basicBeanSuccessCodes() {
        BasicBean<Object> b = new BasicBean<>();
        b.error = 10000; assertTrue(b.isSuccess());
        b.error = 10006; assertTrue(b.isSuccess());
        b.error = 11019; assertTrue(b.isSuccess());
        b.error = 0;     assertFalse(b.isSuccess());
        b.error = 18001; assertFalse(b.isSuccess());
    }
}

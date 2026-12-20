package com.campus.rollrun.net;

import java.util.ArrayList;
import java.util.List;

/**
 * V11-P4 GT4 运行时垫片。
 *
 * 来历：gt4-classes.jar 由原包 dump 的 dex 反编译而来，其字节码调用的是**原包 R8 混淆后的**
 * Kotlin stdlib 方法名：
 *   kotlin/text/StringsKt__StringsKt.o0000OO(CharSequence)CharSequence              // = trim
 *   kotlin/text/StringsKt__StringsKt.o000000(CharSequence,String[],Z,I,I,Object)List // = split$default
 * 本工程（-dontobfuscate）内置的是 Maven 版 kotlin-stdlib，只有真名 trim(String)、且无 split，
 * 而该类名已存在于 app dex，无法用额外 dex 补方法（类名冲突）。
 * 因此 P4 把 jar 内这两条 Methodref 的 owner/name 改指向本类（scripts/patch_gt4_jar.py），
 * 由本类以与原描述符完全一致的方式提供等价实现。
 */
public final class Gt4Shim {
    private Gt4Shim() {
    }

    /** Kotlin: CharSequence.trim(): CharSequence */
    public static CharSequence trim(CharSequence self) {
        if (self == null) return null;
        return self.toString().trim();
    }

    /**
     * Kotlin: CharSequence.split(vararg delimiters: String, ignoreCase: Boolean = false, limit: Int = 0): List<String>
     * 原调用点是 $default 形式，实参表 (self, delimiters[], ignoreCase, limit, mask, marker)；
     * mask 位 2/4 分别表示 ignoreCase/limit 取默认值。
     */
    public static List<String> split(CharSequence self, String[] delimiters, boolean ignoreCase,
                                     int limit, int mask, Object marker) {
        String s = self == null ? "" : self.toString();
        boolean ic = (mask & 2) != 0 ? false : ignoreCase;
        int lim = (mask & 4) != 0 ? 0 : limit;
        int max = lim <= 0 ? Integer.MAX_VALUE : lim;

        List<String> out = new ArrayList<>();
        if (delimiters == null || delimiters.length == 0) {
            out.add(s);
            return out;
        }
        int start = 0;
        while (out.size() < max - 1) {
            int best = -1;
            int bestLen = 0;
            for (String d : delimiters) {
                if (d == null || d.isEmpty()) continue;
                int hit = indexOf(s, d, start, ic);
                if (hit >= 0 && (best < 0 || hit < best || (hit == best && d.length() > bestLen))) {
                    best = hit;
                    bestLen = d.length();
                }
            }
            if (best < 0) break;
            out.add(s.substring(start, best));
            start = best + bestLen;
        }
        out.add(s.substring(start));
        return out;
    }

    private static int indexOf(String hay, String needle, int from, boolean ignoreCase) {
        if (!ignoreCase) return hay.indexOf(needle, from);
        int n = needle.length();
        for (int p = Math.max(0, from); p + n <= hay.length(); p++) {
            if (hay.regionMatches(true, p, needle, 0, n)) return p;
        }
        return -1;
    }
}
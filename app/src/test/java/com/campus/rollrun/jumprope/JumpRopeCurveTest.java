package com.campus.rollrun.jumprope;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class JumpRopeCurveTest {
    @Test public void cadenceIsSeededBoundedAndMonotonic() {
        JumpRopeCurve a = new JumpRopeCurve(42L, 60_000L);
        JumpRopeCurve b = new JumpRopeCurve(42L, 60_000L);
        assertEquals(a.countAt(59_999L), b.countAt(59_999L));
        assertTrue(a.countAt(60_000L) >= 90);
        assertTrue(a.countAt(60_000L) <= 180);
        long previous = -1;
        for (long at = 0; at <= 60_000L; at += 137L) {
            long count = a.countAt(at);
            assertTrue(count >= previous);
            previous = count;
        }
        assertEquals(0, a.countAt(-1));
        assertEquals(a.countAt(60_000L), a.countAt(120_000L));
    }
}

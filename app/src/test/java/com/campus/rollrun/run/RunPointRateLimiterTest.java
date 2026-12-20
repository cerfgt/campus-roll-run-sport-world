package com.campus.rollrun.run;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** V38-D3: 点位获取频控（5 分钟内 <= 3 次，需错峰）行为回归。 */
public final class RunPointRateLimiterTest {

    @Test public void allowsThreePerWindowThenBlocksAndReportsStaggerWait() {
        RunPointRateLimiter rl = new RunPointRateLimiter(3, 300_000L);
        long t = 1_000_000L;
        assertTrue(rl.tryAcquire(t));
        assertTrue(rl.tryAcquire(t + 1_000));
        assertTrue(rl.tryAcquire(t + 2_000));
        // 第 4 次在窗口内必须被拒
        assertFalse(rl.tryAcquire(t + 3_000));
        // 最早一次 (t) 在 t+300000 才过期 → 等待 297000ms
        assertEquals(297_000L, rl.waitMillis(t + 3_000));
        assertEquals(3, rl.countInWindow(t + 3_000));
    }

    @Test public void windowSlidesAndReallowsAfterOldestExpires() {
        RunPointRateLimiter rl = new RunPointRateLimiter(3, 300_000L);
        assertTrue(rl.tryAcquire(0));
        assertTrue(rl.tryAcquire(60_000));
        assertTrue(rl.tryAcquire(120_000));
        assertFalse(rl.tryAcquire(130_000));
        // 0ms 的那次在 300000ms 过期，300001ms 时窗口内剩 2 次 → 允许
        assertTrue(rl.tryAcquire(300_001));
        assertEquals(3, rl.countInWindow(300_001));
    }

    @Test public void defaultsAreThreeCallsPerFiveMinutes() {
        RunPointRateLimiter rl = new RunPointRateLimiter();
        assertEquals(3, RunPointRateLimiter.DEFAULT_MAX_CALLS);
        assertEquals(300_000L, RunPointRateLimiter.DEFAULT_WINDOW_MS);
        long t = 42L;
        assertTrue(rl.tryAcquire(t));
        assertTrue(rl.tryAcquire(t));
        assertTrue(rl.tryAcquire(t));
        assertFalse(rl.tryAcquire(t));
        assertEquals(300_000L, rl.waitMillis(t));
    }
}

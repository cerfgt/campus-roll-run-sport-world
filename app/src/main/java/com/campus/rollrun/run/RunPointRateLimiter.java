package com.campus.rollrun.run;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * V38-D3: server run-point fetch throttle.
 *
 * The original client's credit-run points endpoint (api/v560/get/&lt;n&gt;/distance) carries a
 * server-side rate limit of roughly 3 fetches per 5 minutes. Exceeding it burns the window
 * (subsequent fetches answer errors), so the client must never issue more than {@code maxCalls}
 * fetches inside any rolling {@code windowMs} window and must stagger the remainder by reporting
 * how many milliseconds the caller has to wait.
 *
 * Pure-Java (no Android deps) so it is unit-testable on the JVM.
 */
public final class RunPointRateLimiter {
    public static final int DEFAULT_MAX_CALLS = 3;
    public static final long DEFAULT_WINDOW_MS = 5 * 60 * 1000L;

    private final int maxCalls;
    private final long windowMs;
    private final Deque<Long> stamps = new ArrayDeque<>();

    public RunPointRateLimiter() {
        this(DEFAULT_MAX_CALLS, DEFAULT_WINDOW_MS);
    }

    public RunPointRateLimiter(int maxCalls, long windowMs) {
        if (maxCalls <= 0 || windowMs <= 0) throw new IllegalArgumentException("invalid rate-limit bounds");
        this.maxCalls = maxCalls;
        this.windowMs = windowMs;
    }

    /** Milliseconds the caller must wait before the next fetch is allowed; 0 means allowed now. */
    public synchronized long waitMillis(long now) {
        prune(now);
        if (stamps.size() < maxCalls) return 0;
        long wait = stamps.peekFirst() + windowMs - now;
        return wait > 0 ? wait : 0;
    }

    /** Reserve one fetch slot at {@code now}. Returns false if the rolling window is already full. */
    public synchronized boolean tryAcquire(long now) {
        prune(now);
        if (stamps.size() >= maxCalls) return false;
        stamps.addLast(now);
        return true;
    }

    /** Number of fetches currently counted inside the rolling window (for diagnostics/tests). */
    public synchronized int countInWindow(long now) {
        prune(now);
        return stamps.size();
    }

    private void prune(long now) {
        while (!stamps.isEmpty() && stamps.peekFirst() + windowMs <= now) stamps.pollFirst();
    }
}

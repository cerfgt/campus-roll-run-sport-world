package com.campus.rollrun.run;

import static org.junit.Assert.*;
import org.junit.Test;

public class RunModeTest {
    @Test public void exposesEveryActiveRunFormWithExactSportTypeAndPolicy() {
        assertEquals(6, RunMode.values().length);
        assertSame(RunMode.CREDIT_RANDOM, RunMode.of(1, 0));
        assertSame(RunMode.CREDIT_SEQUENCE, RunMode.of(1, 1));
        assertSame(RunMode.CREDIT_DESTINATION, RunMode.of(1, 2));
        assertSame(RunMode.FREE, RunMode.of(4, 0));
        assertSame(RunMode.INDOOR, RunMode.of(5, 0));
        assertSame(RunMode.OUTDOOR, RunMode.of(6, 0));
        assertEquals("计分跑·随机", RunMode.CREDIT_RANDOM.displayName());
        assertThrows(IllegalArgumentException.class, () -> RunMode.of(4, 1));
        assertThrows(IllegalArgumentException.class, () -> RunMode.of(2, 0));
    }
}

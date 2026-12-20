package com.campus.rollrun.jumprope;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public final class AiSportSessionPlanTest {
    @Test public void sitUpTargetUsesHumanCadenceAndExactTarget() {
        AiSportSessionPlan plan = AiSportSessionPlan.create(
                AiSportCatalog.require(1), AiSportMode.COUNT, 50, 42L);

        assertEquals(50, plan.targetCount);
        assertEquals(50, plan.curve.total());
        double cadence = plan.targetCount * 60_000.0 / plan.durationMillis;
        assertTrue("cadence=" + cadence, cadence >= 30.0 && cadence <= 60.0);
        assertTrue("10s count=" + plan.curve.countAt(10_000L),
                plan.curve.countAt(10_000L) >= 4 && plan.curve.countAt(10_000L) <= 10);
    }

    @Test public void everyCountedSportHasDefaultTargetAndBoundedMonotonicCurve() {
        assertEquals(50, AiSportSessionPlan.defaultTarget(AiSportCatalog.require(1)));
        assertEquals(100, AiSportSessionPlan.defaultTarget(AiSportCatalog.require(2)));
        for (AiSport sport : AiSportCatalog.all()) {
            if (sport.onlyTime) continue;
            int target = AiSportSessionPlan.defaultTarget(sport);
            AiSportSessionPlan plan = AiSportSessionPlan.create(
                    sport, AiSportMode.COUNT, target, 1_000L + sport.sportId);
            double cadence = target * 60_000.0 / plan.durationMillis;
            assertTrue(sport.sdkName + " target", target > 0);
            assertEquals(0L, plan.durationMillis % 1_000L);
            assertEquals(target, plan.curve.total());
            assertTrue(sport.sdkName + " cadence=" + cadence,
                    cadence >= AiSportSessionPlan.minimumCadence(sport)
                            && cadence <= AiSportSessionPlan.maximumCadence(sport));
            long previous = 0;
            for (long at = 0; at <= plan.durationMillis; at += 137L) {
                long current = plan.curve.countAt(at);
                assertTrue(current >= previous && current <= target);
                previous = current;
            }
        }
    }

    @Test public void targetInputIsTrimmedAndFreeModeMayBeUnlimited() {
        assertEquals(50, AiSportSessionPlan.parseTarget(" 50 ", AiSportMode.COUNT));
        assertEquals(100, AiSportSessionPlan.parseTarget("100", AiSportMode.FREE));
        assertEquals(0, AiSportSessionPlan.parseTarget("", AiSportMode.FREE));
    }

    @Test public void invalidCountTargetIsRejectedBeforeSessionStarts() {
        String[] invalid = {"", "0", "-1", "abc", "100001"};
        for (String value : invalid) {
            try {
                AiSportSessionPlan.parseTarget(value, AiSportMode.COUNT);
                throw new AssertionError("accepted invalid target: " + value);
            } catch (IllegalArgumentException expected) {
                // Expected: the UI can show an input error instead of starting a bad session.
            }
        }
    }

    @Test public void timedAndDurationModesKeepSixtySecondProtocolWithoutTarget() {
        AiSportSessionPlan timer = AiSportSessionPlan.create(
                AiSportCatalog.require(1), AiSportMode.TIMER, 0, 42L);
        assertEquals(60_000L, timer.durationMillis);
        assertEquals(0, timer.targetCount);
        assertTrue(timer.curve.total() >= 30 && timer.curve.total() <= 60);
        assertTrue(timer.curve.countAt(10_000L) <= 10);

        AiSportSessionPlan duration = AiSportSessionPlan.create(
                AiSportCatalog.require(19), AiSportMode.DURATION, 0, 42L);
        assertEquals(60_000L, duration.durationMillis);
        assertEquals(0, duration.targetCount);
        assertEquals(null, duration.curve);
    }

    @Test public void completionFollowsModeAndOptionalTarget() {
        AiSport sitUp = AiSportCatalog.require(1);
        AiSportSessionPlan count = AiSportSessionPlan.create(sitUp, AiSportMode.COUNT, 50, 42L);
        AiSportSessionPlan targetedFree = AiSportSessionPlan.create(sitUp, AiSportMode.FREE, 50, 42L);
        AiSportSessionPlan openFree = AiSportSessionPlan.create(sitUp, AiSportMode.FREE, 0, 42L);
        AiSportSessionPlan timer = AiSportSessionPlan.create(sitUp, AiSportMode.TIMER, 0, 42L);
        assertTrue(!count.shouldAutoFinish(AiSportMode.COUNT, count.durationMillis - 1));
        assertTrue(count.shouldAutoFinish(AiSportMode.COUNT, count.durationMillis));
        assertTrue(targetedFree.shouldAutoFinish(AiSportMode.FREE, targetedFree.durationMillis));
        assertTrue(!openFree.shouldAutoFinish(AiSportMode.FREE, openFree.durationMillis));
        assertTrue(timer.shouldAutoFinish(AiSportMode.TIMER, timer.durationMillis));
    }

    @Test public void freeModeWithoutTargetUsesOpenSessionAtHumanCadence() {
        AiSportSessionPlan plan = AiSportSessionPlan.create(
                AiSportCatalog.require(1), AiSportMode.FREE, 0, 42L);
        assertEquals(0, plan.targetCount);
        assertEquals(3_600_000L, plan.durationMillis);
        assertTrue(plan.curve.countAt(60_000L) >= 30);
        assertTrue(plan.curve.countAt(60_000L) <= 60);
        assertTrue(plan.curve.countAt(10_000L) <= 10);
    }

    @Test public void jumpRopeTargetUsesHumanCadenceAndExactTarget() {
        AiSportSessionPlan plan = AiSportSessionPlan.create(
                AiSportCatalog.require(2), AiSportMode.FREE, 100, 42L);

        assertEquals(100, plan.targetCount);
        assertEquals(100, plan.curve.total());
        double cadence = plan.targetCount * 60_000.0 / plan.durationMillis;
        assertTrue("cadence=" + cadence, cadence >= 90.0 && cadence <= 180.0);
        assertTrue("10s count=" + plan.curve.countAt(10_000L),
                plan.curve.countAt(10_000L) >= 15 && plan.curve.countAt(10_000L) <= 30);
    }
}

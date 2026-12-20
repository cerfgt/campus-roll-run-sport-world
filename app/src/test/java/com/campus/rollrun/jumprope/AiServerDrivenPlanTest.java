package com.campus.rollrun.jumprope;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * D4：计划构造只读服务端指标；D5：跳过等待的完整表单由服务端指标反推。
 */
public final class AiServerDrivenPlanTest {

    private static AiTargetProfile profile(int sportId, long number, int frequency, boolean onlyTime) {
        return AiTargetProfile.fromServer(sportId, 4242L, number, frequency, "srv", "1",
                onlyTime, "{}", 1L);
    }

    @Test public void countModeUsesServerTargetAndFrequency() {
        AiSport sitUp = AiSportCatalog.require(1);
        AiSportSessionPlan plan = AiSportSessionPlan.fromServer(
                sitUp, AiSportMode.COUNT, profile(1, 40, 45, false), 7L);
        assertEquals(40, plan.targetCount);
        assertEquals(54_000L, plan.durationMillis); // ceil(40*60/45)=54s
        assertEquals(40, plan.curve.total());
        assertEquals(40, plan.curve.countAt(plan.durationMillis));
    }

    @Test public void timerModeDurationComesFromServerNotSixtySecondsConstant() {
        AiSport sitUp = AiSportCatalog.require(1);
        AiSportSessionPlan plan = AiSportSessionPlan.fromServer(
                sitUp, AiSportMode.TIMER, profile(1, 80, 80, false), 9L);
        assertEquals(0, plan.targetCount);
        assertEquals(60_000L, plan.durationMillis);
        assertTrue(plan.curve.countAt(60_000L) >= 75);
    }

    @Test public void durationSportConvertsServerSecondsAndNoCurve() {
        AiSport plank = AiSportCatalog.require(19);
        AiSportSessionPlan plan = AiSportSessionPlan.fromServer(
                plank, AiSportMode.DURATION, profile(19, 90L, 1, true), 3L);
        assertEquals(0, plan.targetCount);
        assertEquals(90_000L, plan.durationMillis); // 90 秒 × 1000（V64 F1）
        assertEquals(null, plan.curve);
    }

    @Test public void userOverrideKeepsServerFrequencyForDuration() {
        AiSport sitUp = AiSportCatalog.require(1);
        AiSportSessionPlan plan = AiSportSessionPlan.fromServer(
                sitUp, AiSportMode.COUNT, profile(1, 40, 30, false), 60, 5L);
        assertEquals(60, plan.targetCount);
        assertEquals(120_000L, plan.durationMillis); // 60 次 ÷ 30 次/分
    }

    @Test public void sportMismatchAndMissingProfileAreRejected() {
        AiSport sitUp = AiSportCatalog.require(1);
        try {
            AiSportSessionPlan.fromServer(sitUp, AiSportMode.COUNT, profile(2, 40, 30, false), 1L);
            throw new AssertionError("accepted mismatched sportId");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("mismatch"));
        }
        try {
            AiSportSessionPlan.fromServer(sitUp, AiSportMode.COUNT, null, 1L);
            throw new AssertionError("accepted null profile");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("required"));
        }
    }

    @Test public void skipProducesCompleteFormFromServerTarget() {
        AiSport sitUp = AiSportCatalog.require(1);
        AiTargetProfile srv = profile(1, 40, 45, false);
        AiSportSessionPlan plan = AiSportSessionPlan.fromServer(sitUp, AiSportMode.COUNT, srv, 11L);
        JumpRopePayload payload = JumpRopePayload.forServerTarget(
                sitUp, AiSportMode.COUNT, srv, 1_796_580_000_000L);
        // 跳过等待：score 直接等于服务端目标，而不是 elapsed 进度
        assertEquals(40L, payload.score);
        assertEquals(plan.durationMillis, payload.timeConsume);
        assertEquals(45L, payload.speed);
        assertEquals(4242, payload.taskId);
        assertEquals(2, payload.type);
        assertTrue(payload.consume, Double.parseDouble(payload.consume) > 0);
    }

    @Test public void skipForDurationSportUploadsConvertedSecondsAsMillis() {
        AiSport plank = AiSportCatalog.require(19);
        JumpRopePayload payload = JumpRopePayload.forServerTarget(
                plank, AiSportMode.DURATION, profile(19, 120L, 1, true), 1L);
        assertEquals(120_000L, payload.score);    // V64 F1：120 秒 → 120000ms
        assertEquals(120_000L, payload.timeConsume);
        assertEquals(0L, payload.speed);
        assertEquals(3, payload.type);
    }

    @Test public void skipRejectsMissingServerProfile() {
        try {
            JumpRopePayload.forServerTarget(AiSportCatalog.require(1), AiSportMode.COUNT, null, 1L);
            throw new AssertionError("accepted null profile on skip");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("required"));
        }
    }
}

package com.campus.rollrun.jumprope;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.Test;
import java.util.Map;

public final class JumpRopePayloadTest {
    @Test public void freeModeUsesProtocolTypesAndConsistentDerivedFields() {
        JumpRopePayload value = JumpRopePayload.create(2, true, 137, 61_250L,
                1_700_000_000_000L, "record-uuid", 19);
        Map<String, Object> body = value.toBody();
        assertEquals(9, body.size());
        assertEquals(2, body.get("sportId"));
        assertEquals(4, body.get("type"));
        assertEquals("137", body.get("score"));
        assertEquals(61_250L, body.get("timeConsume"));
        // Original speedCount uses integer division before multiplying by 60.
        assertEquals("120", body.get("speed"));
        assertEquals("27.4", body.get("consume"));
        assertEquals(1_700_000_000_000L, body.get("scoreDate"));
        assertEquals("record-uuid", body.get("uuid"));
        assertEquals(19, body.get("taskId"));
        assertFalse(body.containsKey("signature"));
    }

    @Test public void everySportAndApplicableModeUsesExactNineFieldTemplate() {
        java.util.List<String> keys = java.util.Arrays.asList("sportId", "type", "score",
                "timeConsume", "speed", "consume", "scoreDate", "uuid", "taskId");
        for (AiSport sport : AiSportCatalog.all()) {
            AiSportMode[] modes = sport.onlyTime
                    ? new AiSportMode[]{AiSportMode.DURATION, AiSportMode.FREE}
                    : new AiSportMode[]{AiSportMode.TIMER, AiSportMode.COUNT, AiSportMode.FREE};
            for (AiSportMode mode : modes) {
                long score = sport.onlyTime ? 60_000L : 137L;
                JumpRopePayload value = JumpRopePayload.create(sport, mode, score, 61_250L,
                        1_700_000_000_000L, sport.sdkName + "-uuid", 19);
                Map<String, Object> body = value.toBody();
                int expectedType = mode == AiSportMode.TIMER ? 1 : mode == AiSportMode.COUNT ? 2
                        : mode == AiSportMode.DURATION ? 3 : 4;
                assertEquals(keys, new java.util.ArrayList<>(body.keySet()));
                assertEquals(sport.sportId, body.get("sportId"));
                assertEquals(expectedType, body.get("type"));
                assertEquals(String.valueOf(score), body.get("score"));
                assertEquals(61_250L, body.get("timeConsume"));
                assertEquals(sport.onlyTime ? "0" : "120", body.get("speed"));
                String calories = sport.sportId == 16 ? "0" : sport.sportId == 2 ? "27.4"
                        : sport.sportId == 19 ? "9.0" : "39.1";
                assertEquals(sport.sdkName + " calories", calories, body.get("consume"));
                assertEquals(1_700_000_000_000L, body.get("scoreDate"));
                assertEquals(sport.sdkName + "-uuid", body.get("uuid"));
                assertEquals(19, body.get("taskId"));
                assertEquals(sport.displayName, value.sportName);
            }
        }
    }

    @Test public void skipBuildsFromCurrentCurveWithoutWaitingForMinute() {
        long seed = 1_700_000_000_000L;
        JumpRopePayload value = JumpRopePayload.forSession(AiSportCatalog.require(2),
                AiSportMode.FREE, seed, 60_000L, 5_000L, seed, 0);
        assertEquals(new JumpRopeCurve(seed, 60_000L).countAt(5_000L), value.score);
        assertEquals(5_000L, value.timeConsume);
        assertEquals(4, value.type);
        assertFalse(value.uuid.isEmpty());
        assertEquals(value.uuid, JumpRopePayload.forSession(AiSportCatalog.require(2),
                AiSportMode.FREE, seed, 60_000L, 5_000L, seed, 0).uuid);
    }

    @Test public void plannedCountSessionUsesExactTargetCurve() {
        AiSport sport = AiSportCatalog.require(1);
        AiSportSessionPlan plan = AiSportSessionPlan.create(
                sport, AiSportMode.COUNT, 50, 42L);
        JumpRopePayload value = JumpRopePayload.forSession(
                sport, AiSportMode.COUNT, plan, 10_000L, 1_700_000_000_000L, 0);
        assertEquals(plan.curve.countAt(10_000L), value.score);
        assertEquals(50, plan.targetCount);
        assertEquals(2, value.type);
        assertEquals(10_000L, value.timeConsume);
    }

    @Test public void mediaLinkUsesServerRecordIdAndOssUrl() {
        Map<String, Object> body = JumpRopePayload.mediaLink(4567L, "https://oss.example/video.mp4");
        assertEquals("4567", body.get("id"));
        assertEquals("https://oss.example/video.mp4", body.get("exerciseMediaUrl"));
        assertEquals(2, body.size());
    }
}

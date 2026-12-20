package com.campus.rollrun.jumprope;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * D4：目标指标必须来自服务端字段，字段缺失时 fail-closed（禁止本地合成）。
 */
public final class AiTargetProfileTest {

    private static AiTargetProfile jumpRope() {
        return AiTargetProfile.fromServer(2, 880123L, 100, 120, "跳绳", "1", false,
                "{\"number\":100,\"frequency\":120}", 1_796_580_000_000L);
    }

    @Test public void countProfileDerivesDurationAndSpeedFromServerFields() {
        AiTargetProfile profile = jumpRope();
        assertEquals(2, profile.sportId);
        assertEquals(880123L, profile.taskId);
        assertEquals(100, profile.targetCount());
        assertEquals(50_000L, profile.durationMillis()); // 100 次 ÷ 120 次/分 = 50 秒
        assertEquals(120L, profile.speed());
        assertEquals(AiTargetProfile.SOURCE_SERVER, AiTargetProfile.SOURCE_SERVER);
    }

    @Test public void mappedFieldsAreTheExactUploadKeys() {
        java.util.Map<String, Object> mapped = jumpRope().mappedUploadFields();
        assertEquals(100L, ((Number) mapped.get("server.number")).longValue());
        assertEquals(120, ((Number) mapped.get("server.frequency")).intValue());
        assertEquals(880123L, ((Number) mapped.get("server.taskId(from aiTask)")).longValue());
        assertEquals(100, mapped.get("upload.score"));
        assertEquals(50_000L, mapped.get("upload.timeConsume"));
        assertEquals(120L, mapped.get("upload.speed"));
    }

    @Test public void missingServerMetricsAreRejectedInsteadOfSynthesised() {
        try {
            AiTargetProfile.fromServer(2, 0, 0, 120, "跳绳", "1", false, "{}", 0L);
            throw new AssertionError("accepted missing number");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("number"));
        }
        try {
            AiTargetProfile.fromServer(2, 0, 100, 0, "跳绳", "1", false, "{}", 0L);
            throw new AssertionError("accepted missing frequency");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("frequency"));
        }
        // V64 F1 反例：纯时长类秒数超上界（如服务端误发毫秒 120000 → 按秒解释 >24h）必须 fail-closed。
        try {
            AiTargetProfile.fromServer(19, 0, 120_000L, 1, "平板支撑", "3", true, "{}", 0L);
            throw new AssertionError("accepted implausible duration seconds");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("duration sport"));
        }
    }

    /** V64 F1：纯时长类（model=1）number=秒，V62 实采平板支撑 180 秒 → 180000ms。 */
    @Test public void durationSportConvertsServerSecondsToMillis() {
        AiTargetProfile plank = AiTargetProfile.fromServer(19, 666L, 180L, 3, "平板支撑", "1",
                true, "{\"number\":180,\"frequency\":3,\"model\":1}", 1L);
        assertEquals(0, plank.targetCount());
        assertEquals(180_000L, plank.durationMillis());
        assertEquals(0L, plank.speed());
        java.util.Map<String, Object> mapped = plank.mappedUploadFields();
        assertEquals(180L, ((Number) mapped.get("server.number")).longValue());
        assertEquals(180_000L, mapped.get("upload.timeConsume"));
        assertEquals(0L, mapped.get("upload.speed"));
    }

    /** V64 F1：坐位体前屈（id=16）同为 model=1，180 秒 → 180000ms。 */
    @Test public void sitAndReachUsesSameSecondToMillisConversion() {
        AiTargetProfile reach = AiTargetProfile.fromServer(16, 666L, 180L, 3, "坐位体前屈", "1",
                true, "{\"number\":180}", 1L);
        assertEquals(180_000L, reach.durationMillis());
        assertEquals(0, reach.targetCount());
    }

    @Test public void describeCarriesSourceForReport() {
        String text = jumpRope().describe();
        assertTrue(text, text.contains("source=server"));
        assertTrue(text, text.contains("number=100"));
        assertTrue(text, text.contains("frequency=120"));
        assertFalse(text.contains("apk_fallback"));
    }
}

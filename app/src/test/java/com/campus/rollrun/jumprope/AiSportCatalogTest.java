package com.campus.rollrun.jumprope;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

public final class AiSportCatalogTest {
    @Test public void containsAllTwentyProtocolMappingsInOrder() {
        String[] sdkNames = {"SitUp", "JumpRope", "PushUp", "JumpJack", "DeepSquat",
                "GluteBridge", "OneLegJump", "HalfSquatJump", "DeepSquatJump", "UpwardLeg",
                "TwoLegsJump", "ArmsRound", "AbdominalJump", "SitCycling", "ASLR",
                "SitAndReach", "Crunch", "Burpee", "Plank", "PulseUp"};
        List<AiSport> sports = AiSportCatalog.all();
        assertEquals(20, sports.size());
        for (int i = 0; i < sports.size(); i++) {
            AiSport sport = sports.get(i);
            assertEquals(i + 1, sport.sportId);
            assertEquals(sdkNames[i], sport.sdkName);
            assertFalse(sport.displayName.isEmpty());
            assertEquals(i + 1 == 16 || i + 1 == 19, sport.onlyTime);
        }
    }

    @Test public void lookupSupportsServerDisplayNameFallback() {
        assertEquals("跳绳", AiSportCatalog.require(2).displayName);
        AiSport unknown = AiSportCatalog.forRecord(101, "自定义平板支撑项目");
        assertEquals(101, unknown.sportId);
        assertEquals("自定义平板支撑项目", unknown.displayName);
        assertTrue(unknown.onlyTime);
    }
}

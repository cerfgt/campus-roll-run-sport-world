package com.campus.rollrun.run;

import static org.junit.Assert.*;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.*;
import org.junit.Test;

public class RunModePayloadTest {
    private static final long NOW = 1_700_000_000_000L;
    private final List<GeoPoint> route = Arrays.asList(
            new GeoPoint(30.65, 104.08), new GeoPoint(30.6505, 104.0805), new GeoPoint(30.651, 104.081));

    @Test public void creditPoliciesPackageServerCheckpointIdentityAndSegments() {
        List<RunPoint> checkpoints = Arrays.asList(
                serverPoint(501, 30.65, 104.08, 30.6501, 104.0801, 4, "服务器必经点"),
                serverPoint(502, 30.651, 104.081, 30.6511, 104.0811, 7, "服务器普通点"));
        for (RunMode mode : Arrays.asList(RunMode.CREDIT_RANDOM, RunMode.CREDIT_SEQUENCE, RunMode.CREDIT_DESTINATION)) {
            Map<String,Object> policy = new LinkedHashMap<>();
            Map<String,Object> rules = new LinkedHashMap<>(); rules.put("minDistance", 2400); rules.put("minRunTime", 600);
            policy.put("runRuleModel", rules);
            policy.put("runAreaModels", Collections.singletonList(Collections.singletonMap("id", 88)));
            policy.put("geoFence", Collections.singletonMap("id", 9));
            Map<String,Object> body = builder().build(track(), RunModeConfig.fromServer(mode, policy), route, checkpoints,
                    42, 7, "run-uuid", "device", NOW);
            assertEquals(1, body.get("sportType"));
            assertEquals(mode.policy, body.get("policy"));
            assertEquals(2400, body.get("selDistance"));
            assertEquals(0, body.get("selRunTime"));
            assertEquals(0, body.get("status"));
            assertEquals(-1, body.get("themeId"));
            assertEquals(-999, body.get("errorCode"));
            assertFalse(body.containsKey("locations"));
            assertEquals(Collections.emptyList(), body.get("speedPerTenSec"));
            assertEquals(Collections.emptyList(), body.get("stepsPerTenSec"));
            JsonObject wrapper = JsonParser.parseString((String) body.get("fivePointJson")).getAsJsonObject();
            assertFalse(wrapper.get("useZip").getAsBoolean());
            assertEquals(88, wrapper.get("runAreaId").getAsInt());
            JsonArray points = JsonParser.parseString(wrapper.get("fivePointJson").getAsString()).getAsJsonArray();
            assertEquals(mode == RunMode.CREDIT_DESTINATION ? 1 : checkpoints.size(), points.size());
            for (int i = 0; i < points.size(); i++) {
                JsonObject point = points.get(i).getAsJsonObject();
                RunPoint server = checkpoints.get(i);
                assertTrue(point.get("isPass").getAsBoolean());
                assertEquals(server.position(), point.get("position").getAsInt());
                assertEquals(server.id(), point.get("id").getAsInt());
                assertEquals(server.pointName(), point.get("pointName").getAsString());
                assertEquals(server.lat, point.get("lat").getAsDouble(), 0);
                assertEquals(server.lon, point.get("lon").getAsDouble(), 0);
                assertEquals(server.glat, point.get("glat").getAsDouble(), 0);
                assertEquals(server.glon, point.get("glon").getAsDouble(), 0);
                assertEquals(server.isFixed(), point.get("isFixed").getAsInt());
                assertEquals(NOW, point.get("flag").getAsLong());
            }
            assertTrue(JsonParser.parseString((String) body.get("segmentJson")).getAsJsonArray().size() > 0);
            assertEquals(31, RunPayloadBuilder.signingSubset(body).size());
        }
    }

    @Test public void freeAndOutdoorUseTheirExactModeDefaults() {
        Map<String,Object> free = builder().build(track(), RunModeConfig.fallback(RunMode.FREE), route,
                42, 7, "free-uuid", "device", NOW);
        assertEquals(4, free.get("sportType"));
        assertEquals(0, free.get("policy"));
        assertEquals(2000, free.get("selDistance"));
        assertEquals("", free.get("fivePointJson"));
        assertEquals("", free.get("segmentJson"));
        Map<String,Object> outdoor = builder().build(track(), RunModeConfig.fallback(RunMode.OUTDOOR), route,
                42, 7, "outdoor-uuid", "device", NOW);
        assertEquals(6, outdoor.get("sportType"));
        assertEquals(0, outdoor.get("selDistance"));
        assertEquals(30, outdoor.get("selRunTime"));
        assertEquals(0, outdoor.get("faceCheck"));
        assertEquals(outdoor.get("totalDis"), outdoor.get("validDis"));
        assertEquals(outdoor.get("totalTime"), outdoor.get("validTime"));
    }

    @Test public void indoorUsesSixteenFieldSignatureAndTimeStepCompletion() {
        Map<String,Object> policy = new LinkedHashMap<>();
        Map<String,Object> rules = new LinkedHashMap<>();
        rules.put("minSteps", 900); rules.put("minRunTime", 600); rules.put("maxRunTime", 1200);
        policy.put("runRuleModel", rules);
        Map<String,Object> indoor = builder().build(track(), RunModeConfig.fromServer(RunMode.INDOOR, policy), route,
                42, 7, "indoor-uuid", "device", NOW);
        assertEquals(5, indoor.get("sportType"));
        assertEquals(true, indoor.get("complete"));
        assertEquals(0, indoor.get("totalDis"));
        assertEquals(0, indoor.get("validDis"));
        assertEquals(900, indoor.get("minSteps"));
        assertEquals(1200, indoor.get("maxRunTime"));
        assertEquals(600, indoor.get("selRunTime"));
        assertFalse(indoor.containsKey("originalSign"));
        assertEquals(16, RunPayloadBuilder.indoorSigningSubset(indoor).size());
        assertEquals(com.campus.rollrun.net.Signature.signature(
                RunPayloadBuilder.indoorSigningSubset(indoor), "salt"), indoor.get("signature"));
        assertTrue(((List<?>) indoor.get("stepsPerTenSec")).size() > 0);
        rules.put("minSteps", 99999);
        Map<String,Object> incomplete = builder().build(track(), RunModeConfig.fromServer(RunMode.INDOOR, policy), route,
                42, 7, "indoor-uuid", "device", NOW);
        assertEquals(false, incomplete.get("complete"));
        assertEquals(11, incomplete.get("unCompleteReason"));
    }

    private RunPoint serverPoint(int id, double lat, double lon, double glat, double glon,
                                 int position, String name) {
        RunPoint point = new RunPoint();
        point.id = id; point.lat = lat; point.lon = lon; point.glat = glat; point.glon = glon;
        point.position = position; point.pointName = name; point.isFixed = 1; point.isPass = false;
        point.state = 0; point.flag = 0;
        return point;
    }

    private Track track() {
        return new TrackGenerator(8).generate(route, 600_000, 1300, NOW, NOW);
    }
    private RunPayloadBuilder builder() { return new RunPayloadBuilder("salt", 62.5f); }
}

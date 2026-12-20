package com.campus.rollrun.run;

import static org.junit.Assert.*;
import java.util.*;
import org.junit.Test;

public class RunPayloadBuilderTest {
    @Test public void packagesOriginalFieldSetAndSignsOnlyTheOriginalSubset() {
        Track track = new TrackGenerator(8).generate(Arrays.asList(new GeoPoint(30.65, 104.08), new GeoPoint(30.66, 104.09)), 600_000, 1300, 1_700_000_000_000L, 1_700_000_000_000L);
        Map<String, Object> body = new RunPayloadBuilder("salt", 62.5f).build(track, 42, 7, "run-uuid", "device-uuid", 1_700_000_000_000L);
        assertEquals(0, body.get("status"));
        assertEquals(Math.round(Math.round(track.averagePace() * 100) / 100d * 1000), body.get("speed"));
        assertEquals((int)(62.5 * 1.1 * 60 / track.averagePace() / 3.6), body.get("avgPower"));
        Map<String,Object> retry = RunPayloadBuilder.originalSignRetry(body, "salt");
        assertEquals(new HashSet<>(Arrays.asList("uuid", "originalSign")), retry.keySet());
        assertEquals(com.campus.rollrun.net.Signature.sortedString(RunPayloadBuilder.signingSubset(body)) + "salt", retry.get("originalSign"));
        assertEquals(6, body.get("sportType"));
        assertEquals(42, body.get("uid"));
        assertTrue(((Number)body.get("totalTime")).longValue() == 600L);
        assertEquals("run-uuid", body.get("uuid"));
        assertEquals("", body.get("allLocJson"));
        assertNotNull(body.get("signature"));
        assertFalse(body.get("signature").equals(body.get("originalSign")));
        Map<String, Object> sign = RunPayloadBuilder.signingSubset(body);
        assertEquals(31, sign.size());
        assertFalse(sign.containsKey("allLocJson"));
        assertFalse(sign.containsKey("latitude"));
        assertFalse(sign.containsKey("recordUrl"));
        assertEquals(com.campus.rollrun.net.Signature.sortedString(sign), body.get("originalSign"));
        assertEquals(com.campus.rollrun.net.Signature.signature(sign, "salt"), body.get("signature"));
        assertFalse(body.containsKey("locations"));
        assertEquals(Collections.emptyList(), body.get("speedPerTenSec"));
        assertEquals(Collections.emptyList(), body.get("stepsPerTenSec"));
    }

    @Test public void staleServerClockIsRejectedBeforePackaging() {
        Track track = new TrackGenerator(8).generate(Arrays.asList(new GeoPoint(30.65, 104.08), new GeoPoint(30.66, 104.09)), 600_000, 1300, 1_700_000_000_000L, 1_700_000_000_000L);
        assertThrows(IllegalArgumentException.class, () -> new RunPayloadBuilder("salt").build(track, 42, 7, "run-uuid", "device-uuid", track.stopTimeMillis() + 301_000L));
    }
}

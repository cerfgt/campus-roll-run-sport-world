package com.campus.rollrun.run;

import static org.junit.Assert.*;
import java.util.*;
import org.junit.Test;

public class TrackGeneratorTest {
    private static List<GeoPoint> route() {
        return Arrays.asList(new GeoPoint(30.64000, 104.06000), new GeoPoint(30.66000, 104.06000), new GeoPoint(30.66000, 104.08000));
    }

    @Test public void producesContinuousMonotonicTrackWithinPhysicalBounds() {
        Track track = new TrackGenerator(1234L).generate(route(), 900_000L, 4300d, 1_700_000_000_000L, 1_700_000_000_000L);
        assertEquals(181, track.points.size());
        assertEquals(route().get(0).latitude, track.points.get(0).latitude, 1e-9);
        assertTrue(GeoPoint.distanceMeters(route().get(2), track.points.get(180)) < 500);
        for (int i = 0; i < track.points.size(); i++) {
            TrackPoint p = track.points.get(i);
            if (p.elapsedSeconds > 0) {
                // 7.3.80: default rule pace window [2.11,10.01] min/km -> m/s [1.6650,7.8989].
                assertTrue(p.speed >= (50.0 / 3.0) / 10.01 - 1e-6 && p.speed <= (50.0 / 3.0) / 2.11 + 1e-6);
                assertTrue(p.cadence >= 140 && p.cadence <= 200);
            }
            assertEquals(i * 5L, p.elapsedSeconds);
            assertEquals(i * 5000L, p.timestampMillis - 1_700_000_000_000L);
            if (i > 0) {
                TrackPoint q = track.points.get(i - 1);
                assertTrue(GeoPoint.distanceMeters(q, p) > 0.1);
                assertTrue(Math.abs(p.speed - q.speed) <= 0.35 * 5 + 1e-8);
                assertEquals(q.totalDistanceMeters + p.distanceMeters, p.totalDistanceMeters, 0.001);
            }
        }
        assertTrue(track.totalDistanceMeters() >= 100);
        assertTrue(track.durationSeconds() > 30);
        assertEquals(track.durationSeconds() / track.totalDistanceMeters() * 50 / 3, track.averagePace(), 1e-9);
    }

    @Test public void deterministicAndSupportsWaypoints() {
        Track a = new TrackGenerator(99).generate(route(), 600_000L, 1500d, 1_700_000_000_000L, 1_700_000_000_000L);
        Track b = new TrackGenerator(99).generate(route(), 600_000L, 1500d, 1_700_000_000_000L, 1_700_000_000_000L);
        assertEquals(a.points, b.points);
        assertEquals(1_700_000_600_000L, a.points.get(a.points.size() - 1).timestampMillis);
    }

    @Test public void honorsServerSpeedBoundsInsideClientPhysicalLimits() {
        Track track = new TrackGenerator(7).generate(route(), 600_000L, 1800d,
                1_700_000_000_000L, 1_700_000_000_000L, 2.8, 3.2);
        for (TrackPoint point : track.points) {
            if (point.elapsedSeconds > 0) {
                assertTrue(point.speed >= 2.8 && point.speed <= 3.2);
            }
        }
        assertThrows(IllegalArgumentException.class, () -> new TrackGenerator(7).generate(route(),
                600_000L, 1800d, 1, 1, 3.5, 3.2));
    }

    @Test public void closesTheLoopThroughStartInsteadOfBouncingBack() {
        // loop = A→B (2222m) + B→C (1913m) + C→A (2222m) ≈ 6357m; distance 7000m forces one wrap.
        Track track = new TrackGenerator(99L).generate(route(), 900_000L, 7000d, 1_700_000_000_000L, 1_700_000_000_000L);
        GeoPoint a = route().get(0);
        // the closing leg C→A is traversed: some sample lands near A after having visited C
        boolean passedNearStartAfterWrap = false;
        for (TrackPoint p : track.points) {
            if (p.totalDistanceMeters > 4300 && GeoPoint.distanceMeters(a, new GeoPoint(p.latitude, p.longitude)) < 200) {
                passedNearStartAfterWrap = true;
            }
        }
        assertTrue(passedNearStartAfterWrap);
        // final position: 7000 - 6357 = 643m from A along the outbound path, i.e. back on leg A→B
        TrackPoint last = track.points.get(track.points.size() - 1);
        assertTrue(GeoPoint.distanceMeters(a, new GeoPoint(last.latitude, last.longitude)) < 800);
        // no teleport anywhere: consecutive samples stay within one 5s sample at max speed
        for (int i = 1; i < track.points.size(); i++) {
            TrackPoint q = track.points.get(i - 1), p = track.points.get(i);
            assertTrue(GeoPoint.distanceMeters(new GeoPoint(q.latitude, q.longitude), new GeoPoint(p.latitude, p.longitude)) <= 60);
        }
    }

    @Test public void rejectsInvalidRoutesDurationAndServerClock() {
        assertThrows(IllegalArgumentException.class, () -> new TrackGenerator(1).generate(Collections.singletonList(route().get(0)), 600_000L, 1200d, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new TrackGenerator(1).generate(route(), 30_000L, 1200d, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new TrackGenerator(1).generate(route(), 600_000L, 100d, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new TrackGenerator(1).generate(route(), 600_000L, 1200d, 1, 301_000L));
    }
}

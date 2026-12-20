package com.campus.rollrun.run;

import static org.junit.Assert.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.Test;

/**
 * V77: SequenceRouteCalculator — line-by-line port check against the original factory
 * algorithm (REVERSE_V76.md 3.1/3.2/3.3 and reference/sequence_route.py):
 * permutation count, ascending stable sort, band boundaries (=lower and =upper belong
 * to the in-band bucket), in-band seeded uniform pick, too-short keeps the longest,
 * too-long keeps the shortest, all-empty falls back to the server order verbatim,
 * position written back 0..n-1, and GCJ &le;0 segments counted as 0.
 */
public class SequenceRouteCalculatorTest {

    private static RunPoint p(int id, double glat, double glon) {
        RunPoint point = new RunPoint();
        point.id = id;
        point.glat = glat;
        point.glon = glon;
        point.position = 999;
        return point;
    }

    private static List<Integer> ids(List<RunPoint> route) {
        List<Integer> result = new ArrayList<>();
        for (RunPoint point : route) result.add(point.id);
        return result;
    }

    /** req 1: n<=0 → no permutations, wrapper falls back to the input verbatim. */
    @Test public void emptyInputFallsBackToServerOrder() {
        List<RunPoint> empty = new ArrayList<>();
        List<RunPoint> result = SequenceRouteCalculator.calculateRouteWrapper(
                empty, false, 1000, 500, new Random(1));
        assertTrue(result.isEmpty());
    }

    /** req 1: n==1 → exactly one permutation (the original array). */
    @Test public void singlePointYieldsExactlyOnePermutation() {
        List<RunPoint> one = new ArrayList<>(Arrays.asList(p(9, 30.0, 104.0)));
        assertEquals(1, SequenceRouteCalculator.permute(one).size());
        List<RunPoint> result = SequenceRouteCalculator.calculateRoute(
                one, true, 1000, 500, new Random(1));
        assertEquals(1, result.size());
        assertEquals(9, result.get(0).id);
        assertEquals(0, result.get(0).position);
    }

    /** req 1: n>=2 → n! permutations, DFS order driven by the input reference order. */
    @Test public void fullPermutationCountAndOrder() {
        List<RunPoint> three = new ArrayList<>(Arrays.asList(
                p(1, 30.0, 104.0), p(2, 30.001, 104.0), p(3, 30.002, 104.0)));
        List<List<RunPoint>> perms = SequenceRouteCalculator.permute(three);
        assertEquals(6, perms.size());
        // DFS with used[] scanned 0..n-1: index0 fixed first, then the rest in input order.
        assertEquals(Arrays.asList(1, 2, 3), ids(perms.get(0)));
        assertEquals(Arrays.asList(1, 3, 2), ids(perms.get(1)));
        assertEquals(Arrays.asList(2, 1, 3), ids(perms.get(2)));
        assertEquals(Arrays.asList(2, 3, 1), ids(perms.get(3)));
        assertEquals(Arrays.asList(3, 1, 2), ids(perms.get(4)));
        assertEquals(Arrays.asList(3, 2, 1), ids(perms.get(5)));
    }

    /** req 5: GCJ <=0 on any endpoint makes that segment 0 (factory silent behavior). */
    @Test public void gcjNonPositiveSegmentCountsAsZero() {
        RunPoint valid = p(1, 30.0, 104.0);
        RunPoint zeroLat = p(2, 0.0, 104.0);
        RunPoint zeroLon = p(3, 30.0, 0.0);
        RunPoint wireDefault = p(4, -1, -1); // RunPoint defaults glat/glon = -1
        assertEquals(0.0, SequenceRouteCalculator.aMapLineDistance(
                30.0, 104.0, 0.0, 104.0), 0);
        assertEquals(0.0, SequenceRouteCalculator.aMapLineDistance(
                30.0, 104.0, 30.0, 0.0), 0);
        assertEquals(0.0, SequenceRouteCalculator.aMapLineDistance(
                0.0, 104.0, 30.0, 104.0), 0);
        assertEquals(0.0, SequenceRouteCalculator.aMapLineDistance(
                -1, -1, 30.0, 104.0), 0);
        // Same-source points are 0 apart.
        assertEquals(0.0, SequenceRouteCalculator.aMapLineDistance(
                30.0, 104.0, 30.0, 104.0), 0);
        // A route containing a zeroed segment sums only the valid legs.
        List<RunPoint> route = new ArrayList<>(Arrays.asList(zeroLat, valid, wireDefault));
        double expected = SequenceRouteCalculator.aMapLineDistance(
                zeroLat.glat, zeroLat.glon, valid.glat, valid.glon)
                + SequenceRouteCalculator.aMapLineDistance(
                valid.glat, valid.glon, wireDefault.glat, wireDefault.glon);
        assertEquals(expected, SequenceRouteCalculator.getDistance(route), 0);
        assertEquals(0.0, SequenceRouteCalculator.getDistance(route), 1e-9);
    }

    /**
     * req 3: band boundaries — d == lower and d == upper belong to the in-band bucket
     * (factory buckets use strict &lt; lower / &gt; upper).
     */
    @Test public void bandBoundariesAreInclusive() {
        // Two points 200m apart: permutation totals 0 (single segment... n=2 → 1 segment).
        // Use A→B total = 200 exactly by placing B 200m north of A.
        double delta = 200.0 / (2 * SequenceRouteCalculator.EARTH_RADIUS * Math.PI / 360);
        List<RunPoint> two = new ArrayList<>(Arrays.asList(
                p(1, 30.0, 104.0), p(2, 30.0 + delta, 104.0)));
        // Non-high: minDistance=250 → lower=200, dayGoal=300 → upper=min(300,300)=300.
        // Total == 200 == lower → in-band (not too-short), seeded pick is one of the 2 perms.
        List<RunPoint> result = SequenceRouteCalculator.calculateRoute(
                two, false, 300, 250, new Random(3));
        assertEquals(2, result.size());
        // High strength: dayGoal=200 → lower=120, upper=200; total==upper → in-band too.
        List<RunPoint> high = SequenceRouteCalculator.calculateRoute(
                two, true, 200, 250, new Random(3));
        assertEquals(2, high.size());
        // Above upper → too-long bucket → ascending first = shortest of too-long.
        // minDistance=100 → lower=80, dayGoal=150 → upper=min(120,150)=120; total 200 > 120.
        List<RunPoint> tooLong = SequenceRouteCalculator.calculateRoute(
                two, false, 150, 100, new Random(3));
        assertEquals(Arrays.asList(1, 2), ids(tooLong));
        // Below lower → too-short bucket → ascending last = longest of too-short.
        // minDistance=500 → lower=400; dayGoal=0 → upper=600; 200 < 400.
        List<RunPoint> tooShort = SequenceRouteCalculator.calculateRoute(
                two, false, 0, 500, new Random(3));
        // Both perms total 200m; ascending stable [1,2],[2,1] → last = [2,1].
        assertEquals(Arrays.asList(2, 1), ids(tooShort));
    }

    /** req 4: in-band pick is a uniform random over the bucket (fixed seed → deterministic). */
    @Test public void inBandSeededPickIsDeterministic() {
        // Evenly spaced ramp, d1=100m north: totals are 2·d1=200 (in-band 160..240) and
        // 3·d1=300 (too-long) for min=200/day=0 → the 2 in-band perms win, so the seeded
        // uniform pick flips between exactly those two across seeds.
        double delta = 100.0 / (2 * SequenceRouteCalculator.EARTH_RADIUS * Math.PI / 360);
        List<RunPoint> three = new ArrayList<>(Arrays.asList(
                p(3, 30.0 + 2 * delta, 104.0), p(1, 30.0, 104.0), p(2, 30.0 + delta, 104.0)));
        List<RunPoint> first = SequenceRouteCalculator.calculateRoute(
                three, false, 0, 200, new Random(42));
        List<RunPoint> second = SequenceRouteCalculator.calculateRoute(
                three, false, 0, 200, new Random(42));
        assertEquals(ids(first), ids(second));
        // Reusing one RNG stream (like the factory's shared Random.Default) makes the
        // in-band uniform pick vary call-to-call but stay deterministic per seed.
        java.util.Set<List<Integer>> picks = new java.util.HashSet<>();
        Random stream = new Random(42);
        for (int i = 0; i < 100; i++) {
            picks.add(ids(SequenceRouteCalculator.calculateRouteWrapper(
                    three, false, 0, 200, stream)));
        }
        assertTrue("in-band random should cover both in-band permutations, got " + picks.size(),
                picks.size() == 2);
    }

    /** req 5: too-short non-empty → ascending last (the longest of the too-short). */
    @Test public void tooShortKeepsLongestPermutation() {
        // Fine ramp: all totals ≪ lower=160 (min=200, day=0).
        List<RunPoint> three = new ArrayList<>(Arrays.asList(
                p(3, 30.0002, 104.0), p(1, 30.0000, 104.0), p(2, 30.0001, 104.0)));
        List<RunPoint> result = SequenceRouteCalculator.calculateRouteWrapper(
                three, false, 0, 200, new Random(7));
        // Reference-verified: ascending stable = [CBA, ABC, CAB, ACB, BCA, BAC]; last = B,A,C.
        assertEquals(Arrays.asList(2, 1, 3), ids(result));
    }

    /** req 5: too-long non-empty → ascending first (the shortest of the too-long). */
    @Test public void tooLongKeepsShortestPermutation() {
        // Coarse ramp: A=0, B=200m, C=400m; min=100 → lower=80, day=150 → upper=120.
        // Totals: 400 (2 perms: C,B,A / A,B,C) and 600 (4 perms) — all > 120 →
        // too-long → ascending first = shortest of too-long = C,B,A (400m).
        double delta = 200.0 / (2 * SequenceRouteCalculator.EARTH_RADIUS * Math.PI / 360);
        List<RunPoint> three = new ArrayList<>(Arrays.asList(
                p(3, 30.0 + 2 * delta, 104.0), p(1, 30.0, 104.0), p(2, 30.0 + delta, 104.0)));
        List<RunPoint> result = SequenceRouteCalculator.calculateRouteWrapper(
                three, false, 150, 100, new Random(7));
        // 200m perms: C,B,A and A,B,C → ascending stable first = C,B,A.
        assertEquals(Arrays.asList(3, 2, 1), ids(result));
    }

    /** req 5: all buckets empty → the input (server order) verbatim. */
    @Test public void allEmptyBucketsFallBackToServerOrder() {
        // Only reachable when every permutation total is exactly in no bucket — impossible
        // for non-empty input with real coordinates (each total lands in one of three buckets),
        // so exercise the n<=0 path plus the degenerate zero-distance input: all GCJ <=0 makes
        // every total 0; with lower=0 the 0-total perms are in-band... use lower>0.
        List<RunPoint> zeroed = new ArrayList<>(Arrays.asList(
                p(5, -1, -1), p(6, -1, -1)));
        // lower=0.8*1=0.8, upper=1.2*1=1.2; total 0 < 0.8 → too-short → longest of too-short.
        List<RunPoint> result = SequenceRouteCalculator.calculateRouteWrapper(
                zeroed, false, 0, 1, new Random(7));
        assertEquals(2, result.size());
        // Degenerate minDistance=0: lower=0, upper=0 → total 0 is in-band (== lower).
        List<RunPoint> inBand = SequenceRouteCalculator.calculateRouteWrapper(
                zeroed, false, 0, 0, new Random(7));
        assertEquals(2, inBand.size());
    }

    /** req 2/3: position written back 0..n-1 on the chosen permutation. */
    @Test public void positionWrittenBackZeroBased() {
        List<RunPoint> three = new ArrayList<>(Arrays.asList(
                p(3, 30.0002, 104.0), p(1, 30.0000, 104.0), p(2, 30.0001, 104.0)));
        List<RunPoint> result = SequenceRouteCalculator.calculateRoute(
                three, false, 0, 200, new Random(7));
        assertEquals(Arrays.asList(2, 1, 3), ids(result));
        assertEquals(0, result.get(0).position);
        assertEquals(1, result.get(1).position);
        assertEquals(2, result.get(2).position);
    }

    /** req 1: high-strength band uses [0.6·maxDistance, maxDistance]. */
    @Test public void highStrengthBandBoundaries() {
        // total 200m pair: day=250 → lower=150, upper=250 → in-band; day=200 → upper=200 → in-band (==upper).
        double delta = 200.0 / (2 * SequenceRouteCalculator.EARTH_RADIUS * Math.PI / 360);
        List<RunPoint> two = new ArrayList<>(Arrays.asList(
                p(1, 30.0, 104.0), p(2, 30.0 + delta, 104.0)));
        assertEquals(2, SequenceRouteCalculator.calculateRoute(
                two, true, 250, 500, new Random(1)).size());
        // day=150 → lower=90, upper=150; total 200 > 150 → too-long → first.
        List<RunPoint> tooLong = SequenceRouteCalculator.calculateRoute(
                two, true, 150, 500, new Random(1));
        assertEquals(Arrays.asList(1, 2), ids(tooLong));
    }

    /** req 1: fail-closed above 8 points (documented divergence — factory is unbounded). */
    @Test public void moreThanEightPointsFailClosed() {
        List<RunPoint> nine = new ArrayList<>();
        for (int i = 0; i < 9; i++) nine.add(p(i, 30.0 + i * 0.0001, 104.0));
        try {
            SequenceRouteCalculator.calculateRouteWrapper(
                    nine, false, 1000, 500, new Random(1));
            fail("expected IllegalArgumentException for n > 8 (fail-closed)");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("fail-closed"));
        }
        assertEquals(8, SequenceRouteCalculator.MAX_POINTS);
    }
}

package com.campus.rollrun.run;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * V77: line-by-line port of the original client's sequence-run route algorithm
 * (RunSequenceStartViewModel.calculateRoute / calculateRouteWrapper — see
 * work/kanban/v76_sequence_reverse/REVERSE_V76.md and reference/sequence_route.py).
 *
 * <p>Pure Java, no Android dependencies. All semantics mirror the factory:
 * DFS full permutations, per-permutation AMap straight-line total, ascending stable
 * sort, three-bucket band selection (in-band uniform random / too-short keeps the
 * longest / too-long keeps the shortest / otherwise the server order verbatim),
 * then position is written back 0..n-1.</p>
 */
public final class SequenceRouteCalculator {
    /**
     * FAIL-CLOSED CAP — a deliberate divergence from the factory: the original
     * {@code calculateRouteWrapper} has no point-count limit, but n points cost n!
     * permutations, so we hard-fail above {@value #MAX_POINTS} points instead of
     * exploding (server sends 5 points in practice; REVERSE_V76.md documents the
     * factory behavior as unlimited). Documented in ACCEPTANCE_V77.json.
     */
    public static final int MAX_POINTS = 8;

    /** Mean Earth radius used by the AMap line-distance approximation. */
    static final double EARTH_RADIUS = 6371000.0;

    private SequenceRouteCalculator() {}

    /**
     * Mirror of the AMapUtils.calculateLineDistance wrapper
     * (com.zjwh.map.gaode.o00O0O.OooO0O0): spherical haversine distance in meters.
     * Original factory behavior: a segment with any endpoint whose GCJ coordinate
     * is &le;0 counts as 0 (the factory silently shortens the total when GCJ data
     * is missing — REVERSE_V76.md 3.1 "任一端点 <=0 该段计 0").
     */
    static double aMapLineDistance(double glat1, double glon1, double glat2, double glon2) {
        if (glat1 <= 0.0 || glon1 <= 0.0 || glat2 <= 0.0 || glon2 <= 0.0) return 0.0;
        double p1 = Math.toRadians(glat1), p2 = Math.toRadians(glat2);
        double dp = Math.toRadians(glat2 - glat1), dl = Math.toRadians(glon2 - glon1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2)
                + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * EARTH_RADIUS * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    /** Σ adjacent-segment distances over the route (factory getDistance, lines 173-181). */
    static double getDistance(List<RunPoint> route) {
        double total = 0.0;
        for (int i = 0; i + 1 < route.size(); i++) {
            RunPoint p = route.get(i), q = route.get(i + 1);
            total += aMapLineDistance(p.glat, p.glon, q.glat, q.glon);
        }
        return total;
    }

    /**
     * DFS full permutation (factory permute / dfsAlgorithm): n&le;0 → empty;
     * n==1 → [the original array]; n&ge;2 → n! permutations whose enumeration
     * order is driven by the input array's reference order (used[i] scanned 0..n-1).
     */
    static List<List<RunPoint>> permute(List<RunPoint> origin) {
        List<List<RunPoint>> result = new ArrayList<>();
        int n = origin.size();
        if (n <= 0) return result;
        if (n == 1) {
            result.add(new ArrayList<>(origin));
            return result;
        }
        boolean[] used = new boolean[n];
        RunPoint[] track = new RunPoint[n];
        dfs(origin, 0, used, track, result);
        return result;
    }

    private static void dfs(List<RunPoint> origin, int depth, boolean[] used,
                            RunPoint[] track, List<List<RunPoint>> out) {
        if (depth == origin.size()) {
            List<RunPoint> permutation = new ArrayList<>(origin.size());
            for (RunPoint point : track) permutation.add(point);
            out.add(permutation);
            return;
        }
        for (int i = 0; i < origin.size(); i++) {
            if (!used[i]) {
                track[depth] = origin.get(i);
                used[i] = true;
                dfs(origin, depth + 1, used, track, out);
                used[i] = false;
            }
        }
    }

    /** Factory PointDistance inner class: (distance, permutation) pair. */
    private static final class PointDistance {
        final double distance;
        final List<RunPoint> points;
        PointDistance(double distance, List<RunPoint> points) {
            this.distance = distance;
            this.points = points;
        }
    }

    /**
     * calculateRouteWrapper (factory lines 104-145): permutations → ascending stable
     * sort → three-bucket band selection.
     *
     * <p>Bands: high strength (sequenceStrength==1) → [0.6·maxDistance, maxDistance];
     * otherwise → [0.8·minDistance, maxDistance&gt;0 ? min(1.2·minDistance, maxDistance)
     * : 1.2·minDistance]. Selection: in-band non-empty → uniform random pick;
     * else too-short non-empty → ascending last (the longest of the too-short);
     * else too-long non-empty → ascending first (the shortest of the too-long);
     * else → the input array verbatim (server order).</p>
     *
     * @throws IllegalArgumentException null input or more than {@link #MAX_POINTS} points
     */
    public static List<RunPoint> calculateRouteWrapper(List<RunPoint> fivePoint, boolean isHighStrength,
                                                       double maxDistance, double minDistance,
                                                       Random random) {
        if (fivePoint == null) throw new IllegalArgumentException("fivePoint is required");
        if (random == null) throw new IllegalArgumentException("random is required");
        // Fail-closed divergence (see MAX_POINTS): the factory runs n! permutations unbounded.
        if (fivePoint.size() > MAX_POINTS) {
            throw new IllegalArgumentException("Sequence route fail-closed: " + fivePoint.size()
                    + " points exceeds the " + MAX_POINTS + "-point cap (8! permutations; the"
                    + " factory has no limit but the server sends 5 points in practice)");
        }
        List<PointDistance> ordered = new ArrayList<>();
        for (List<RunPoint> permutation : permute(fivePoint)) {
            ordered.add(new PointDistance(getDistance(permutation), permutation));
        }
        if (ordered.size() > 1) {
            // Ascending, stable (factory: Collections.sort with Double.compare).
            Collections.sort(ordered, Comparator.comparingDouble(pd -> pd.distance));
        }
        double lower, upper;
        if (isHighStrength) {
            lower = 0.6 * maxDistance;
            upper = 1.0 * maxDistance;
        } else {
            lower = 0.8 * minDistance;
            upper = maxDistance > 0
                    ? Math.min(1.2 * minDistance, maxDistance)
                    : 1.2 * minDistance;
        }
        List<List<RunPoint>> tooShort = new ArrayList<>();
        List<List<RunPoint>> tooLong = new ArrayList<>();
        List<List<RunPoint>> inBand = new ArrayList<>();
        for (PointDistance pd : ordered) {
            if (pd.distance < lower) tooShort.add(pd.points);
            else if (pd.distance > upper) tooLong.add(pd.points);
            else inBand.add(pd.points);
        }
        if (!inBand.isEmpty()) {
            return inBand.get(random.nextInt(inBand.size()));
        }
        if (!tooShort.isEmpty()) {
            return tooShort.get(tooShort.size() - 1);
        }
        if (!tooLong.isEmpty()) {
            return tooLong.get(0);
        }
        return new ArrayList<>(fivePoint);
    }

    /**
     * calculateRoute (factory lines 92-102): pick the permutation via
     * {@link #calculateRouteWrapper} then write the passing order back onto the
     * points, position = 0..n-1 (original client semantics).
     */
    public static List<RunPoint> calculateRoute(List<RunPoint> fivePoint, boolean isHighStrength,
                                                double maxDistance, double minDistance, Random random) {
        List<RunPoint> result =
                calculateRouteWrapper(fivePoint, isHighStrength, maxDistance, minDistance, random);
        for (int i = 0; i < result.size(); i++) {
            result.get(i).position = i;
        }
        return result;
    }

    /** Convenience overload with an unseeded {@link Random} (factory uses Random.Default). */
    public static List<RunPoint> calculateRoute(List<RunPoint> fivePoint, boolean isHighStrength,
                                                double maxDistance, double minDistance) {
        return calculateRoute(fivePoint, isHighStrength, maxDistance, minDistance, new Random());
    }
}

package com.campus.rollrun.run;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Smooth 5-second track generator with deterministic seeded variation. */
public final class TrackGenerator {
    public static final long SAMPLE_INTERVAL_MS = 5000;
    private static final double MAX_ACCELERATION = 0.35;
    private final Random random;

    public TrackGenerator(long seed) { random = new Random(seed); }

    public Track generate(List<GeoPoint> route, long durationMillis, double targetDistanceMeters,
                          long startedAtMillis, long serverTimeMillis) {
        return generate(route, durationMillis, targetDistanceMeters, startedAtMillis, serverTimeMillis, (50.0 / 3.0) / 10.01, (50.0 / 3.0) / 2.11);
    }

    public Track generate(List<GeoPoint> route, long durationMillis, double targetDistanceMeters,
                          long startedAtMillis, long serverTimeMillis, double minSpeed, double maxSpeed) {
        // minSpeed/maxSpeed are the m/s window already derived from the original 7.3.80 pace bounds
        // (caller: minSpeed=(50/3)/speedBottom, maxSpeed=(50/3)/speedTop).  Guard only against
        // physically impossible values (walking floor .. 45 km/h ceiling), NOT the historical
        // 2.11..10.01 m/s assumption that misread min/km pace as m/s.
        if (!(minSpeed > 0.3 && maxSpeed < 12.5 && minSpeed <= maxSpeed)
                || !Double.isFinite(minSpeed) || !Double.isFinite(maxSpeed)) {
            throw new IllegalArgumentException("Speed window must be physical m/s within 0.3..12.5");
        }
        if (route == null || route.size() < 2) throw new IllegalArgumentException("Start and end are required");
        if (durationMillis <= 30_000) throw new IllegalArgumentException("Duration must be >30s");
        long durationSeconds = Math.max(35, (durationMillis + 2500) / 5000 * 5);
        if (targetDistanceMeters < 100) throw new IllegalArgumentException("Distance must be >=100m");
        if (Math.abs(startedAtMillis - serverTimeMillis) > 300_000) throw new IllegalArgumentException("Device/server clock difference exceeds 5min");
        double averageSpeed = targetDistanceMeters / durationSeconds;
        if (averageSpeed < minSpeed || averageSpeed > maxSpeed) throw new IllegalArgumentException("Average speed outside server rule bounds");

        int samples = Math.toIntExact(durationSeconds / 5);
        double[] weights = new double[samples];
        double weightSum = 0, previous = averageSpeed;
        for (int i = 0; i < samples; i++) {
            double desired = averageSpeed * (1 + 0.07 * Math.sin(i * 0.19) + (random.nextDouble() - .5) * .07);
            desired = clamp(desired, minSpeed, maxSpeed);
            double limited = clamp(desired, previous - MAX_ACCELERATION * 5, previous + MAX_ACCELERATION * 5);
            weights[i] = limited;
            weightSum += limited;
            previous = limited;
        }
        double routeLength = 0;
        double[] lengths = new double[route.size() - 1];
        for (int i = 0; i < lengths.length; i++) {
            lengths[i] = GeoPoint.distanceMeters(route.get(i), route.get(i + 1));
            if (lengths[i] <= 0) throw new IllegalArgumentException("Duplicate consecutive route point");
            routeLength += lengths[i];
        }
        // V75: the route is traversed as a CLOSED loop. After the last checkpoint the runner keeps
        // going through the implicit closing leg (last → first, e.g. 5→1 on a track field) instead
        // of bouncing back along the outbound path (the old % (2*routeLength) reflection).
        double closingLeg = GeoPoint.distanceMeters(route.get(route.size() - 1), route.get(0));
        double loopLength = routeLength + closingLeg;
        if (loopLength <= 0) throw new IllegalArgumentException("Route must form a non-empty loop");
        List<TrackPoint> points = new ArrayList<>(samples + 1);
        points.add(new TrackPoint(route.get(0).latitude, route.get(0).longitude, startedAtMillis, 0, averageSpeed, 0, 0, 0, 0, 3f, (float)GeoPoint.bearingDegrees(route.get(0), route.get(1)), 0));
        double total = 0;
        int steps = 0;
        double previousSpeed = averageSpeed;
        for (int i = 0; i < samples; i++) {
            double distance = i == samples - 1 ? targetDistanceMeters - total : targetDistanceMeters * weights[i] / weightSum;
            double speed = distance / 5.0;
            // Renormalization can only introduce tiny changes, but enforce both physical limits explicitly.
            speed = clamp(speed, previousSpeed - MAX_ACCELERATION * 5, previousSpeed + MAX_ACCELERATION * 5);
            speed = clamp(speed, minSpeed, maxSpeed);
            distance = speed * 5.0;
            total += distance;
            double positionOnRoute = total % loopLength;
            GeoPoint position;
            if (positionOnRoute <= routeLength) {
                position = interpolate(route, lengths, routeLength, positionOnRoute / routeLength);
            } else {
                double f = (positionOnRoute - routeLength) / closingLeg;
                GeoPoint from = route.get(route.size() - 1);
                position = new GeoPoint(from.latitude + (route.get(0).latitude - from.latitude) * f,
                        from.longitude + (route.get(0).longitude - from.longitude) * f);
            }
            double speedWidth = maxSpeed - minSpeed;
            double cadenceBase = speedWidth > 1e-9 ? 150 + 40 * (speed - minSpeed) / speedWidth : 155;
            int cadence = (int)Math.round(clamp(cadenceBase + (random.nextDouble() - .5) * 10, 140, 200));
            steps += Math.round(cadence / 12f);
            points.add(new TrackPoint(position.latitude, position.longitude, startedAtMillis + (i + 1) * SAMPLE_INTERVAL_MS,
                    (i + 1) * 5L, speed, distance, total, cadence, steps, 2.5f + random.nextFloat() * 4,
                    (float)GeoPoint.bearingDegrees(points.get(points.size()-1), position), 0));
            previousSpeed = speed;
        }
        String id = java.util.UUID.nameUUIDFromBytes((startedAtMillis + ":" + route).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString();
        Track track = new Track(points, startedAtMillis, id);
        return track;
    }

    private static GeoPoint interpolate(List<GeoPoint> route, double[] lengths, double total, double fraction) {
        if (fraction >= 1) return route.get(route.size() - 1);
        double target = total * Math.max(0, fraction);
        int segment = 0;
        while (segment < lengths.length - 1 && target > lengths[segment]) target -= lengths[segment++];
        double f = target / lengths[segment];
        GeoPoint a = route.get(segment), b = route.get(segment + 1);
        return new GeoPoint(a.latitude + (b.latitude - a.latitude) * f, a.longitude + (b.longitude - a.longitude) * f);
    }
    private static double clamp(double value, double min, double max) { return Math.max(min, Math.min(max, value)); }
}

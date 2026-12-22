package com.campus.rollrun.run;

import static org.junit.Assert.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

/**
 * V96 original-semantics contract tests. Source of truth: 7.3.80 smali.
 *
 * <p>RunRuleModel.speedTop/speedBottom are PACE bounds in min/km, NOT m/s:
 * <ul>
 *   <li>speedTop    = fast bound (smaller min/km), APK default 2.11  (dex7/o00OooOo/o0O0O00 <clinit>)</li>
 *   <li>speedBottom = slow bound (larger min/km), APK default 10.01 (dex7/o00OooOo/o0O0O00 <clinit>)</li>
 * </ul>
 * The m/s generation window is minSpeed=(50/3)/speedBottom, maxSpeed=(50/3)/speedTop,
 * because pace(min/km) = totalTime/totalDis*50/3 (RunHistoryPImpl v8, BaseRunPImpl v10) and that
 * pace is compared directly against getSpeedTop/getSpeedBottom.
 */
public class SpeedSemanticsContractTest {
    private static final double K = 50.0 / 3.0;

    private static List<GeoPoint> route() {
        return Arrays.asList(new GeoPoint(30.64000, 104.06000),
                new GeoPoint(30.66000, 104.06000), new GeoPoint(30.66000, 104.08000));
    }

    private static RunModeConfig server(double speedTop, double speedBottom) {
        Map<String, Object> rule = new LinkedHashMap<>();
        rule.put("speedTop", speedTop);
        rule.put("speedBottom", speedBottom);
        Map<String, Object> policy = new LinkedHashMap<>();
        policy.put("runRuleModel", rule);
        return RunModeConfig.fromServer(RunMode.OUTDOOR, policy);
    }

    /** D1/D2: APK defaults are speedTop=2.11 (fast) < speedBottom=10.01 (slow). */
    @Test public void apkDefaultsArePaceBoundsTopFastBottomSlow() {
        RunModeConfig cfg = RunModeConfig.fallback(RunMode.OUTDOOR);
        assertEquals(2.11, cfg.speedTop(), 1e-9);
        assertEquals(10.01, cfg.speedBottom(), 1e-9);
        assertTrue("speedTop(fast) must be smaller min/km than speedBottom(slow)",
                cfg.speedTop() < cfg.speedBottom());
    }

    /** Server rule {speedTop:2.17, speedBottom:10.0} is read verbatim, and yields the m/s window. */
    @Test public void serverRuleMapsToMsWindowFromPace() {
        RunModeConfig cfg = server(2.17, 10.0);
        assertEquals(2.17, cfg.speedTop(), 1e-9);
        assertEquals(10.0, cfg.speedBottom(), 1e-9);
        assertEquals(K / 10.0, cfg.minSpeedMps(), 1e-9);   // slow bound -> min speed ~1.6667
        assertEquals(K / 2.17, cfg.maxSpeedMps(), 1e-9);   // fast bound -> max speed ~7.6805
        assertTrue(cfg.maxSpeedMps() > cfg.minSpeedMps());
    }

    /** D4: generated track's per-point speeds live in the derived m/s window, and the averaged
     *  pace (min/km) falls inside the ORIGINAL [speedTop, speedBottom] pace bounds. */
    @Test public void generatedTrackPaceStaysInsideOriginalPaceWindow() {
        RunModeConfig cfg = server(2.17, 10.0);
        long start = 1_700_000_000_000L;
        Track track = new TrackGenerator(11L).generate(route(), 600_000L, 1800d, start, start,
                cfg.minSpeedMps(), cfg.maxSpeedMps());
        for (TrackPoint p : track.points) {
            if (p.elapsedSeconds > 0) {
                assertTrue("speed below derived min", p.speed >= cfg.minSpeedMps() - 1e-6);
                assertTrue("speed above derived max", p.speed <= cfg.maxSpeedMps() + 1e-6);
            }
        }
        double pace = track.averagePace();
        assertTrue("average pace " + pace + " below fast bound", pace >= cfg.speedTop() - 1e-6);
        assertTrue("average pace " + pace + " above slow bound", pace <= cfg.speedBottom() + 1e-6);
    }

    /** D4 boundary: both the fast edge (~speedTop) and slow edge (~speedBottom) remain legal. */
    @Test public void fastAndSlowEdgesStayInsidePaceWindow() {
        RunModeConfig cfg = server(2.17, 10.0);
        long start = 1_700_000_000_000L;
        // fast: pace ~2.20 min/km => speed 7.576 m/s ; slow: pace ~9.50 => speed 1.754 m/s
        Track fast = new TrackGenerator(3L).generate(route(), 600_000L, (K / 2.20) * 600, start, start,
                cfg.minSpeedMps(), cfg.maxSpeedMps());
        Track slow = new TrackGenerator(3L).generate(route(), 600_000L, (K / 9.50) * 600, start, start,
                cfg.minSpeedMps(), cfg.maxSpeedMps());
        assertTrue(fast.averagePace() >= cfg.speedTop() - 1e-6 && fast.averagePace() <= cfg.speedBottom() + 1e-6);
        assertTrue(slow.averagePace() >= cfg.speedTop() - 1e-6 && slow.averagePace() <= cfg.speedBottom() + 1e-6);
    }

    /** D7: submitted `speed` field = round(averagePace,2)*1000 (milli-min/km), matching
     *  UploadFormatEntity.setSpeed (BigDecimal scale 2 HALF_UP, *1000, double-to-long). */
    @Test public void speedFieldIsRoundedPaceTimesThousand() {
        RunModeConfig cfg = server(2.17, 10.0);
        long start = 1_700_000_000_000L;
        Track track = new TrackGenerator(5L).generate(route(), 600_000L, 1800d, start, start,
                cfg.minSpeedMps(), cfg.maxSpeedMps());
        Map<String, Object> body = new RunPayloadBuilder("salt", 62.5f).build(track, cfg, route(),
                java.util.Collections.<RunPoint>emptyList(), 42, 7, "run-uuid", "dev-uuid", start);
        long expected = (long) (new BigDecimal(String.valueOf(track.averagePace()))
                .setScale(2, RoundingMode.HALF_UP).doubleValue() * 1000.0);
        assertEquals(expected, ((Number) body.get("speed")).longValue());
        // pace ~ 1800m/600s = 3.0 m/s => ~5.556 min/km => ~5556 milli-min/km (allow tiny renormalisation slack)
        long speedField = ((Number) body.get("speed")).longValue();
        assertTrue("speed field " + speedField + " should be ~5556", speedField >= 5000 && speedField <= 6200);
    }
}

package com.campus.rollrun.jumprope;

import java.util.Random;

/** Immutable count target, realistic cadence and curve for one active AI session. */
public final class AiSportSessionPlan {
    public final int targetCount;
    public final long durationMillis;
    public final JumpRopeCurve curve;

    private AiSportSessionPlan(int targetCount, long durationMillis, JumpRopeCurve curve) {
        this.targetCount = targetCount;
        this.durationMillis = durationMillis;
        this.curve = curve;
    }

    /** Timed/count sessions and targeted FREE sessions complete at the planned boundary. */
    public boolean shouldAutoFinish(AiSportMode mode, long elapsedMillis) {
        return elapsedMillis >= durationMillis
                && (mode != AiSportMode.FREE || targetCount > 0);
    }

    public static AiSportSessionPlan create(AiSport sport, AiSportMode mode,
                                            int requestedTarget, long seed) {
        if (sport == null || mode == null) throw new IllegalArgumentException("sport and mode required");
        if (sport.onlyTime || mode == AiSportMode.DURATION) {
            if (mode == AiSportMode.TIMER || mode == AiSportMode.COUNT || requestedTarget != 0) {
                throw new IllegalArgumentException("duration sports do not accept a count target");
            }
            long duration = mode == AiSportMode.DURATION ? 60_000L : 3_600_000L;
            return new AiSportSessionPlan(0, duration, null);
        }
        if (mode == AiSportMode.TIMER) {
            if (requestedTarget != 0) {
                throw new IllegalArgumentException("timed mode does not accept a count target");
            }
            double cadence = minimumCadence(sport)
                    + new Random(seed).nextDouble() * (maximumCadence(sport) - minimumCadence(sport));
            int total = Math.max(1, (int) Math.round(cadence));
            return new AiSportSessionPlan(0, 60_000L,
                    new JumpRopeCurve(seed, 60_000L, total));
        }
        double minimum = minimumCadence(sport);
        double maximum = maximumCadence(sport);
        double cadence = minimum + new Random(seed).nextDouble() * (maximum - minimum);
        if (mode == AiSportMode.FREE && requestedTarget == 0) {
            long duration = 3_600_000L;
            int total = Math.max(1, (int) Math.round(cadence * 60.0));
            return new AiSportSessionPlan(0, duration,
                    new JumpRopeCurve(seed, duration, total));
        }
        if (requestedTarget <= 0 || requestedTarget > 100_000) {
            throw new IllegalArgumentException("target must be between 1 and 100000");
        }
        long seconds = (long) Math.ceil(requestedTarget * 60.0 / cadence);
        long duration = seconds * 1_000L;
        return new AiSportSessionPlan(requestedTarget, duration,
                new JumpRopeCurve(seed, duration, requestedTarget));
    }

    /**
     * D4：用**服务端**目标指标构造计划，不读取本地 cadence 常量、不做随机。
     *
     * <p>计数类：目标=服务端 number，时长=number÷frequency 取整秒；
     * 计时类/无目标自由类：时长同上，成绩按服务端 frequency 铺满；
     * 纯时长：时长=服务端 number 秒 × 1000（V64 F1 单位修正）。
     */
    public static AiSportSessionPlan fromServer(AiSport sport, AiSportMode mode,
                                                AiTargetProfile profile, long seed) {
        return fromServer(sport, mode, profile, 0, seed);
    }

    /**
     * 同上，但允许用户在 UI 覆盖目标次数（默认值仍来自服务端；覆盖时频率仍用服务端 frequency）。
     * {@code overrideTarget <= 0} 表示完全使用服务端目标。
     */
    public static AiSportSessionPlan fromServer(AiSport sport, AiSportMode mode,
                                                AiTargetProfile profile, int overrideTarget,
                                                long seed) {
        if (sport == null || mode == null || profile == null) {
            throw new IllegalArgumentException("sport, mode and server profile required");
        }
        if (profile.sportId != sport.sportId) {
            throw new IllegalArgumentException("profile sportId mismatch: " + profile.sportId);
        }
        AiSportMode validated = AiSportMode.fromRecord(sport, mode.uploadType);
        long duration = profile.durationMillis();
        int target = profile.targetCount();
        if (overrideTarget > 0 && validated != AiSportMode.DURATION) {
            target = overrideTarget;
            duration = Math.max(1L, (long) Math.ceil(overrideTarget * 60.0 / profile.serverFrequency)) * 1_000L;
        }
        if (duration < 1_000L) throw new IllegalArgumentException("server duration too small: " + duration);
        if (validated == AiSportMode.DURATION) {
            return new AiSportSessionPlan(0, duration, null);
        }
        if (validated == AiSportMode.TIMER || (validated == AiSportMode.FREE && target <= 0)) {
            int total = Math.max(1, (int) Math.round(profile.serverFrequency * (duration / 60_000.0)));
            return new AiSportSessionPlan(0, duration, new JumpRopeCurve(seed, duration, total));
        }
        if (target <= 0 || target > 100_000) {
            throw new IllegalArgumentException("server target out of range: " + target);
        }
        return new AiSportSessionPlan(target, duration, new JumpRopeCurve(seed, duration, target));
    }

    /** Parses the editable target; an empty FREE target means an open-ended session. */
    public static int parseTarget(String raw, AiSportMode mode) {
        if (mode != AiSportMode.COUNT && mode != AiSportMode.FREE) {
            throw new IllegalArgumentException("this mode has no count target");
        }
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty() && mode == AiSportMode.FREE) return 0;
        final long parsed;
        try {
            parsed = Long.parseLong(value);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("target must be an integer", e);
        }
        if (parsed == 0 && mode == AiSportMode.FREE) return 0;
        if (parsed < 1 || parsed > 100_000) {
            throw new IllegalArgumentException("target must be between 1 and 100000");
        }
        return (int) parsed;
    }

    public static int defaultTarget(AiSport sport) {
        switch (sport.sdkName) {
            case "SitUp": return 50;
            case "JumpRope": return 100;
            case "PushUp": return 30;
            case "JumpJack": return 60;
            case "DeepSquat": return 40;
            case "GluteBridge": return 30;
            case "OneLegJump": return 80;
            case "HalfSquatJump": return 30;
            case "DeepSquatJump": return 25;
            case "UpwardLeg": return 60;
            case "TwoLegsJump": return 25;
            case "ArmsRound": return 40;
            case "AbdominalJump": return 30;
            case "SitCycling": return 50;
            case "Crunch": return 40;
            case "Burpee": return 15;
            default: return 40;
        }
    }

    public static int minimumCadence(AiSport sport) {
        switch (sport.sdkName) {
            case "JumpRope": return 90;
            case "OneLegJump": return 60;
            case "JumpJack": case "UpwardLeg": return 40;
            case "SitUp": case "ArmsRound": case "SitCycling": case "PulseUp": return 30;
            case "PushUp": case "JumpJack+": return 20;
            case "HalfSquatJump": case "Crunch": return 25;
            case "DeepSquat": case "AbdominalJump": case "DeepSquatJump": case "ASLR": return 20;
            case "GluteBridge": case "TwoLegsJump": return 15;
            case "Burpee": return 8;
            default: return 30;
        }
    }

    public static int maximumCadence(AiSport sport) {
        switch (sport.sdkName) {
            case "JumpRope": return 180;
            case "OneLegJump": return 120;
            case "JumpJack": case "UpwardLeg": return 80;
            case "SitUp": case "ArmsRound": case "SitCycling": case "PulseUp": return 60;
            case "PushUp": case "HalfSquatJump": return 50;
            case "DeepSquat": case "AbdominalJump": case "ASLR": return 45;
            case "Crunch": return 55;
            case "DeepSquatJump": return 40;
            case "GluteBridge": case "TwoLegsJump": return 35;
            case "Burpee": return 20;
            default: return 60;
        }
    }
}

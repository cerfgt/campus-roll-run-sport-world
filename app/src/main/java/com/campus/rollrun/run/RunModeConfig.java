package com.campus.rollrun.run;

import com.google.gson.Gson;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One available form plus the server-supplied RunRuleModel/RandomConfigBean. */
public final class RunModeConfig {
    public enum Source { SERVER, APK_FALLBACK }
    private static final Gson GSON = new Gson();
    private final RunMode mode;
    private final Source source;
    private final Map<String, Object> policy;

    private RunModeConfig(RunMode mode, Source source, Map<String, Object> policy) {
        this.mode = mode;
        this.source = source;
        this.policy = Collections.unmodifiableMap(new LinkedHashMap<>(policy));
    }

    public static RunModeConfig fallback(RunMode mode) {
        return new RunModeConfig(mode, Source.APK_FALLBACK, new LinkedHashMap<>());
    }

    public static RunModeConfig fromServer(RunMode mode, Map<String, Object> policy) {
        if (policy == null) throw new IllegalArgumentException("Missing runModePolicy data");
        return new RunModeConfig(mode, Source.SERVER, policy);
    }

    static RunModeConfig restore(String modeName, String sourceName, Map<String, Object> policy) {
        return new RunModeConfig(RunMode.valueOf(modeName), Source.valueOf(sourceName), policy);
    }

    public RunMode mode() { return mode; }
    public Source source() { return source; }
    public Map<String, Object> rawPolicy() { return policy; }
    public int minDistance() { return ruleInt("minDistance", mode == RunMode.OUTDOOR ? 0 : mode == RunMode.INDOOR ? 0 : 2000); }
    public int minRunTime() { return ruleInt("minRunTime", mode == RunMode.OUTDOOR ? 30 : 0); }
    public int maxRunTime() { return ruleInt("maxRunTime", 0); }
    public int dayGoal() { return ruleInt("dayGoal", 0); }
    public int sequenceStrength() { return ruleInt("sequenceStrength", 0); }
    public int minSteps() { return ruleInt("minSteps", 0); }
    // 7.3.80 source of truth (smali): RunRuleModel.speedTop/speedBottom are PACE bounds in
    // min/km, NOT m/s.  - speedTop    = fast bound (smaller min/km), APK default 2.11
    //               (dex7/o00OooOo/o0O0O00 <clinit> OooOO0o=2.11, getter OooO()D)
    //  - speedBottom = slow bound (larger min/km), APK default 10.01
    //               (dex7/o00OooOo/o0O0O00 <clinit> OooOOO0=10.01, getter OooO0oo()D)
    // Legal average pace window = [speedTop, speedBottom] min/km; RunHistoryPImpl compares the
    // computed average pace (v8 = totalTime/totalDis*50/3) directly against getSpeedTop/getSpeedBottom
    // with no unit conversion, which proves both are min/km.
    public double speedBottom() { return ruleDouble("speedBottom", 10.01); }
    public double speedTop() { return ruleDouble("speedTop", 2.11); }

    /** pace(min/km) * speed(m/s) = 50/3; equivalently speed(m/s) = (50/3) / pace(min/km). */
    public static final double PACE_SPEED = 50.0 / 3.0;

    /** Fast-bound pace (min/km) -> maximum allowed speed (m/s). */
    public double maxSpeedMps() { return PACE_SPEED / Math.min(speedTop(), speedBottom()); }

    /** Slow-bound pace (min/km) -> minimum allowed speed (m/s). */
    public double minSpeedMps() { return PACE_SPEED / Math.max(speedTop(), speedBottom()); }
    public int intervalStepModel() { return ruleInt("intervalStepModel", 0); }
    public int speedStandard() { return ruleInt("speedStandard", 0); }
    public int freedomElectronicFence() { return ruleInt("freedomElectronicFence", 0); }

    public int runAreaId() {
        Object value = policy.get("runAreaModels");
        if (!(value instanceof List)) return 0;
        Integer firstValid = null;
        for (Object item : (List<?>) value) {
            if (!(item instanceof Map)) continue;
            Map<?, ?> area = (Map<?, ?>) item;
            if (area.get("valid") instanceof Boolean && !((Boolean) area.get("valid"))) continue;
            int id = intValue(area.get("id"), 0);
            if (Boolean.TRUE.equals(area.get("select"))) return id;
            if (firstValid == null) firstValid = id;
        }
        return firstValid == null ? 0 : firstValid;
    }

    public String geoFenceJson() {
        Object fence = policy.get("geoFence");
        return fence == null ? "" : GSON.toJson(normalizeNumbers(fence));
    }

    private static Object normalizeNumbers(Object value) {
        if (value instanceof Map) {
            Map<String, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : ((Map<?, ?>) value).entrySet()) {
                result.put(String.valueOf(entry.getKey()), normalizeNumbers(entry.getValue()));
            }
            return result;
        }
        if (value instanceof List) {
            List<Object> result = new ArrayList<>();
            for (Object item : (List<?>) value) result.add(normalizeNumbers(item));
            return result;
        }
        if (value instanceof Double || value instanceof Float) {
            double number = ((Number) value).doubleValue();
            if (Double.isFinite(number) && number == Math.rint(number)
                    && number >= Long.MIN_VALUE && number <= Long.MAX_VALUE) return (long) number;
        }
        return value;
    }

    Map<String, Object> toMap() {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("mode", mode.name());
        result.put("source", source.name());
        result.put("policy", policy);
        return result;
    }

    private int ruleInt(String name, int fallback) {
        Object rules = policy.get("runRuleModel");
        return rules instanceof Map ? intValue(((Map<?, ?>) rules).get(name), fallback) : fallback;
    }
    private double ruleDouble(String name, double fallback) {
        Object rules = policy.get("runRuleModel");
        if (!(rules instanceof Map)) return fallback;
        Object value = ((Map<?, ?>) rules).get(name);
        return value instanceof Number ? ((Number) value).doubleValue() : fallback;
    }
    static int intValue(Object value, int fallback) {
        return value instanceof Number ? ((Number) value).intValue() : fallback;
    }
}

package com.campus.rollrun.run;

import com.campus.rollrun.net.Signature;
import com.google.gson.Gson;
import java.util.*;

/** UploadFormatEntity-compatible payload builder for every active run form. */
public final class RunPayloadBuilder {
    private static final Gson GSON = new Gson();
    private static final String[] SIGNED_FIELDS = {
            "address", "avgPower", "avgStepFreq", "calorie", "complete", "errorCode", "faceCheck", "geeToken",
            "getPrize", "goalId", "policy", "selDistance", "selRunTime", "selectedUnid", "speed", "sportType",
            "startTime", "status", "stopTime", "themeId", "totalAscent", "totalDis", "totalSteps", "totalTime",
            "uid", "unCompleteReason", "unauthorized", "useMobilityTools", "uuid", "validDis", "validTime"
    };
    private static final String[] INDOOR_SIGNED_FIELDS = {
            "avgStepFreq", "complete", "latitude", "longitude", "maxRunTime", "minSteps", "policy", "selRunTime",
            "selectedUnid", "sportType", "startTime", "stopTime", "totalSteps", "totalTime", "unCompleteReason", "uuid"
    };
    private final String salt;
    private final float weightKg;

    public RunPayloadBuilder(String salt) { this(salt, 70.0f); }
    public RunPayloadBuilder(String salt, float weightKg) {
        this.salt = salt;
        if (!(weightKg > 0.0f)) throw new IllegalArgumentException("Valid body weight required");
        this.weightKg = weightKg;
    }

    /** Backwards-compatible entry point: the previous implementation was outdoor-only. */
    public Map<String, Object> build(Track track, int uid, int unid, String recordUuid, String deviceUuid) {
        return build(track, uid, unid, recordUuid, deviceUuid, System.currentTimeMillis());
    }
    public Map<String, Object> build(Track track, int uid, int unid, String recordUuid, String deviceUuid,
                                     long serverTimeMillis) {
        return build(track, RunModeConfig.fallback(RunMode.OUTDOOR), Collections.emptyList(),
                uid, unid, recordUuid, deviceUuid, serverTimeMillis);
    }

    public Map<String, Object> build(Track track, RunModeConfig config, List<GeoPoint> route,
                                     int uid, int unid, String recordUuid, String deviceUuid,
                                     long serverTimeMillis) {
        if (config != null && config.mode().isCredit()) {
            throw new IllegalArgumentException("计分跑必须使用 RunPointRepository 返回的服务器点位");
        }
        return build(track, config, route, Collections.<RunPoint>emptyList(),
                uid, unid, recordUuid, deviceUuid, serverTimeMillis);
    }

    public Map<String, Object> build(Track track, RunModeConfig config, List<GeoPoint> route,
                                     List<RunPoint> serverPoints, int uid, int unid,
                                     String recordUuid, String deviceUuid, long serverTimeMillis) {
        if (uid <= 0) throw new IllegalArgumentException("Login required");
        if (config == null || route == null) throw new IllegalArgumentException("Run form and route required");
        // Validate against the exact m/s window derived from the original 7.3.80 pace bounds.
        new TrackValidator().validate(track, serverTimeMillis, config.minSpeedMps(), config.maxSpeedMps());
        if (config.mode().isCredit() && (serverPoints == null || serverPoints.isEmpty())) {
            throw new IllegalArgumentException("计分跑服务器点位为空，已停止生成");
        }
        return config.mode().isIndoor()
                ? buildIndoor(track, config, uid, unid, recordUuid)
                : buildLocationRun(track, config, route, serverPoints, uid, unid, recordUuid);
    }

    private Map<String, Object> buildLocationRun(Track track, RunModeConfig config, List<GeoPoint> route,
                                                  List<RunPoint> serverPoints, int uid, int unid, String recordUuid) {
        RunMode mode = config.mode();
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("address", ""); b.put("allLocJson", "");
        b.put("avgPower", (int)(weightKg * 1.1 * 60 / track.averagePace() / 3.6));
        b.put("avgStepFreq", track.averageCadence());
        b.put("calorie", Math.round(track.totalDistanceMeters() * .065));
        b.put("complete", true); b.put("errorCode", -999); b.put("faceCheck", 0);
        b.put("fivePointJson", mode.isCredit() ? checkpoints(track, config, serverPoints) : "");
        b.put("geeToken", ""); b.put("getPrize", false); b.put("goalId", 0); b.put("isUpload", false);
        b.put("latitude", track.points.get(0).latitude); b.put("longitude", track.points.get(0).longitude);
        b.put("maxRunTime", 0); b.put("minSteps", 0); b.put("more", true); b.put("policy", mode.policy);
        b.put("prizeName", null); b.put("recordUrl", ""); b.put("roomId", 0);
        b.put("segmentJson", mode.isCredit() ? GSON.toJson(segments(track, config)) : "");
        b.put("selDistance", mode == RunMode.OUTDOOR ? 0 : config.minDistance());
        b.put("selRunTime", mode == RunMode.OUTDOOR ? 30 : 0);
        b.put("selectedUnid", unid); b.put("sportType", mode.sportType);
        b.put("speed", Math.round(Math.round(track.averagePace() * 100) / 100d * 1000));
        b.put("speedPerTenSec", new ArrayList<>());
        b.put("startTime", track.startedAtMillis); b.put("status", 0); b.put("stopTime", track.stopTimeMillis());
        b.put("stepsPerTenSec", new ArrayList<>());
        b.put("themeId", -1); b.put("totalAscent", 0); b.put("totalDis", (int)track.totalDistanceMeters());
        b.put("totalSteps", track.totalSteps()); b.put("totalTime", track.durationSeconds());
        b.put("uid", uid); b.put("unCompleteReason", 0); b.put("unauthorized", 0); b.put("useMobilityTools", 0);
        b.put("uuid", recordUuid); b.put("validDis", (int)track.totalDistanceMeters());
        b.put("validTime", track.durationSeconds());
        Map<String,Object> sign = signingSubset(b);
        b.put("originalSign", Signature.originalSign(sign));
        b.put("signature", Signature.signature(sign, salt));
        return b;
    }

    private Map<String, Object> buildIndoor(Track track, RunModeConfig config,
                                             int uid, int unid, String recordUuid) {
        int minTime = config.minRunTime();
        int minSteps = config.minSteps();
        int reason = track.durationSeconds() < minTime ? 10 : track.totalSteps() < minSteps ? 11 : 0;
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("uuid", recordUuid); b.put("uid", uid); b.put("sportType", 5);
        b.put("complete", reason == 0); b.put("unCompleteReason", reason);
        b.put("startTime", track.startedAtMillis); b.put("stopTime", track.stopTimeMillis());
        b.put("totalTime", track.durationSeconds()); b.put("totalSteps", track.totalSteps());
        b.put("avgStepFreq", track.averageCadence()); b.put("selectedUnid", unid); b.put("policy", 0);
        b.put("roomId", 0); b.put("maxRunTime", config.maxRunTime()); b.put("minSteps", minSteps);
        b.put("selRunTime", minTime); b.put("latitude", track.points.get(0).latitude);
        b.put("longitude", track.points.get(0).longitude); b.put("allLocJson", ""); b.put("fivePointJson", "");
        b.put("speed", 0); b.put("totalDis", 0); b.put("speedPerTenSec", new ArrayList<>());
        b.put("calorie", 0); b.put("validDis", 0); b.put("validTime", track.durationSeconds());
        b.put("stepsPerTenSec", steps(track));
        b.put("status", 0); b.put("faceCheck", 0); b.put("unauthorized", 0); b.put("themeId", 0);
        b.put("address", ""); b.put("avgPower", 0); b.put("totalAscent", 0); b.put("segmentJson", "");
        b.put("signature", Signature.signature(indoorSigningSubset(b), salt));
        return b;
    }

    public static Map<String, Object> signingSubset(Map<String, Object> body) {
        return subset(body, SIGNED_FIELDS);
    }
    public static Map<String, Object> indoorSigningSubset(Map<String, Object> body) {
        return subset(body, INDOOR_SIGNED_FIELDS);
    }
    private static Map<String, Object> subset(Map<String, Object> body, String[] fields) {
        Map<String,Object> result = new LinkedHashMap<>();
        for (String field : fields) if (body.containsKey(field)) result.put(field, body.get(field));
        return result;
    }

    /** Original retry body: exactly {uuid, originalSign}, where originalSign is sorted-string + KEY5. */
    public static Map<String,Object> originalSignRetry(Map<String,Object> original, String salt) {
        Map<String,Object> retry = new LinkedHashMap<>();
        retry.put("uuid", original.get("uuid"));
        retry.put("originalSign", Signature.sortedString(signingSubset(original)) + salt);
        return retry;
    }

    private static String checkpoints(Track track, RunModeConfig config, List<RunPoint> serverPoints) {
        if (serverPoints == null || serverPoints.isEmpty()) {
            throw new IllegalArgumentException("计分跑服务器点位为空，已停止生成");
        }
        List<RunPoint> selected = config.mode() == RunMode.CREDIT_DESTINATION
                ? Collections.singletonList(serverPoints.get(0)) : serverPoints;
        List<Map<String,Object>> points = new ArrayList<>();
        for (RunPoint server : selected) {
            server.validate();
            Map<String,Object> point = new LinkedHashMap<>();
            point.put("lat", server.lat); point.put("lon", server.lon);
            point.put("glat", server.glat); point.put("glon", server.glon);
            point.put("isFixed", server.isFixed); point.put("position", server.position);
            point.put("isPass", true); point.put("pointName", server.pointName);
            point.put("state", server.state); point.put("flag", track.startedAtMillis);
            point.put("id", server.id);
            points.add(point);
        }
        Map<String,Object> wrapper = new LinkedHashMap<>();
        wrapper.put("useZip", false); wrapper.put("fivePointJson", GSON.toJson(points));
        wrapper.put("runAreaId", config.runAreaId()); wrapper.put("geoFencesJson", config.geoFenceJson());
        wrapper.put("freedomShowFence", config.freedomElectronicFence() == 1);
        return GSON.toJson(wrapper);
    }

    private static List<Map<String,Object>> segments(Track track, RunModeConfig config) {
        List<Map<String,Object>> result = new ArrayList<>();
        for (int seconds = 10; seconds <= track.durationSeconds(); seconds += 10) {
            TrackPoint a = track.points.get(seconds / 5 - 2), z = track.points.get(seconds / 5);
            Map<String,Object> m = baseInterval(a, z, track, seconds / 10);
            int count = z.cumulativeSteps - a.cumulativeSteps;
            double distance = z.totalDistanceMeters - a.totalDistanceMeters;
            m.put("id", seconds / 10); m.put("avgSpeed", distance / 10d);
            m.put("avgStep", count * 6); m.put("originAvgStep", count * 6); m.put("distance", distance);
            m.put("intervalStepModel", config.intervalStepModel()); m.put("speedStandard", config.speedStandard());
            result.add(m);
        }
        return result;
    }

    private static List<Map<String,Object>> steps(Track track) {
        List<Map<String,Object>> result = new ArrayList<>();
        for (int i = 10; i <= track.durationSeconds(); i += 10) {
            TrackPoint a = track.points.get(i / 5 - 2), b = track.points.get(i / 5);
            Map<String,Object> m = baseInterval(a, b, track, i / 10);
            int count = b.cumulativeSteps - a.cumulativeSteps;
            m.put("id", i / 10); m.put("stepsNum", count);
            m.put("maxDiff", count * .55f); m.put("minDiff", count * .45f); m.put("avgDiff", count / 2f);
            result.add(m);
        }
        return result;
    }
    private static Map<String,Object> baseInterval(TrackPoint a, TrackPoint b, Track track, int queue) {
        Map<String,Object> m = new LinkedHashMap<>();
        m.put("beginTime", a.timestampMillis); m.put("endTime", b.timestampMillis);
        m.put("startTime", a.timestampMillis); m.put("flag", track.startedAtMillis);
        m.put("state", 0); m.put("queueNum", queue); return m;
    }
}

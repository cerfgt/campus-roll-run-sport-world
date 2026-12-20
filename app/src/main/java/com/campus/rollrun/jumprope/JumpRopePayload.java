package com.campus.rollrun.jumprope;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/** Exact nine-field ai/record/upload contract shared by every AI sport. */
public final class JumpRopePayload {
    public final int sportId;
    public final int type;
    public final long score;
    public final long timeConsume;
    public final long speed;
    public final String consume;
    public final long scoreDate;
    public final String uuid;
    public final int taskId;
    public final String sportName;

    private JumpRopePayload(int sportId, int type, long score, long timeConsume,
                            long speed, String consume, long scoreDate, String uuid, int taskId,
                            String sportName) {
        this.sportId = sportId;
        this.type = type;
        this.score = score;
        this.timeConsume = timeConsume;
        this.speed = speed;
        this.consume = consume;
        this.scoreDate = scoreDate;
        this.uuid = uuid;
        this.taskId = taskId;
        this.sportName = sportName;
    }

    /** Compatibility entry point for existing jump-rope callers. */
    public static JumpRopePayload create(int sportId, boolean freeMode, long score,
                                         long timeConsume, long scoreDate, String uuid, int taskId) {
        AiSport sport = AiSportCatalog.require(sportId);
        AiSportMode mode = freeMode ? AiSportMode.FREE
                : sport.onlyTime ? AiSportMode.DURATION : AiSportMode.COUNT;
        return create(sport, mode, score, timeConsume, scoreDate, uuid, taskId);
    }

    public static JumpRopePayload create(AiSport sport, AiSportMode mode, long score,
                                         long timeConsume, long scoreDate, String uuid, int taskId) {
        if (sport == null || mode == null || score < 0 || timeConsume < 1_000L) {
            throw new IllegalArgumentException("invalid result");
        }
        // Fail closed on impossible combinations instead of emitting a misleading template.
        AiSportMode validated = AiSportMode.fromRecord(sport, mode.uploadType);
        if (uuid == null || uuid.isEmpty()) throw new IllegalArgumentException("uuid required");
        long seconds = Math.max(1L, timeConsume / 1_000L);
        long speed = sport.onlyTime ? 0L : (score / seconds) * 60L;
        return new JumpRopePayload(sport.sportId, validated.uploadType, score, timeConsume,
                speed, calories(sport, score), scoreDate, uuid, taskId, sport.displayName);
    }

    /** Builds the current result immediately; elapsed may be shorter than the selected duration. */
    public static JumpRopePayload forSession(AiSport sport, AiSportMode mode, long seed,
                                             long duration, long elapsed, long scoreDate, int taskId) {
        if (duration < 1_000L || elapsed < 1_000L || elapsed > duration) {
            throw new IllegalArgumentException("invalid session duration");
        }
        long score = sport.onlyTime ? elapsed : new JumpRopeCurve(seed, duration).countAt(elapsed);
        String key = "ai:" + sport.sportId + ":" + mode.uploadType + ":" + seed + ":" + scoreDate;
        String uuid = UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)).toString();
        return create(sport, mode, score, elapsed, scoreDate, uuid, taskId);
    }

    /** Builds from the immutable plan used by the UI ticker, including its exact target curve. */
    public static JumpRopePayload forSession(AiSport sport, AiSportMode mode,
                                             AiSportSessionPlan plan, long elapsed,
                                             long scoreDate, int taskId) {
        if (plan == null || elapsed < 1_000L || elapsed > plan.durationMillis) {
            throw new IllegalArgumentException("invalid planned session duration");
        }
        long score = sport.onlyTime ? elapsed : plan.curve.countAt(elapsed);
        String key = "ai:" + sport.sportId + ":" + mode.uploadType + ":" + scoreDate
                + ":" + plan.targetCount + ":" + plan.durationMillis;
        String uuid = UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)).toString();
        return create(sport, mode, score, elapsed, scoreDate, uuid, taskId);
    }

    /**
     * D5：用户点「跳过等待」时，按服务端目标指标直接生成完整表单（目标值反推），
     * 不按当前进度累积。score/timeConsume/speed 三个字段全部来自 {@link AiTargetProfile}，
     * 其中 speed 原样使用服务端 frequency（不重算，避免四舍五入偏差）。
     */
    public static JumpRopePayload forServerTarget(AiSport sport, AiSportMode mode,
                                                  AiTargetProfile profile, long scoreDate) {
        if (sport == null || mode == null || profile == null) {
            throw new IllegalArgumentException("sport, mode and server profile required");
        }
        AiSportMode validated = AiSportMode.fromRecord(sport, mode.uploadType);
        long score = sport.onlyTime ? profile.durationMillis() : profile.targetCount();
        long timeConsume = profile.durationMillis();
        long speed = profile.speed();
        if (score < 1L || timeConsume < 1_000L) {
            throw new IllegalArgumentException("server target produces invalid form");
        }
        String key = "ai-server:" + sport.sportId + ":" + validated.uploadType + ":"
                + scoreDate + ":" + profile.targetCount() + ":" + timeConsume;
        String uuid = UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)).toString();
        return new JumpRopePayload(sport.sportId, validated.uploadType, score, timeConsume, speed,
                calories(sport, score), scoreDate, uuid, (int) profile.taskId, sport.displayName);
    }

    /** Original full-minute jump-rope behavior retained for existing callers. */
    public static JumpRopePayload fromCurve(long seed, long duration, long scoreDate, int taskId) {
        return forSession(AiSportCatalog.require(2), AiSportMode.FREE,
                seed, duration, duration, scoreDate, taskId);
    }

    private static String calories(AiSport sport, long score) {
        if ("SitAndReach".equals(sport.sdkName)) return "0";
        float factor = sport.sportId == 2 ? 0.2f : sport.sportId == 19 ? 0.15f : 0.2857143f;
        int count = (int) (sport.onlyTime ? score / 1_000L : score);
        return String.valueOf(new BigDecimal(String.valueOf(count * factor))
                .setScale(1, RoundingMode.HALF_UP).floatValue());
    }

    /** Restores the exact persisted body fields without recomputing a retry differently. */
    public static JumpRopePayload fromRecord(com.campus.rollrun.data.WorkoutRecord record) {
        AiSport sport = AiSportCatalog.forRecord(record.sportId, record.kind);
        AiSportMode.fromRecord(sport, record.type);
        return new JumpRopePayload(record.sportId, record.type, record.count,
                record.durationSeconds * 1_000L, record.speed, record.consume,
                record.startedAtMillis, record.uuid, record.taskId, record.kind);
    }

    public Map<String, Object> toBody() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("sportId", sportId);
        body.put("type", type);
        body.put("score", String.valueOf(score));
        body.put("timeConsume", timeConsume);
        body.put("speed", String.valueOf(speed));
        body.put("consume", consume);
        body.put("scoreDate", scoreDate);
        body.put("uuid", uuid);
        body.put("taskId", taskId);
        return body;
    }

    public static Map<String, Object> mediaLink(long recordId, String exerciseMediaUrl) {
        if (recordId <= 0 || exerciseMediaUrl == null || exerciseMediaUrl.isEmpty()) {
            throw new IllegalArgumentException("server id and remote media url required");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", String.valueOf(recordId));
        body.put("exerciseMediaUrl", exerciseMediaUrl);
        return body;
    }
}

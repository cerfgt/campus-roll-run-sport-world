package com.campus.rollrun.jumprope;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 服务端下发的 AI 目标指标（D4/D5 的唯一合法默认值来源）。
 *
 * <p>数据来源（原包 jadx_r7 静态 RE，见 {@code D4D5_SERVER_CONTRACT.md} 与 V78 逆向证据）：
 * <ul>
 *   <li><b>V78 主链路</b>：{@code GET api/v1/ai/sport/score/info?taskId&scoreDate} →
 *       {@code SportRecord.scoreList[]} → {@code Score.goalCount}（每日达标数：计数类=次，
 *       纯时长类=分钟，×60 归一成秒——原厂 Score.OooO0Oo()）。来源标记
 *       {@link #SOURCE_SCORE_INFO}。</li>
 *   <li><b>兜底链路</b>：{@code GET api/v1/sport/ai/info?id=<sportId>} →
 *       {@code SportDetailEntity.number}（用户实测判定为历史总数，不作每日目标）、
 *       {@code frequency}（频率，仍是两条链路的必需字段）。来源标记
 *       {@link #SOURCE_NUMBER_FALLBACK}；无 score/info 时的旧路径为 {@link #SOURCE_SERVER}。</li>
 *   <li>{@code GET api/v592/sport/ai/aiTask} → {@code HomeAiStatus.id}（当前任务 taskId，上传必带，
 *       同时是 score/info 的主键）</li>
 * </ul>
 *
 * <p>本类**不做任何本地合成**：没有服务端响应就没有 profile，调用方必须 fail-closed（禁止开始/跳过）。
 * 频率/目标数到"时长/速度"的换算是上传契约的算术映射（score 次 ↔ timeConsume 毫秒 ↔ speed 次/分），
 * 换算公式集中在此处并写入验收报告的映射表。
 *
 * <p>V64 F1 单位修正（legacy 兜底路径假设，已标注）：服务端 {@code number} 的语义按 {@code model}
 * 区分——计数类（model=0）number=次数；纯时长类（model=1）number=<b>秒</b>（V62 实采：平板支撑/
 * 坐位体前屈 number=180，180ms 物理不可能，180s=3min 为标准体测目标）。
 * timeConsume = number×1000ms。
 *
 * <p>V78 单位修正（score/info 主链路，按原厂 Score.java 直译）：纯时长类 dailyGoalCount 单位=分钟
 * （原厂 Score.OooO0Oo() = goalCount×60 归一成秒），timeConsume = goalCount×60000ms；
 * 计数类 score = goalCount 次，timeConsume = goalCount÷frequency 分钟取整秒。
 */
public final class AiTargetProfile {
    public static final String SOURCE_SERVER = "server";
    /** V78：每日达标数来自 score/info 链路。 */
    public static final String SOURCE_SCORE_INFO = "server_score_info";
    /** V78：score/info 不可用（无任务/无该运动条目/请求失败），退回 sport/ai/info number 并标注。 */
    public static final String SOURCE_NUMBER_FALLBACK = "server_number_fallback";

    /** 服务端返回的原始字段（未做任何修改，用于报告逐项对照）：计数类=次数；纯时长类=秒。 */
    public final int sportId;
    public final long taskId;
    public final long serverNumber;
    public final int serverFrequency;
    public final String serverName;
    public final String serverType;
    public final boolean onlyTime;
    public final String rawJson;
    public final long fetchedAtMillis;

    /** V78：每日达标数（Score.goalCount 直传）；0 = 无 score/info 数据（legacy 兜底路径）。 */
    public final long dailyGoalCount;
    /** V78：score/info 条目的 model（1=纯时长）；dailyGoalCount==0 时为 0。 */
    public final int dailyModel;
    /** V78：score/info 查询日期（yyyy-MM-dd）。 */
    public final String dailyScoreDate;
    /** V78：目标来源标记（SOURCE_* 常量之一）。 */
    public final String source;

    private AiTargetProfile(int sportId, long taskId, long serverNumber, int serverFrequency,
                            String serverName, String serverType, boolean onlyTime,
                            String rawJson, long fetchedAtMillis, long dailyGoalCount,
                            int dailyModel, String dailyScoreDate, String source) {
        this.sportId = sportId;
        this.taskId = taskId;
        this.serverNumber = serverNumber;
        this.serverFrequency = serverFrequency;
        this.serverName = serverName == null ? "" : serverName;
        this.serverType = serverType == null ? "" : serverType;
        this.onlyTime = onlyTime;
        this.rawJson = rawJson == null ? "" : rawJson;
        this.fetchedAtMillis = fetchedAtMillis;
        this.dailyGoalCount = dailyGoalCount;
        this.dailyModel = dailyModel;
        this.dailyScoreDate = dailyScoreDate == null ? "" : dailyScoreDate;
        this.source = source;
    }

    /**
     * 由服务端原文构造（legacy：目标=number）；字段不完整直接抛错，绝不回退到本地常量。
     *
     * <p>V64 F1：纯时长类（model=1）的 {@code number} 按秒解释（见类注释假设标注），
     * 合法区间 [1, 86400] 秒——上界 24h 同时充当单位混淆守卫：若服务端改发毫秒
     * （如 120000），按秒解释会超过 24h，此处 fail-closed 拒绝而不是静默上传 33 小时成绩。
     */
    public static AiTargetProfile fromServer(int sportId, long taskId, long number, int frequency,
                                             String name, String type, boolean onlyTime,
                                             String rawJson, long fetchedAtMillis) {
        return fromServer(sportId, taskId, number, frequency, name, type, onlyTime,
                rawJson, fetchedAtMillis, SOURCE_SERVER);
    }

    /** 同 {@link #fromServer}，但允许调用方标记目标来源（V78 兜底路径用）。 */
    public static AiTargetProfile fromServer(int sportId, long taskId, long number, int frequency,
                                             String name, String type, boolean onlyTime,
                                             String rawJson, long fetchedAtMillis, String source) {
        if (sportId <= 0) throw new IllegalArgumentException("sportId must be positive");
        if (number <= 0) throw new IllegalArgumentException("server number missing: " + number);
        if (frequency <= 0) throw new IllegalArgumentException("server frequency missing: " + frequency);
        if (onlyTime && (number < 1L || number > 86_400L)) {
            throw new IllegalArgumentException("duration sport needs server number(seconds) in [1,86400], got " + number);
        }
        return new AiTargetProfile(sportId, taskId, number, frequency, name, type, onlyTime,
                rawJson, fetchedAtMillis, 0L, 0, "", source);
    }

    /**
     * V78 主链路：每日达标数来自 score/info（原厂 Score.java 直译语义）。
     *
     * <ul>
     *   <li>计数类（model=0）：dailyGoalCount 单位=次，合法区间 [1, 100000]。</li>
     *   <li>纯时长类（model=1）：dailyGoalCount 单位=分钟（原厂 Score.OooO0Oo ×60 归一成秒），
     *       合法区间 [1, 1440] 分钟——与 legacy 的 24h 单位混淆守卫同界。</li>
     *   <li>model 与 onlyTime 不一致（如计数类条目配到纯时长运动）视为服务端契约漂移，
     *       fail-closed 抛错，由调用方退回 number 兜底并标注。</li>
     *   <li>legacyNumber 仅作报告对照，可为 0——主链路不依赖 sport/ai/info 的 number。</li>
     * </ul>
     */
    public static AiTargetProfile fromDailyGoal(int sportId, long taskId, long dailyGoalCount,
                                                int dailyModel, int frequency, String name,
                                                String type, boolean onlyTime, long legacyNumber,
                                                String scoreDate, String rawJson,
                                                long fetchedAtMillis) {
        if (sportId <= 0) throw new IllegalArgumentException("sportId must be positive");
        if (frequency <= 0) throw new IllegalArgumentException("server frequency missing: " + frequency);
        if (onlyTime != (dailyModel == 1)) {
            throw new IllegalArgumentException("score/info model mismatch: onlyTime=" + onlyTime
                    + " dailyModel=" + dailyModel);
        }
        if (onlyTime) {
            if (dailyGoalCount < 1L || dailyGoalCount > 1_440L) {
                throw new IllegalArgumentException("duration sport needs daily goal(minutes) in [1,1440], got " + dailyGoalCount);
            }
        } else {
            if (dailyGoalCount < 1L || dailyGoalCount > 100_000L) {
                throw new IllegalArgumentException("count sport needs daily goal(count) in [1,100000], got " + dailyGoalCount);
            }
        }
        return new AiTargetProfile(sportId, taskId, legacyNumber, frequency, name, type, onlyTime,
                rawJson, fetchedAtMillis, dailyGoalCount, dailyModel, scoreDate, SOURCE_SCORE_INFO);
    }

    /** V78：是否持有 score/info 每日达标数。 */
    public boolean hasDailyGoal() {
        return dailyGoalCount > 0;
    }

    /** 目标次数（计数类运动）；纯时长运动为 0。V78：主链路=每日达标数，兜底=number。 */
    public int targetCount() {
        if (onlyTime) return 0;
        return (int) (hasDailyGoal() ? dailyGoalCount : serverNumber);
    }

    /**
     * 达标时长：
     * <ul>
     *   <li>纯时长：V78 主链路 = 每日达标数（分钟）×60000ms；legacy = number 秒 ×1000。</li>
     *   <li>计数类 = 目标次 ÷ frequency 次/分，向上取整到整秒（目标优先每日达标数）。</li>
     * </ul>
     */
    public long durationMillis() {
        if (onlyTime) {
            return hasDailyGoal() ? dailyGoalCount * 60_000L : serverNumber * 1_000L;
        }
        long base = hasDailyGoal() ? dailyGoalCount : serverNumber;
        long seconds = (long) Math.ceil(base * 60.0 / serverFrequency);
        return Math.max(1L, seconds) * 1_000L;
    }

    /** 上传 speed 字段（次/分）；纯时长运动上传 0。 */
    public long speed() {
        return onlyTime ? 0L : serverFrequency;
    }

    /** D4/D5 报告的『服务端指标 → 上传值』映射（与 JumpRopePayload.toBody 的键一致）。 */
    public Map<String, Object> mappedUploadFields() {
        Map<String, Object> mapped = new LinkedHashMap<>();
        mapped.put("server.number", serverNumber);
        mapped.put("server.frequency", serverFrequency);
        mapped.put("server.taskId(from aiTask)", taskId);
        if (hasDailyGoal()) {
            mapped.put("server.scoreInfo.goalCount", dailyGoalCount);
            mapped.put("server.scoreInfo.model", dailyModel);
            mapped.put("server.scoreInfo.scoreDate", dailyScoreDate);
        }
        mapped.put("server.targetSource", source);
        mapped.put("upload.score", targetCount());
        mapped.put("upload.timeConsume", durationMillis());
        mapped.put("upload.speed", speed());
        return mapped;
    }

    public String describe() {
        StringBuilder text = new StringBuilder();
        text.append("source=").append(source)
                .append(" sportId=").append(sportId)
                .append(" taskId=").append(taskId)
                .append(" number=").append(serverNumber)
                .append(" frequency=").append(serverFrequency);
        if (hasDailyGoal()) {
            text.append(" dailyGoalCount=").append(dailyGoalCount)
                    .append(" dailyModel=").append(dailyModel)
                    .append(" scoreDate=").append(dailyScoreDate);
        }
        text.append(" targetCount=").append(targetCount())
                .append(" durationMs=").append(durationMillis())
                .append(" speed=").append(speed());
        return text.toString();
    }
}

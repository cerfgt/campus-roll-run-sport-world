package com.campus.rollrun.net;

import java.util.List;

/**
 * 原包 {@code entity/ai/SportRecord} 直译（GET api/v1/ai/sport/score/info 响应 data）。
 *
 * <p>证据：work/dynamic/jadx_r7/sources/com/zjwh/android_wh_physicalfitness/entity/ai/SportRecord.java
 * （runtime_7.dex），方法为 jadx 混淆名直译：
 * <ul>
 *   <li>{@code OooO0oo()}（任务是否过期）＝ {@code taskEndDate <= systemDate}。</li>
 *   <li>{@code OooOO0o()}（剩余天数）＝ {@code (taskEndDate - systemDate) / 86400000}。</li>
 *   <li>{@code OooOOO0()}（当日已完成运动项数）＝ {@code scoreList} 中 {@code Score.OooO0o0()==true} 的条数。</li>
 *   <li>{@code OooOO0O()}（剩余运动项数）＝ {@code goalSportCount - 当日已完成运动项数}。</li>
 *   <li>{@code OooO()}（当日任务未完成）＝ {@code goalSportCount > 当日已完成运动项数}。</li>
 *   <li>{@code OooOO0(timeStamp)}（按日查打卡格）＝ calendarList 中 scoreDate 同日的元素，否则 null。</li>
 * </ul>
 *
 * <p>scoreDate 请求格式为 {@code yyyy-MM-dd}（原厂 AppExtendKt.OooOO0O / dateFormat1，
 * SportClockActivity.java:161-163；core/AppExtendKt.java:214-215）。
 */
public final class AiScoreRecord {
    public List<AiScoreCalendar> calendarList;
    /** 任务级展示值（打卡页 “finishCount/goalCount”，SportClockActivity.java:131）。 */
    public int finishCount;
    /** 任务级展示值（同上）。 */
    public int goalCount;
    /** 当日要求完成的运动项数（原厂 OooOO0O/OooO 用于剩余与完成判定）。 */
    public int goalSportCount;
    /** 查询日期（yyyy-MM-dd，服务端回显）。 */
    public String scoreDate;
    /** 当日各运动达标明细（每项含每日达标数 goalCount）。 */
    public List<AiDailyScore> scoreList;
    public long systemDate;
    public long taskEndDate;
    public long taskStartDate;

    public AiScoreRecord() {
    }

    public AiScoreRecord(List<AiScoreCalendar> calendarList, int finishCount, int goalCount,
                         int goalSportCount, String scoreDate, List<AiDailyScore> scoreList,
                         long systemDate, long taskEndDate, long taskStartDate) {
        this.calendarList = calendarList;
        this.finishCount = finishCount;
        this.goalCount = goalCount;
        this.goalSportCount = goalSportCount;
        this.scoreDate = scoreDate;
        this.scoreList = scoreList;
        this.systemDate = systemDate;
        this.taskEndDate = taskEndDate;
        this.taskStartDate = taskStartDate;
    }

    /** 原厂 SportRecord.OooO0oo()：任务已过期。 */
    public boolean isExpired() {
        return taskEndDate <= systemDate;
    }

    /** 原厂 SportRecord.OooOO0o()：剩余天数。 */
    public long daysLeft() {
        return (taskEndDate - systemDate) / 86_400_000L;
    }

    /** 原厂 SportRecord.OooOOO0()：当日已达标的运动项数。 */
    public int reachedCount() {
        if (scoreList == null) return 0;
        int reached = 0;
        for (AiDailyScore score : scoreList) {
            if (score != null && score.isReached()) reached++;
        }
        return reached;
    }

    /** 原厂 SportRecord.OooOO0O()：当日剩余运动项数。 */
    public int remainingCount() {
        return goalSportCount - reachedCount();
    }

    /** 原厂 SportRecord.OooO()：当日任务尚未完成。 */
    public boolean isDayIncomplete() {
        return goalSportCount > reachedCount();
    }

    /** 按运动 id 取当日达标明细；无该运动条目返回 null（调用方走兜底并标注）。 */
    public AiDailyScore forSport(int sportId) {
        if (scoreList == null) return null;
        for (AiDailyScore score : scoreList) {
            if (score != null && score.sportId == sportId) return score;
        }
        return null;
    }
}

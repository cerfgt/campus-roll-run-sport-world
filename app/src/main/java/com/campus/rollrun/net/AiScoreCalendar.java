package com.campus.rollrun.net;

/**
 * 原包 {@code entity/ai/Calendar} 直译（score/info 链路 SportRecord.calendarList 元素）。
 *
 * <p>证据：work/dynamic/jadx_r7/sources/com/zjwh/android_wh_physicalfitness/entity/ai/Calendar.java
 * （runtime_7.dex）。构造 {@code Calendar(long scoreDate, int status)}；status 为当日打卡状态
 * （SportClockActivity$onResume$1:147 读取 {@code calendar.getStatus()}，缺省 -1）。
 */
public final class AiScoreCalendar {
    public long scoreDate;
    public int status;

    public AiScoreCalendar() {
    }

    public AiScoreCalendar(long scoreDate, int status) {
        this.scoreDate = scoreDate;
        this.status = status;
    }
}

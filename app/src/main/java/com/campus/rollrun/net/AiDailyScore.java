package com.campus.rollrun.net;

/**
 * 原包 {@code entity/ai/Score} 直译（GET api/v1/ai/sport/score/info 响应 SportRecord.scoreList 元素）。
 *
 * <p>证据：work/dynamic/jadx_r7/sources/com/zjwh/android_wh_physicalfitness/entity/ai/Score.java
 * （runtime_7.dex），方法为 jadx 混淆名直译：
 * <ul>
 *   <li>{@code OooO00o()}（达标进度值）＝ model==1 ? finishCount/1000 : finishCount ——
 *       纯时长类的 {@code finishCount} 单位是毫秒，先归一成秒再比较。</li>
 *   <li>{@code OooO0Oo()}（达标目标值）＝ model==1 ? goalCount*60 : goalCount ——
 *       纯时长类的 {@code goalCount} 单位是分钟（×60 归一成秒）。打卡页渲染
 *       {@code finish + "/" + goal + ("s" | "")}（adapter/o00OOO00.java:26,48）与该单位一致。</li>
 *   <li>{@code OooO0o0()}（是否达标）＝ 进度值 ≥ 目标值。</li>
 *   <li>{@code OooO0o()} ＝ {@code model == 1}（纯时长判定）。</li>
 * </ul>
 *
 * <p>结论（V78 核心）：{@code goalCount} 即“每日达标数”——计数类单位＝次；纯时长类单位＝分钟。
 * 这取代复刻包此前取自 sport/ai/info {@code number} 的目标（用户实测判定 number=752 为历史总数）。
 */
public final class AiDailyScore {
    /** 该运动当日累计完成量：计数类＝次；纯时长类＝毫秒（原厂 Score.OooO00o 除以 1000 归一成秒）。 */
    public int finishCount;
    /** 每日达标数：计数类＝次；纯时长类＝分钟（原厂 Score.OooO0Oo 乘 60 归一成秒）。 */
    public int goalCount;
    /** 1 = 纯时长类（秒↔分钟换算）；0 = 计数类。 */
    public int model;
    public String sportName;
    public int sportId;

    public AiDailyScore() {
    }

    public AiDailyScore(int finishCount, int goalCount, int model, String sportName, int sportId) {
        this.finishCount = finishCount;
        this.goalCount = goalCount;
        this.model = model;
        this.sportName = sportName;
        this.sportId = sportId;
    }

    /** 原厂 Score.OooO0o()：model==1 即纯时长类。 */
    public boolean isOnlyTime() {
        return model == 1;
    }

    /** 原厂 Score.OooO00o()：达标进度值（归一成秒/次）。 */
    public long achievedSeconds() {
        return isOnlyTime() ? finishCount / 1000L : finishCount;
    }

    /** 原厂 Score.OooO0Oo()：达标目标值（归一成秒/次）。 */
    public long goalSeconds() {
        return isOnlyTime() ? goalCount * 60L : goalCount;
    }

    /** 原厂 Score.OooO0o0()：当日该运动是否已达标。 */
    public boolean isReached() {
        return achievedSeconds() >= goalSeconds();
    }
}

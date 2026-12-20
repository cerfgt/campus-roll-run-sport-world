package com.campus.rollrun.net;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/**
 * V78：score/info 实体语义对照原厂（jadx_r7 runtime_7.dex 逐行直译）。
 *
 * <p>原厂证据（com/zjwh/android_wh_physicalfitness/entity/ai/Score.java、SportRecord.java）：
 * <ul>
 *   <li>Score.OooO00o() = model==1 ? finishCount/1000 : finishCount（纯时长类 finish 单位=毫秒）</li>
 *   <li>Score.OooO0Oo() = model==1 ? goalCount*60 : goalCount（纯时长类 goal 单位=分钟）</li>
 *   <li>Score.OooO0o0() = 上述两值比较（当日达标判定）；打卡页渲染 “finish/goal[+s]”。</li>
 *   <li>SportRecord.OooOOO0()/OooOO0O()/OooO()/OooO0oo()/OooOO0o() 直译为
 *       reachedCount/remainingCount/isDayIncomplete/isExpired/daysLeft。</li>
 * </ul>
 */
public final class AiDailyScoreSemanticsTest {

    /** 计数类（model=0）：finish/goal 单位=次。 */
    @Test public void countScoreGoalSemantics() {
        AiDailyScore partial = new AiDailyScore(30, 100, 0, "跳绳", 2);
        assertFalse(partial.isOnlyTime());
        assertEquals(30L, partial.achievedSeconds());
        assertEquals(100L, partial.goalSeconds());
        assertFalse(partial.isReached());

        AiDailyScore reached = new AiDailyScore(100, 100, 0, "跳绳", 2);
        assertTrue(reached.isReached());
    }

    /** 纯时长类（model=1）：finishCount=毫秒 → 秒；goalCount=分钟 → ×60 秒。 */
    @Test public void durationScoreGoalSemantics() {
        AiDailyScore partial = new AiDailyScore(90_000, 3, 1, "平板支撑", 19);
        assertTrue(partial.isOnlyTime());
        assertEquals(90L, partial.achievedSeconds());
        assertEquals(180L, partial.goalSeconds());
        assertFalse(partial.isReached());

        AiDailyScore reached = new AiDailyScore(180_000, 3, 1, "平板支撑", 19);
        assertEquals(180L, reached.achievedSeconds());
        assertTrue(reached.isReached());
    }

    /** 原厂 SportRecord 方法直译：剩余/完成/过期/按运动取条目。 */
    @Test public void recordHelperSemanticsMirrorOriginal() {
        AiScoreRecord record = new AiScoreRecord(
                Collections.singletonList(new AiScoreCalendar(1_796_580_000_000L, 1)),
                2, 7, 5, "2026-12-15",
                Arrays.asList(
                        new AiDailyScore(100, 100, 0, "跳绳", 2),
                        new AiDailyScore(90_000, 3, 1, "平板支撑", 19)),
                1_796_580_000_000L,
                1_796_666_400_000L, // systemDate + 86_400_000ms = 整 1 天
                1_796_571_360_000L); // systemDate - 1 天
        assertEquals(1, record.reachedCount());          // OooOOO0(): 仅跳绳达标
        assertEquals(4, record.remainingCount());        // OooOO0O(): 5 - 1
        assertTrue(record.isDayIncomplete());            // OooO(): 5 > 1
        assertFalse(record.isExpired());                 // OooO0oo(): taskEnd > system
        assertEquals(1L, record.daysLeft());             // OooOO0o(): (taskEnd-system)/86400000
        assertEquals(100, record.forSport(2).goalCount);
        assertNull(record.forSport(999));
    }

    /** forSport 空列表/空条目防御：不抛错返回 null（调用方走兜底并标注）。 */
    @Test public void forSportToleratesMissingList() {
        AiScoreRecord record = new AiScoreRecord();
        assertNull(record.forSport(2));
        record.scoreList = Collections.singletonList(null);
        assertNull(record.forSport(2));
        assertEquals(0, record.reachedCount());
    }
}

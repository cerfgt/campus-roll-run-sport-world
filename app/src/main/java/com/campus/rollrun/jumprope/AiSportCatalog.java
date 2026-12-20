package com.campus.rollrun.jumprope;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/** Complete 1..20 mapping from core/o00O00o0.java:15 in the original client. */
public final class AiSportCatalog {
    private static final List<AiSport> ALL = Collections.unmodifiableList(Arrays.asList(
            new AiSport(1, "SitUp", "仰卧起坐", false),
            new AiSport(2, "JumpRope", "跳绳", false),
            new AiSport(3, "PushUp", "俯卧撑", false),
            new AiSport(4, "JumpJack", "开合跳", false),
            new AiSport(5, "DeepSquat", "深蹲", false),
            new AiSport(6, "GluteBridge", "臀桥", false),
            new AiSport(7, "OneLegJump", "单脚跳", false),
            new AiSport(8, "HalfSquatJump", "半蹲跳", false),
            new AiSport(9, "DeepSquatJump", "深蹲跳", false),
            new AiSport(10, "UpwardLeg", "高抬腿", false),
            new AiSport(11, "TwoLegsJump", "两头起", false),
            new AiSport(12, "ArmsRound", "双臂环绕", false),
            new AiSport(13, "AbdominalJump", "收腹跳", false),
            new AiSport(14, "SitCycling", "仰卧踩单车", false),
            new AiSport(15, "ASLR", "ASLR", false),
            new AiSport(16, "SitAndReach", "坐位体前屈", true),
            new AiSport(17, "Crunch", "卷腹", false),
            new AiSport(18, "Burpee", "波比跳", false),
            new AiSport(19, "Plank", "平板支撑", true),
            new AiSport(20, "PulseUp", "PulseUp", false)));

    private AiSportCatalog() { }

    public static List<AiSport> all() { return ALL; }

    public static AiSport require(int sportId) {
        if (sportId >= 1 && sportId <= ALL.size()) return ALL.get(sportId - 1);
        throw new IllegalArgumentException("unknown AI sportId=" + sportId);
    }

    public static AiSport forRecord(int sportId, String displayName) {
        if (sportId >= 1 && sportId <= ALL.size()) {
            AiSport known = ALL.get(sportId - 1);
            if (displayName == null || displayName.isEmpty() || known.displayName.equals(displayName)) {
                return known;
            }
            return new AiSport(sportId, known.sdkName, displayName, known.onlyTime);
        }
        String name = displayName == null || displayName.isEmpty() ? "AI " + sportId : displayName;
        boolean onlyTime = name.contains("平板支撑") || name.contains("平板支撐")
                || name.contains("坐位体前屈") || name.contains("坐位體前屈");
        return new AiSport(sportId, "Unknown", name, onlyTime);
    }
}

package com.campus.rollrun.jumprope;

/** UI modes and their exact upload type from AiSportReportViewModel. */
public enum AiSportMode {
    TIMER("计时", 1),
    COUNT("计数", 2),
    DURATION("纯时长", 3),
    FREE("自由 / 不限", 4);

    public final String displayName;
    public final int uploadType;

    AiSportMode(String displayName, int uploadType) {
        this.displayName = displayName;
        this.uploadType = uploadType;
    }

    public static AiSportMode fromRecord(AiSport sport, int type) {
        if (type == 4) return FREE;
        if (sport.onlyTime && type == 3) return DURATION;
        if (!sport.onlyTime && type == 1) return TIMER;
        if (!sport.onlyTime && type == 2) return COUNT;
        throw new IllegalArgumentException("invalid mode for " + sport.displayName + ": " + type);
    }

    @Override public String toString() { return displayName + " · type=" + uploadType; }
}

package com.campus.rollrun.run;

/** Active upload forms recovered from the 7.3.80 client. */
public enum RunMode {
    CREDIT_RANDOM(1, 0, "计分跑·随机"),
    CREDIT_SEQUENCE(1, 1, "计分跑·顺序"),
    CREDIT_DESTINATION(1, 2, "计分跑·终点"),
    FREE(4, 0, "自由跑"),
    INDOOR(5, 0, "室内锻炼"),
    OUTDOOR(6, 0, "户外跑");

    public final int sportType;
    public final int policy;
    private final String displayName;

    RunMode(int sportType, int policy, String displayName) {
        this.sportType = sportType;
        this.policy = policy;
        this.displayName = displayName;
    }

    public String displayName() { return displayName; }
    public boolean isIndoor() { return this == INDOOR; }
    public boolean isCredit() { return sportType == 1; }

    public static RunMode of(int sportType, int policy) {
        for (RunMode mode : values()) {
            if (mode.sportType == sportType && mode.policy == policy) return mode;
        }
        throw new IllegalArgumentException("Unsupported run form: sportType=" + sportType + ", policy=" + policy);
    }
}

package com.campus.rollrun.jumprope;

/** One AI business sport and its original SDK recognition key. */
public final class AiSport {
    public final int sportId;
    public final String sdkName;
    public final String displayName;
    public final boolean onlyTime;

    public AiSport(int sportId, String sdkName, String displayName, boolean onlyTime) {
        if (sportId <= 0 || sdkName == null || sdkName.isEmpty()
                || displayName == null || displayName.isEmpty()) {
            throw new IllegalArgumentException("invalid AI sport");
        }
        this.sportId = sportId;
        this.sdkName = sdkName;
        this.displayName = displayName;
        this.onlyTime = onlyTime;
    }

    @Override public String toString() {
        return sportId + " · " + displayName + " / " + sdkName;
    }
}

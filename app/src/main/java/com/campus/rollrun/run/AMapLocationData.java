package com.campus.rollrun.run;

/** Exact field mapping of the original o00o0O0.OooOO0.OooO0o AMapLocation funnel. */
public final class AMapLocationData {
    public final int satellites;
    public final double latitude, longitude;
    public final long timeMillis;
    public final int locationType;
    public final float accuracy;
    public final boolean isGps;
    public final double altitude;
    public final float bearing;
    public final int gpsAccuracyStatus;
    public final float speed;
    public final double bLatitude = -1, bLongitude = -1;
    public final int conScenario;
    public final String provider;
    public final int state = 1;
    public final String address, adCode, coordType;
    public final int trustedLevelMinus1;
    public final double disToRealLocation = 0;

    public AMapLocationData(com.amap.api.location.AMapLocation location) {
        satellites = location.getSatellites(); latitude = location.getLatitude(); longitude = location.getLongitude();
        timeMillis = location.getTime(); locationType = location.getLocationType(); accuracy = location.getAccuracy();
        isGps = locationType == 1; altitude = location.getAltitude(); bearing = location.getBearing();
        gpsAccuracyStatus = location.getGpsAccuracyStatus(); speed = location.getSpeed(); conScenario = location.getConScenario();
        provider = location.getProvider(); address = location.getAddress(); adCode = location.getAdCode();
        String coord = location.getCoordType(); coordType = coord == null ? "" : coord.toLowerCase(java.util.Locale.ROOT);
        trustedLevelMinus1 = location.getTrustedLevel() - 1;
    }
}

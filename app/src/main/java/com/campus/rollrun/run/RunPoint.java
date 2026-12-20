package com.campus.rollrun.run;

/** Server FivePoint; coordinate and identity fields intentionally retain the wire names. */
public final class RunPoint {
    public long flag;
    public int id;
    public int isFixed;
    public boolean isPass;
    public double lat;
    public double lon;
    public String pointName;
    public int state;
    public double glon = -1;
    public double glat = -1;
    public int position = 999;

    public int id() { return id; }
    public int position() { return position; }
    public String pointName() { return pointName; }
    public int isFixed() { return isFixed; }
    public boolean isPass() { return isPass; }

    public GeoPoint toGeoPoint() { return new GeoPoint(glat, glon); }

    RunPoint copy() {
        RunPoint copy = new RunPoint();
        copy.flag = flag; copy.id = id; copy.isFixed = isFixed; copy.isPass = isPass;
        copy.lat = lat; copy.lon = lon; copy.pointName = pointName; copy.state = state;
        copy.glon = glon; copy.glat = glat; copy.position = position;
        return copy;
    }

    void validate() {
        new GeoPoint(lat, lon);
        new GeoPoint(glat, glon);
        if (pointName == null) throw new IllegalArgumentException("Server pointName is missing");
    }
}

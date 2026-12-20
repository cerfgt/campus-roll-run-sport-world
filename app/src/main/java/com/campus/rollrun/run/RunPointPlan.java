package com.campus.rollrun.run;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One server-issued checkpoint group and the GCJ-02 route used for generation.
 *
 * <p>V74: the point list is a verbatim server group — the order of {@link #points()} is the wire
 * order (array order), and the run order equals that order. Nothing here reorders or permutes.</p>
 */
public final class RunPointPlan {
    private final List<GeoPoint> route;
    private final List<RunPoint> points;

    RunPointPlan(List<RunPoint> points) { this(points, null); }

    /** Destination runs keep the device location as the outbound origin (it is still not a checkpoint). */
    RunPointPlan(List<RunPoint> points, GeoPoint prependStart) {
        if (points == null || points.isEmpty()) {
            throw new IllegalArgumentException("Server returned no run points");
        }
        // V75: the route is ONLY the checkpoint loop (cp1 → … → cpN, closed by the generator's
        // closing leg cpN → cp1). The device's current location is NOT prepended for checkpoint
        // modes — it is not a checkpoint, and prepending it produced a huge stray straight leg.
        List<GeoPoint> plannedRoute = new ArrayList<>();
        if (prependStart != null) plannedRoute.add(prependStart);
        for (RunPoint point : points) plannedRoute.add(point.toGeoPoint());
        this.route = Collections.unmodifiableList(plannedRoute);
        this.points = Collections.unmodifiableList(new ArrayList<>(points));
    }

    public List<GeoPoint> route() { return route; }
    public List<RunPoint> points() { return points; }
    public int size() { return points.size(); }

    /** Stable identity of the group contents in wire order (pointName + coords + isFixed). */
    public String groupKey() {
        StringBuilder sb = new StringBuilder();
        for (RunPoint p : points) {
            sb.append(p.pointName).append('|')
              .append(p.lat).append(',').append(p.lon).append('|')
              .append(p.glat).append(',').append(p.glon).append('|')
              .append(p.isFixed).append(';');
        }
        return sb.toString();
    }

    /** First and last point names in server order, for the selection dialog. */
    public String describe() {
        if (points.isEmpty()) return "空组";
        return points.size() + " 点 · " + points.get(0).pointName()
                + " → " + points.get(points.size() - 1).pointName();
    }
}

package com.campus.rollrun.run;

import android.content.Context;
import android.os.Bundle;
import com.amap.api.location.AMapLocationClient;
import com.amap.api.maps.*;
import com.amap.api.maps.model.*;
import java.util.*;

/** Map picker: first tap=start, second=end, subsequent taps=ordered waypoints. */
public final class RouteMapPicker {
    private final MapView mapView;
    private final AMap map;
    private final List<GeoPoint> points = new ArrayList<>();
    private final List<Marker> markers = new ArrayList<>();
    private final Polyline polyline;
    public RouteMapPicker(MapView mapView) {
        this.mapView = mapView; map = mapView.getMap();
        map.getUiSettings().setZoomControlsEnabled(false);
        map.moveCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(30.65, 104.08), 15));
        polyline = map.addPolyline(new PolylineOptions().color(0xff65fbd2).width(8));
        map.setOnMapClickListener(ll -> addPoint(new GeoPoint(ll.latitude, ll.longitude)));
    }
    public void addPoint(GeoPoint p) { points.add(p); redraw(); }
    public void undo() { if (!points.isEmpty()) points.remove(points.size()-1); redraw(); }
    public void clear() { points.clear(); redraw(); }
    public List<GeoPoint> route() { return new ArrayList<>(points); }
    private void redraw() {
        for (Marker m : markers) m.remove(); markers.clear();
        List<LatLng> line = new ArrayList<>();
        for (int i = 0; i < points.size(); i++) {
            GeoPoint p = points.get(i); LatLng ll = new LatLng(p.latitude, p.longitude); line.add(ll);
            String label = i == 0 ? "起" : i == 1 ? "终" : "途" + (i-1);
            markers.add(map.addMarker(new MarkerOptions().position(ll).title(label).snippet(p.toString())));
        }
        polyline.setPoints(line);
    }
    public void create(Bundle state) { mapView.onCreate(state); }
    public void resume() { mapView.onResume(); }
    public void pause() { mapView.onPause(); }
    public void destroy() { mapView.onDestroy(); }
    public void save(Bundle state) { mapView.onSaveInstanceState(state); }
    public void moveTo(GeoPoint point) { map.animateCamera(CameraUpdateFactory.newLatLngZoom(new LatLng(point.latitude, point.longitude), 16)); }
}

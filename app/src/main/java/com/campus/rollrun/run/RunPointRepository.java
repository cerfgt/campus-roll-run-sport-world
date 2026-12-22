package com.campus.rollrun.run;

import com.campus.rollrun.net.ApiException;
import com.campus.rollrun.net.BasicBean;
import com.campus.rollrun.net.CampusApi;
import com.campus.rollrun.net.Signature;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import retrofit2.Response;

/**
 * Blocking loader for the original client's server-issued credit-run FivePoint groups.
 *
 * <p>V74: the server point group is authoritative. Each fetch returns exactly one group whose
 * in-group order is the array order; the array is used verbatim (no permutation, no reordering,
 * no dropped points). The user picks which fetched group to run, and that group's order is the
 * run order.</p>
 *
 * <p>V77: CREDIT_SEQUENCE groups additionally go through the original factory route algorithm
 * ({@link SequenceRouteCalculator}: full permutation + distance-band pick + position written
 * back 0..n-1) before the plan is built. CREDIT_RANDOM / CREDIT_DESTINATION stay verbatim.</p>
 */
public final class RunPointRepository {
    /** Hard cap of fetches the caller may issue in one selection round (server: 5min ≤3). */
    public static final int MAX_GROUPS_PER_ROUND = 3;

    private static final Gson GSON = new Gson();
    private final CampusApi api;
    private final String salt;
    private final RunPointRateLimiter rateLimiter;
    /** V77: RNG for the sequence-run in-band uniform pick (factory uses Random.Default). */
    private final Random sequenceRandom;

    /** No client throttle (kept for callers/tests that manage cadence themselves). */
    public RunPointRepository(CampusApi api, String salt) {
        this(api, salt, null);
    }

    /** V38-D3: enforce the server 5min/≤3 fetch window before hitting api/v560. */
    public RunPointRepository(CampusApi api, String salt, RunPointRateLimiter rateLimiter) {
        this(api, salt, rateLimiter, new Random());
    }

    /** Test seam: deterministic sequence-run band pick. */
    RunPointRepository(CampusApi api, String salt, RunPointRateLimiter rateLimiter, Random sequenceRandom) {
        this.api = api;
        this.salt = salt == null ? "" : salt;
        this.rateLimiter = rateLimiter;
        this.sequenceRandom = sequenceRandom;
    }

    /**
     * Fetch one server group and use it as-is.
     *
     * <p>Kept for callers/tests that want a single group. Credit-run UI goes through
     * {@link #fetchGroups} + {@link #selectGroup} so the user can choose. The returned plan keeps
     * the server array order; destination run keeps only the first server point (original client
     * semantics unchanged). There is no local permutation anymore.</p>
     */
    public RunPointPlan fetch(RunMode mode, GeoPoint start, RunModeConfig config,
                              int unid, String uuid) throws IOException, ApiException {
        List<RunPointPlan> groups = fetchGroups(mode, start, config, unid, uuid, 1);
        return selectGroup(groups, 0);
    }

    /**
     * Fetch up to {@code wanted} distinct candidate groups (clamped to
     * {@link #MAX_GROUPS_PER_ROUND}) and return them in fetch order.
     *
     * <p>Each successful fetch is one server group. Duplicate groups (the server resend the same
     * five pointNames in the same order) are collapsed; the caller may get fewer than {@code wanted}
     * candidates. The rate limiter is consulted before every call and one slot is reserved per
     * attempt, so a selection round can never exceed the server window. A non-destination run
     * reuses the same request uuid for every fetch (one selection round = one run record).</p>
     */
    public List<RunPointPlan> fetchGroups(RunMode mode, GeoPoint start, RunModeConfig config,
                                          int unid, String uuid, int wanted)
            throws IOException, ApiException {
        validate(mode, start, config, uuid);
        int target = Math.max(1, Math.min(wanted, MAX_GROUPS_PER_ROUND));
        List<RunPointPlan> groups = new ArrayList<>();
        // V77: raw (pre-permutation) server groups are kept alongside so duplicate collapsing
        // stays order-independent of the sequence-run permutation applied later.
        List<List<RunPoint>> rawGroups = new ArrayList<>();
        ApiException lastError = null;
        for (int attempt = 0; attempt < target; attempt++) {
            if (rateLimiter != null && !rateLimiter.tryAcquire(System.currentTimeMillis())) {
                // Window is full: stop with whatever we already have rather than burning it.
                if (!groups.isEmpty()) break;
                long now = System.currentTimeMillis();
                throw new ApiException(-1, -1, "点位获取频控：5 分钟内最多 3 次，请错峰等待 "
                        + rateLimiter.waitMillis(now) + "ms");
            }
            try {
                List<RunPoint> points = fetchPoints(mode, start, config, unid, uuid);
                if (isDuplicate(rawGroups, points)) continue;
                rawGroups.add(points);
                groups.add(buildPlan(mode, config, points, start));
            } catch (ApiException e) {
                lastError = e;
                break;
            }
        }
        if (groups.isEmpty()) {
            if (lastError != null) throw lastError;
            throw new ApiException(200, -1, "服务器未返回可用点位组");
        }
        return Collections.unmodifiableList(groups);
    }

    /** Two-point overload kept for callers that pass an explicit uuid. */
    public List<RunPointPlan> fetchGroups(RunMode mode, GeoPoint start, RunModeConfig config,
                                          int unid, String uuid) throws IOException, ApiException {
        return fetchGroups(mode, start, config, unid, uuid, MAX_GROUPS_PER_ROUND);
    }

    /**
     * Pick the user-chosen group. Returns the group verbatim (server order preserved), with
     * {@code position} left untouched from the wire so the upload carries the server's own values.
     */
    public static RunPointPlan selectGroup(List<RunPointPlan> groups, int index) {
        if (groups == null || groups.isEmpty()) {
            throw new IllegalArgumentException("No candidate groups to select from");
        }
        if (index < 0 || index >= groups.size()) {
            throw new IllegalArgumentException("Selected group index out of range: " + index);
        }
        return groups.get(index);
    }

    /** Labels for the selection dialog: first point name → last point name, plus the count. */
    public static String describeGroup(RunPointPlan plan) {
        List<RunPoint> points = plan.points();
        if (points.isEmpty()) return "空组";
        String first = points.get(0).pointName();
        String last = points.get(points.size() - 1).pointName();
        return points.size() + " 点 · " + first + " → " + last;
    }

    private List<RunPoint> fetchPoints(RunMode mode, GeoPoint start, RunModeConfig config,
                                       int unid, String uuid) throws IOException, ApiException {
        int distance = config.minDistance();
        String path = mode == RunMode.CREDIT_DESTINATION
                ? "/api/v560/get/destinationRun/points" : "/api/v560/get/1/distance/" + distance;
        Map<String,Object> request = request(start, config, unid, uuid, path);
        Response<BasicBean<Object>> response = mode == RunMode.CREDIT_DESTINATION
                ? api.destinationRunPoints(request).execute()
                : api.creditRunPoints(1, distance, request).execute();
        Map<String,Object> data = asMap(require(response));
        List<RunPoint> points = parsePoints(data);
        if (mode == RunMode.CREDIT_DESTINATION) {
            return new ArrayList<>(Collections.singletonList(points.get(0)));
        }
        return points;
    }

    /**
     * V77: CREDIT_SEQUENCE applies the original factory route algorithm
     * (SequenceRouteCalculator — full permutation + distance-band pick + position
     * written back 0..n-1) to the raw server group BEFORE the RunPointPlan is built;
     * the resulting permutation's order is the plan's route/run order.
     * CREDIT_RANDOM / CREDIT_DESTINATION are used verbatim (the factory does not
     * reorder random or destination runs).
     */
    private RunPointPlan buildPlan(RunMode mode, RunModeConfig config, List<RunPoint> points, GeoPoint start) {
        if (mode == RunMode.CREDIT_SEQUENCE) {
            List<RunPoint> routed = SequenceRouteCalculator.calculateRoute(points,
                    config.sequenceStrength() == 1,
                    config.dayGoal(),
                    config.minDistance(),
                    sequenceRandom);
            return new RunPointPlan(routed);
        }
        if (mode == RunMode.CREDIT_DESTINATION) {
            return new RunPointPlan(points, start);
        }
        return new RunPointPlan(points);
    }

    private void validate(RunMode mode, GeoPoint start, RunModeConfig config, String uuid) {
        if (mode == null || !mode.isCredit()) throw new IllegalArgumentException("Credit run mode required");
        if (start == null || config == null || uuid == null || uuid.isEmpty()) {
            throw new IllegalArgumentException("Start, server policy and request uuid are required");
        }
        if (config.minDistance() <= 0) throw new IllegalArgumentException("Server minDistance must be positive");
    }

    /** True if {@code candidate} matches any already-collected raw group (collapse repeats). */
    private static boolean isDuplicate(List<List<RunPoint>> rawGroups, List<RunPoint> candidate) {
        for (List<RunPoint> seen : rawGroups) {
            if (sameGroup(seen, candidate)) return true;
        }
        return false;
    }

    private static boolean sameGroup(List<RunPoint> a, List<RunPoint> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) {
            RunPoint x = a.get(i), y = b.get(i);
            if (x.id != y.id || x.isFixed != y.isFixed || x.state != y.state) return false;
            if (Math.abs(x.lat - y.lat) > 1e-9 || Math.abs(x.lon - y.lon) > 1e-9) return false;
            if (Math.abs(x.glat - y.glat) > 1e-9 || Math.abs(x.glon - y.glon) > 1e-9) return false;
            String pn = x.pointName == null ? "" : x.pointName;
            String qn = y.pointName == null ? "" : y.pointName;
            if (!pn.equals(qn)) return false;
        }
        return true;
    }

    /** V74: server group is used verbatim — array order is the run order. */
    static List<RunPoint> parsePoints(Map<String,Object> data) throws ApiException {
        Object raw = data.get("pointsResModels");
        if (!(raw instanceof List)) throw new ApiException(200, -1, "pointsResModels is missing");
        List<RunPoint> parsed = GSON.fromJson(GSON.toJson(raw), com.google.gson.reflect.TypeToken.getParameterized(List.class, RunPoint.class).getType());
        if (parsed == null || parsed.isEmpty()) throw new ApiException(200, -1, "Server returned no run points");
        List<RunPoint> result = new ArrayList<>();
        int ordinal = 0;
        for (RunPoint point : parsed) {
            if (point == null) throw new ApiException(200, -1, "Server returned a null run point");
            try {
                point.validate();
            } catch (IllegalArgumentException e) {
                throw new ApiException(200, -1, "Invalid server run point: " + e.getMessage());
            }
            // V77: position is rewritten to the array ordinal 0..n-1 (original client
            // semantics — the passing order is its array index starting at 0; the wire
            // carries no usable position, all default 999).
            point.position = ordinal++;
            result.add(point);
        }
        return result;
    }

    private Map<String,Object> request(GeoPoint start, RunModeConfig config, int unid,
                                       String uuid, String path) {
        Map<String,Object> body = new LinkedHashMap<>();
        body.put("longitude", start.longitude);
        body.put("latitude", start.latitude);
        body.put("selectedUnid", unid);
        body.put("uuid", uuid);
        body.put("runec", "");
        body.put("runAreaId", config.runAreaId());
        body.put("sign", Signature.md5Lower("http://run.gxapp.iydsj.com" + path + salt));
        return body;
    }

    private static Object require(Response<BasicBean<Object>> response) throws ApiException {
        BasicBean<Object> bean = response.body();
        if (!response.isSuccessful() || bean == null) throw new ApiException(response.code(), -1, "HTTP " + response.code());
        if (!bean.isSuccess() || bean.data == null) throw new ApiException(response.code(), bean.error, bean.describe());
        return bean.data;
    }

    @SuppressWarnings("unchecked")
    private static Map<String,Object> asMap(Object data) throws ApiException {
        if (!(data instanceof Map)) throw new ApiException(200, -1, "Run point data is not an object");
        return (Map<String, Object>) data;
    }
}

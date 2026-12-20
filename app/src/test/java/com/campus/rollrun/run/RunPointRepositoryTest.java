package com.campus.rollrun.run;

import static org.junit.Assert.*;
import com.campus.rollrun.net.CampusApi;
import com.campus.rollrun.net.Signature;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.*;
import java.util.concurrent.TimeUnit;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.Test;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * V74: server point groups are authoritative — array order is the run order, no local
 * permutation. Each fetch is one group; the caller selects a group and runs it verbatim.
 */
public class RunPointRepositoryTest {
    @Test public void randomRunPullsServerPointsAndPreservesTheirMetadata() throws Exception {
        MockWebServer server = new MockWebServer();
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":{\"sportStartTime\":123,\"pointsResModels\":["
                + point(91, 30.10, 104.10, 30.1001, 104.1001, 4, "必经点") + ","
                + point(92, 30.11, 104.11, 30.1101, 104.1101, 7, "普通点") + "]}}"));
        server.start();
        try {
            CampusApi api = api(server);
            RunPointPlan plan = new RunPointRepository(api, "salt").fetch(
                    RunMode.CREDIT_RANDOM, new GeoPoint(30.0, 104.0), config(2400, 0, 0), 7, "request-uuid");

            assertEquals(2, plan.route().size());
            assertEquals(new GeoPoint(30.1001, 104.1001), plan.route().get(0));
            assertEquals(new GeoPoint(30.1101, 104.1101), plan.route().get(1));
            assertEquals(2, plan.points().size());
            assertEquals(91, plan.points().get(0).id());
            assertEquals(0, plan.points().get(0).position());
            assertEquals("必经点", plan.points().get(0).pointName());
            assertEquals(1, plan.points().get(0).isFixed());
            assertFalse(plan.points().get(0).isPass());

            RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
            assertNotNull(request);
            assertEquals("POST", request.getMethod());
            assertEquals("/api/v560/get/1/distance/2400", request.getPath());
            JsonObject body = JsonParser.parseString(request.getBody().readUtf8()).getAsJsonObject();
            assertEquals(7, body.size());
            assertEquals(104.0, body.get("longitude").getAsDouble(), 0);
            assertEquals(30.0, body.get("latitude").getAsDouble(), 0);
            assertEquals(7, body.get("selectedUnid").getAsInt());
            assertEquals("request-uuid", body.get("uuid").getAsString());
            assertEquals("", body.get("runec").getAsString());
            assertEquals(71, body.get("runAreaId").getAsInt());
            assertEquals(Signature.md5Lower("http://run.gxapp.iydsj.com/api/v560/get/1/distance/2400salt"),
                    body.get("sign").getAsString());
        } finally {
            server.shutdown();
        }
    }

    @Test public void destinationRunUsesDedicatedEndpointAndOnlyFirstServerPoint() throws Exception {
        MockWebServer server = new MockWebServer();
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":{\"pointsResModels\":["
                + point(101, 30.20, 104.20, 30.2001, 104.2001, 8, "终点A") + ","
                + point(102, 30.21, 104.21, 30.2101, 104.2101, 9, "终点B") + "]}}"));
        server.start();
        try {
            RunPointPlan plan = new RunPointRepository(api(server), "salt").fetch(
                    RunMode.CREDIT_DESTINATION, new GeoPoint(30.0, 104.0), config(2400, 0, 0), 7, "request-uuid");
            assertEquals(1, plan.points().size());
            assertEquals(101, plan.points().get(0).id());
            assertEquals(0, plan.points().get(0).position());
            assertEquals(2, plan.route().size());
            assertEquals(new GeoPoint(30.2001, 104.2001), plan.route().get(1));

            RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
            assertNotNull(request);
            assertEquals("POST", request.getMethod());
            assertEquals("/api/v560/get/destinationRun/points", request.getPath());
            JsonObject body = JsonParser.parseString(request.getBody().readUtf8()).getAsJsonObject();
            assertEquals(7, body.size());
            assertEquals(Signature.md5Lower("http://run.gxapp.iydsj.com/api/v560/get/destinationRun/pointssalt"),
                    body.get("sign").getAsString());
        } finally {
            server.shutdown();
        }
    }

    /**
     * V77: CREDIT_SEQUENCE now applies the original factory route algorithm. With a fine
     * latitude ramp every permutation totals &lt; lower (0.8·minDistance = 160m), so the
     * too-short bucket wins and the deterministic pick is the ascending LAST entry —
     * the longest of the too-short permutations ([B,A,C], 3 segments). Verified against
     * reference/sequence_route.py with the same geometry.
     */
    @Test public void sequenceRunAppliesFactoryRouteAlgorithmTooShortKeepsLongest() throws Exception {
        MockWebServer server = new MockWebServer();
        // Wire order C, A, B with a fine lat ramp (d1≈11.1m, d2≈22.2m; every total < 160m).
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":{\"pointsResModels\":["
                + point(3, 30.0002, 104.0, 30.0002, 104.0, 8, "C") + ","
                + point(1, 30.0000, 104.0, 30.0000, 104.0, 9, "A") + ","
                + point(2, 30.0001, 104.0, 30.0001, 104.0, 10, "B") + "]}}"));
        server.start();
        try {
            RunPointRepository repo = new RunPointRepository(api(server), "salt", null, new Random(7));
            RunPointPlan plan = repo.fetch(
                    RunMode.CREDIT_SEQUENCE, new GeoPoint(29.99, 104.0), config(200, 0, 0), 7, "request-uuid");
            // too-short bucket: ascending last = the longest too-short permutation = B → A → C.
            assertEquals(Arrays.asList(2, 1, 3),
                    Arrays.asList(plan.points().get(0).id(), plan.points().get(1).id(), plan.points().get(2).id()));
            // position written back 0..n-1 (original client semantics).
            assertEquals(0, plan.points().get(0).position());
            assertEquals(1, plan.points().get(1).position());
            assertEquals(2, plan.points().get(2).position());
            // The plan route follows the chosen permutation order.
            assertEquals(new GeoPoint(30.0001, 104.0), plan.route().get(0));
            assertEquals(new GeoPoint(30.0000, 104.0), plan.route().get(1));
            assertEquals(new GeoPoint(30.0002, 104.0), plan.route().get(2));
        } finally {
            server.shutdown();
        }
    }

    /** V77: CREDIT_RANDOM stays verbatim — no permutation, wire order preserved. */
    @Test public void randomRunIsNotPermuted() throws Exception {
        MockWebServer server = new MockWebServer();
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":{\"pointsResModels\":["
                + point(3, 30.002, 104.0, 30.002, 104.0, 8, "C") + ","
                + point(1, 30.000, 104.0, 30.000, 104.0, 9, "A") + ","
                + point(2, 30.001, 104.0, 30.001, 104.0, 10, "B") + "]}}"));
        server.start();
        try {
            RunPointPlan plan = new RunPointRepository(api(server), "salt").fetch(
                    RunMode.CREDIT_RANDOM, new GeoPoint(29.99, 104.0), config(200, 0, 0), 7, "request-uuid");
            assertEquals(Arrays.asList(3, 1, 2),
                    Arrays.asList(plan.points().get(0).id(), plan.points().get(1).id(), plan.points().get(2).id()));
            assertEquals(0, plan.points().get(0).position());
            assertEquals(1, plan.points().get(1).position());
            assertEquals(2, plan.points().get(2).position());
        } finally {
            server.shutdown();
        }
    }

    /** V74 req 2: fetch up to 3 distinct candidate groups inside the rate window. */
    @Test public void fetchesUpToThreeDistinctCandidateGroupsWithinRateLimit() throws Exception {
        MockWebServer server = new MockWebServer();
        server.enqueue(new MockResponse().setBody(groupBody("四田径场2", "四田径场3", "四田径场1", "四田径场4", "琴湖食府前")));
        server.enqueue(new MockResponse().setBody(groupBody("图书馆", "一号教学楼", "二号教学楼", "食堂", "体育馆")));
        // 3rd attempt returns a duplicate so the loop terminates without a MockWebServer timeout.
        server.enqueue(new MockResponse().setBody(groupBody("四田径场2", "四田径场3", "四田径场1", "四田径场4", "琴湖食府前")));
        server.start();
        try {
            RunPointRateLimiter limiter = new RunPointRateLimiter();
            RunPointRepository repo = new RunPointRepository(api(server), "salt", limiter);
            List<RunPointPlan> groups = repo.fetchGroups(
                    RunMode.CREDIT_RANDOM, new GeoPoint(30.0, 104.0), config(2000, 0, 0), 7, "round-uuid");

            assertEquals(2, groups.size());
            assertEquals("四田径场2", groups.get(0).points().get(0).pointName());
            assertEquals("图书馆", groups.get(1).points().get(0).pointName());
            // 3 attempts (2 distinct + 1 collapsed duplicate) each reserve a slot: window used 3.
            assertEquals(3, limiter.countInWindow(System.currentTimeMillis()));

            RecordedRequest first = server.takeRequest(1, TimeUnit.SECONDS);
            RecordedRequest second = server.takeRequest(1, TimeUnit.SECONDS);
            assertEquals("round-uuid", bodyOf(first).get("uuid").getAsString());
            assertEquals("round-uuid", bodyOf(second).get("uuid").getAsString());
        } finally {
            server.shutdown();
        }
    }

    /** V74 req 2: duplicate groups are collapsed; a repeated identical group is not a choice. */
    @Test public void duplicateGroupsAreCollapsed() throws Exception {
        MockWebServer server = new MockWebServer();
        String same = groupBody("A", "B", "C", "D", "E");
        server.enqueue(new MockResponse().setBody(same));
        server.enqueue(new MockResponse().setBody(same));
        server.enqueue(new MockResponse().setBody(groupBody("A", "B", "C", "D", "E"))); // same 5 names
        server.start();
        try {
            RunPointRateLimiter limiter = new RunPointRateLimiter();
            List<RunPointPlan> groups = new RunPointRepository(api(server), "salt", limiter)
                    .fetchGroups(RunMode.CREDIT_RANDOM, new GeoPoint(30.0, 104.0), config(2000, 0, 0), 7, "u", 3);
            assertEquals(1, groups.size());
        } finally {
            server.shutdown();
        }
    }

    /** V74 req 3: the selected group's order is the run order (selection is index-based, verbatim). */
    @Test public void selectedGroupRunsInGroupOrder() throws Exception {
        MockWebServer server = new MockWebServer();
        server.enqueue(new MockResponse().setBody(groupBody("P1", "P2", "P3", "P4", "P5")));
        server.enqueue(new MockResponse().setBody(groupBody("Q1", "Q2", "Q3", "Q4", "Q5")));
        server.enqueue(new MockResponse().setBody(groupBody("P1", "P2", "P3", "P4", "P5"))); // dup -> terminates loop, collapsed
        server.start();
        try {
            List<RunPointPlan> groups = new RunPointRepository(api(server), "salt")
                    .fetchGroups(RunMode.CREDIT_RANDOM, new GeoPoint(30.0, 104.0), config(2000, 0, 0), 7, "u");
            assertEquals(2, groups.size());

            RunPointPlan chosen = RunPointRepository.selectGroup(groups, 1);
            List<String> order = new ArrayList<>();
            for (RunPoint p : chosen.points()) order.add(p.pointName());
            assertEquals(Arrays.asList("Q1", "Q2", "Q3", "Q4", "Q5"), order);

            RunPointPlan first = RunPointRepository.selectGroup(groups, 0);
            List<String> firstOrder = new ArrayList<>();
            for (RunPoint p : first.points()) firstOrder.add(p.pointName());
            assertEquals(Arrays.asList("P1", "P2", "P3", "P4", "P5"), firstOrder);
        } finally {
            server.shutdown();
        }
    }

    /** V74 req 3: selecting an out-of-range index is rejected (no silent fallback/reorder). */
    @Test public void selectionRejectsOutOfRangeIndex() throws Exception {
        MockWebServer server = new MockWebServer();
        String same = groupBody("A", "B", "C", "D", "E");
        server.enqueue(new MockResponse().setBody(same));
        server.enqueue(new MockResponse().setBody(same));
        server.enqueue(new MockResponse().setBody(same)); // 1 distinct group, loop terminates
        server.start();
        try {
            List<RunPointPlan> groups = new RunPointRepository(api(server), "salt")
                    .fetchGroups(RunMode.CREDIT_RANDOM, new GeoPoint(30.0, 104.0), config(2000, 0, 0), 7, "u");
            try {
                RunPointRepository.selectGroup(groups, 3);
                fail("expected IllegalArgumentException for out-of-range index");
            } catch (IllegalArgumentException expected) { /* ok */ }
            try {
                RunPointRepository.selectGroup(Collections.emptyList(), 0);
                fail("expected IllegalArgumentException for empty groups");
            } catch (IllegalArgumentException expected) { /* ok */ }
        } finally {
            server.shutdown();
        }
    }

    /** V74 req 2: fetchGroups never exceeds MAX_GROUPS_PER_ROUND even when asked for more. */
    @Test public void fetchGroupsClampsToMaxRoundSize() throws Exception {
        assertEquals(3, RunPointRepository.MAX_GROUPS_PER_ROUND);
        MockWebServer server = new MockWebServer();
        for (int i = 0; i < 5; i++) {
            server.enqueue(new MockResponse().setBody(groupBody("G" + i + "a", "G" + i + "b", "G" + i + "c", "G" + i + "d", "G" + i + "e")));
        }
        server.start();
        try {
            RunPointRateLimiter limiter = new RunPointRateLimiter();
            List<RunPointPlan> groups = new RunPointRepository(api(server), "salt", limiter)
                    .fetchGroups(RunMode.CREDIT_RANDOM, new GeoPoint(30.0, 104.0), config(2000, 0, 0), 7, "u", 10);
            assertTrue("asked 10, must clamp to 3, got " + groups.size(), groups.size() <= 3);
            assertTrue("rate window cannot cover more than 3, got " + limiter.countInWindow(System.currentTimeMillis()),
                    limiter.countInWindow(System.currentTimeMillis()) <= 3);
        } finally {
            server.shutdown();
        }
    }

    private static JsonObject bodyOf(RecordedRequest request) throws Exception {
        assertNotNull(request);
        return JsonParser.parseString(request.getBody().readUtf8()).getAsJsonObject();
    }

    private static CampusApi api(MockWebServer server) {
        return new Retrofit.Builder().baseUrl(server.url("/"))
                .addConverterFactory(GsonConverterFactory.create()).build().create(CampusApi.class);
    }

    private static RunModeConfig config(int minDistance, int dayGoal, int sequenceStrength) {
        Map<String,Object> policy = new LinkedHashMap<>();
        Map<String,Object> rules = new LinkedHashMap<>();
        rules.put("minDistance", minDistance);
        rules.put("dayGoal", dayGoal);
        rules.put("sequenceStrength", sequenceStrength);
        policy.put("runRuleModel", rules);
        policy.put("runAreaModels", Collections.singletonList(Collections.singletonMap("id", 71)));
        return RunModeConfig.fromServer(RunMode.CREDIT_RANDOM, policy);
    }

    private static String point(int id, double lat, double lon, double glat, double glon,
                                int position, String name) {
        return "{\"id\":" + id + ",\"lat\":" + lat + ",\"lon\":" + lon
                + ",\"glat\":" + glat + ",\"glon\":" + glon
                + ",\"isFixed\":1,\"position\":" + position
                + ",\"isPass\":false,\"pointName\":\"" + name + "\",\"state\":0,\"flag\":0}";
    }

    /** Five points with a fixed latitude ramp so groups are distinguishable. */
    private static String groupBody(String... names) {
        StringBuilder sb = new StringBuilder("{\"error\":10000,\"data\":{\"sportStartTime\":1,\"pointsResModels\":[");
        for (int i = 0; i < names.length; i++) {
            if (i > 0) sb.append(',');
            double lat = 30.0 + i * 0.001;
            sb.append(point(1000 + i, lat, 104.0, lat, 104.0, i, names[i]));
        }
        sb.append("]}}");
        return sb.toString();
    }
}
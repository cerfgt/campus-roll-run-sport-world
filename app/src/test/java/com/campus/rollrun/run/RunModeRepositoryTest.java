package com.campus.rollrun.run;

import static org.junit.Assert.*;
import com.campus.rollrun.net.CampusApi;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.concurrent.TimeUnit;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.Test;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public class RunModeRepositoryTest {
    @Test public void pullsOpenSwitchAndAllPoliciesThenSelectsServerCreditPolicy() throws Exception {
        MockWebServer server = new MockWebServer();
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":{\"freedomRunCalculate\":true}}"));
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":{\"policy\":1,\"runRuleModel\":{\"minDistance\":2500,\"minRunTime\":600,\"speedBottom\":2.0,\"speedTop\":8.0},\"runAreaModels\":[{\"id\":71,\"valid\":true,\"select\":true,\"name\":\"A\",\"fenceIds\":[1]}],\"geoFence\":{\"id\":9}}}"));
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":{\"policy\":0,\"runRuleModel\":{\"minDistance\":3000}}}"));
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":{\"policy\":0,\"runRuleModel\":{\"minSteps\":900,\"minRunTime\":600,\"maxRunTime\":1200}}}"));
        server.start();
        CampusApi api = new Retrofit.Builder().baseUrl(server.url("/")).addConverterFactory(GsonConverterFactory.create()).build().create(CampusApi.class);

        RunModeCatalog catalog = new RunModeRepository(api).refresh(7);
        assertEquals(4, catalog.available().size());
        assertSame(RunMode.CREDIT_SEQUENCE, catalog.selected().mode());
        assertEquals(2500, catalog.selected().minDistance());
        assertEquals(600, catalog.selected().minRunTime());
        assertEquals(71, catalog.selected().runAreaId());
        assertEquals(900, catalog.find(RunMode.INDOOR).minSteps());
        assertTrue(catalog.isServerBacked());
        assertTrue(catalog.warnings().isEmpty());

        RecordedRequest open = server.takeRequest(1, TimeUnit.SECONDS);
        assertEquals("/api/v14/home/openRunModes", open.getPath());
        for (int i = 0; i < 3; i++) {
            RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
            JsonObject body = JsonParser.parseString(request.getBody().readUtf8()).getAsJsonObject();
            assertEquals(5, body.size());
            assertEquals(i == 0 ? 1 : i == 1 ? 4 : 5, body.get("runMode").getAsInt());
            assertEquals(0, body.get("ruleUpdateTime").getAsInt());
            assertEquals(0, body.get("geoFenceUpdateTime").getAsInt());
            assertEquals(7, body.get("selectUnid").getAsInt());
            assertEquals(0, body.get("operateType").getAsInt());
            assertEquals(i == 2 ? "/api/v59/indoorRunModePolicy" : "/api/v70103/runModePolicy", request.getPath());
        }
        RunModeCatalog restored = RunModeCatalog.fromJson(catalog.toJson());
        assertSame(RunMode.CREDIT_SEQUENCE, restored.selected().mode());
        assertEquals(2500, restored.find(RunMode.CREDIT_SEQUENCE).minDistance());
        assertEquals("{\"id\":9}", restored.find(RunMode.CREDIT_SEQUENCE).geoFenceJson());
        server.shutdown();
    }

    @Test public void closedFreeModeIsHiddenAndFailedPoliciesUseStaticRules() throws Exception {
        MockWebServer server = new MockWebServer();
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":{\"freedomRunCalculate\":false}}"));
        server.enqueue(new MockResponse().setResponseCode(500));
        server.enqueue(new MockResponse().setBody("{\"error\":10000,\"data\":{\"policy\":0}}"));
        server.enqueue(new MockResponse().setBody("{\"error\":10001,\"message\":\"unavailable\"}"));
        server.start();
        CampusApi api = new Retrofit.Builder().baseUrl(server.url("/"))
                .addConverterFactory(GsonConverterFactory.create()).build().create(CampusApi.class);
        RunModeCatalog catalog = new RunModeRepository(api).refresh(7);
        assertEquals(3, catalog.available().size());
        assertSame(RunMode.CREDIT_RANDOM, catalog.selected().mode());
        assertEquals(RunModeConfig.Source.APK_FALLBACK, catalog.selected().source());
        assertEquals(2000, catalog.selected().minDistance());
        assertEquals(RunModeConfig.Source.APK_FALLBACK, catalog.find(RunMode.INDOOR).source());
        assertThrows(IllegalArgumentException.class, () -> catalog.find(RunMode.FREE));
        assertEquals(2, catalog.warnings().size());
        assertFalse(catalog.isServerBacked());
        assertEquals(4, server.getRequestCount());
        server.shutdown();
    }

    @Test public void openSwitchFailureFallsBackToEveryStaticForm() throws Exception {
        MockWebServer server = new MockWebServer();
        server.enqueue(new MockResponse().setResponseCode(500));
        server.start();
        CampusApi api = new Retrofit.Builder().baseUrl(server.url("/"))
                .addConverterFactory(GsonConverterFactory.create()).build().create(CampusApi.class);
        RunModeCatalog catalog = new RunModeRepository(api).refresh(0);
        assertEquals(6, catalog.available().size());
        assertSame(RunMode.CREDIT_RANDOM, catalog.selected().mode());
        assertFalse(catalog.isServerBacked());
        assertEquals(1, catalog.warnings().size());
        assertEquals(1, server.getRequestCount());
        server.shutdown();
    }
}

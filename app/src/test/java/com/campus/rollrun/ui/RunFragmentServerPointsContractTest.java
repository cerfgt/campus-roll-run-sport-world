package com.campus.rollrun.ui;

import static org.junit.Assert.assertTrue;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Test;

/** Android wiring contract; endpoint and payload behavior are covered by run package tests. */
public final class RunFragmentServerPointsContractTest {
    private static String source() throws Exception {
        return new String(Files.readAllBytes(Path.of(
                "src/main/java/com/campus/rollrun/ui/RunFragment.java")), StandardCharsets.UTF_8);
    }

    /**
     * V74: credit-run points come from the app's own NetClient + real key5 salt + the process
     * 5min/<=3 limiter; the run fetches candidate groups, and generation uses the SELECTED
     * group's route/points verbatim (server order).
     */
    @Test public void creditGenerationFetchesGroupsAndUsesTheSelectedGroup() throws Exception {
        String source = source();
        assertTrue(source.contains("new RunPointRepository(NetClient.get(appContext).common(),"));
        assertTrue(source.contains("SaltProvider.key5(), POINT_RATE_LIMITER)"));
        // V75b: single-group fetch — the factory requests one group per run.
        assertTrue(source.contains(".fetchGroups(config.mode(), start, config, session.unid(), uuid, 1)"));
        // A selection round shares one record uuid.
        assertTrue(source.contains("String uuid = SessionStore.newNonce();"));
        // The chosen group is applied and generated in its server order.
        assertTrue(source.contains("applySelectedGroup(config, groups.get(index), seconds, distance)"));
        assertTrue(source.contains("generateAndSave(config, plan.route(), plan.points(), seconds, distance)"));
        assertTrue(source.contains("selectedConfig.mode().isCredit()") || source.contains("config.mode().isCredit()"));
    }

    /** V75b: single-group fetch — a single returned group is applied with no dialog. */
    @Test public void singleGroupIsAppliedWithoutDialog() throws Exception {
        String source = source();
        // The picker dialog stays compiled but the single-group fast path applies it directly.
        assertTrue(source.contains("if (groups.size() == 1)"));
        assertTrue(source.contains("applySelectedGroup(config, groups.get(0), seconds, distance)"));
        // The fetch is capped at one group per round (factory behavior).
        assertTrue(source.contains("uuid, 1)"));
    }

    /** V96: speedTop/speedBottom are pace(min/km) bounds, converted to the m/s generation window. */
    @Test public void speedWindowDerivesFromPaceBoundsNotInverted() throws Exception {
        String source = source();
        assertTrue(source.contains("double minSpeed = config.minSpeedMps();"));
        assertTrue(source.contains("double maxSpeed = config.maxSpeedMps();"));
        assertTrue(!source.contains("Math.max(2.11, config.speedTop())"));
        assertTrue(!source.contains("Math.min(10.01, config.speedBottom())"));
    }

    /** No local permutation remains in the credit-run point pipeline. */
    @Test public void noLocalPermutationInRunFragment() throws Exception {
        String source = source();
        assertTrue(!source.contains("orderSequence"));
        assertTrue(!source.contains("permute"));
    }

    @Test public void catalogRefreshInvalidatesAnInFlightPointRequest() throws Exception {
        String source = source();
        assertTrue(source.contains("boolean catalogChanged = selectedConfig != null && !Objects.equals(loadedCatalogJson, json);"));
        assertTrue(source.contains("if (catalogChanged) { pointRequestGeneration++; loadingPoints = false; current = null; payload = null; }"));
    }
}
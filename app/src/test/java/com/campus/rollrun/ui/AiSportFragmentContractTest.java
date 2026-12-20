package com.campus.rollrun.ui;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.Test;

/**
 * Source-wiring contract for the Android Fragment; numerical behavior lives in plan/payload tests.
 * V38-D4/D5：默认目标与跳过等待都必须走服务端指标（不再使用本地 defaultTarget / 进度累积）。
 */
public final class AiSportFragmentContractTest {
    private static String source() throws Exception {
        return new String(Files.readAllBytes(Path.of(
                "src/main/java/com/campus/rollrun/ui/JumpRopeFragment.java")), StandardCharsets.UTF_8);
    }

    @Test public void tickerAndFormShareTheSameServerDrivenPlan() throws Exception {
        String source = source();
        assertTrue(source.contains("import com.campus.rollrun.jumprope.AiTargetProfile;"));
        assertTrue(source.contains("private AiSportSessionPlan sessionPlan;"));
        assertTrue(source.contains("private AiTargetProfile targetProfile;"));
        assertTrue(source.contains(
                "sessionPlan = AiSportSessionPlan.fromServer(sport, mode, targetProfile, requestedTarget, startedAt);"));
        assertTrue(source.contains("curve = sessionPlan.curve;"));
        assertTrue(source.contains("sessionPlan.shouldAutoFinish(mode, elapsed)"));
        // V78：D4 默认走每日达标数（score/info 链路）；来源标记来自 profile 本身（兜底可追溯）。
        assertTrue(source.contains("AiTargetProfile profile = uploader.loadDailyTargetProfile(sportId, null);"));
        assertTrue(source.contains("targetSource = profile.source;"));
    }

    @Test public void skipGeneratesCompleteFormFromServerTarget() throws Exception {
        String source = source();
        assertTrue(source.contains(
                "payload = JumpRopePayload.forServerTarget(sport, mode, targetProfile, startedAt);"));
        assertTrue(source.contains("跳过失败 · 服务端指标未就绪，禁止本地合成"));
        assertTrue(source.contains("按服务端指标生成完整表单（目标值反推）"));
        assertFalse("D5 不得再按当前进度累积生成表单",
                source.contains("按当前进度生成表单"));
    }

    @Test public void noLocalDefaultTargetInUiWiring() throws Exception {
        String source = source();
        assertFalse("D4 禁止 UI 使用本地 hardcoded 默认目标",
                source.contains("AiSportSessionPlan.defaultTarget(sport)"));
    }

    @Test public void targetEditorAndFinishButtonsHaveDistinctWiring() throws Exception {
        String source = source();
        assertTrue(source.contains("binding.modeSelector.setOnItemSelectedListener"));
        assertTrue(source.contains("binding.targetCount.setVisibility"));
        assertTrue(source.contains("AiSportSessionPlan.parseTarget"));
        assertTrue(source.contains("binding.targetCount.setEnabled(idle)"));
        assertTrue(source.contains("binding.end.setOnClickListener(v -> finishSession(false));"));
        assertTrue(source.contains("binding.skip.setOnClickListener(v -> finishSession(true));"));
        assertTrue(source.contains("if (uploadAfterSave) uploadLatest();"));
    }
}

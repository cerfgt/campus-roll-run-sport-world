package com.campus.rollrun.run;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Immutable available-form directory; selected is the automatic default, not a user lock. */
public final class RunModeCatalog {
    private static final Gson GSON = new Gson();
    private final List<RunModeConfig> available;
    private final RunModeConfig selected;
    private final List<String> warnings;
    private final boolean serverBacked;

    private RunModeCatalog(List<RunModeConfig> available, RunModeConfig selected,
                           List<String> warnings, boolean serverBacked) {
        if (available == null || available.isEmpty() || selected == null || !available.contains(selected)) {
            throw new IllegalArgumentException("Run mode directory requires an available selection");
        }
        this.available = Collections.unmodifiableList(new ArrayList<>(available));
        this.selected = selected;
        this.warnings = Collections.unmodifiableList(new ArrayList<>(warnings));
        this.serverBacked = serverBacked;
    }

    public static RunModeCatalog of(List<RunModeConfig> configs, RunMode selected, List<String> warnings) {
        RunModeConfig selection = null;
        for (RunModeConfig config : configs) if (config.mode() == selected) { selection = config; break; }
        if (selection == null) throw new IllegalArgumentException("Selected form is unavailable");
        return new RunModeCatalog(configs, selection, warnings, warnings.isEmpty());
    }

    public static RunModeCatalog apkFallback() {
        List<RunModeConfig> configs = new ArrayList<>();
        for (RunMode mode : RunMode.values()) configs.add(RunModeConfig.fallback(mode));
        return new RunModeCatalog(configs, configs.get(0),
                Collections.singletonList("服务器目录不可用，使用 APK 静态形式"), false);
    }

    public List<RunModeConfig> available() { return available; }
    public RunModeConfig selected() { return selected; }
    public List<String> warnings() { return warnings; }
    public boolean isServerBacked() { return serverBacked; }

    public RunModeConfig find(RunMode mode) {
        for (RunModeConfig config : available) if (config.mode() == mode) return config;
        throw new IllegalArgumentException("Form is not available: " + mode.displayName());
    }

    public String toJson() {
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("selected", selected.mode().name());
        root.put("warnings", warnings);
        root.put("serverBacked", serverBacked);
        List<Map<String, Object>> configs = new ArrayList<>();
        for (RunModeConfig config : available) configs.add(config.toMap());
        root.put("available", configs);
        return GSON.toJson(root);
    }

    public static RunModeCatalog fromJson(String json) {
        try {
            Map<String, Object> root = GSON.fromJson(json, com.google.gson.reflect.TypeToken.getParameterized(Map.class, String.class, Object.class).getType());
            List<Map<String, Object>> entries = (List<Map<String, Object>>) root.get("available");
            List<RunModeConfig> configs = new ArrayList<>();
            for (Map<String, Object> entry : entries) {
                configs.add(RunModeConfig.restore(String.valueOf(entry.get("mode")),
                        String.valueOf(entry.get("source")), (Map<String, Object>) entry.get("policy")));
            }
            RunMode selectedMode = RunMode.valueOf(String.valueOf(root.get("selected")));
            List<String> warnings = new ArrayList<>();
            Object savedWarnings = root.get("warnings");
            if (savedWarnings instanceof List) for (Object warning : (List<?>) savedWarnings) warnings.add(String.valueOf(warning));
            RunModeCatalog result = of(configs, selectedMode, warnings);
            boolean savedServerFlag = Boolean.TRUE.equals(root.get("serverBacked"));
            return new RunModeCatalog(configs, result.selected, warnings,
                    savedServerFlag && warnings.isEmpty());
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid cached run mode directory", e);
        }
    }
}

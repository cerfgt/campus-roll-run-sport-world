package com.campus.rollrun.run;

import com.campus.rollrun.net.ApiException;
import com.campus.rollrun.net.BasicBean;
import com.campus.rollrun.net.CampusApi;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import retrofit2.Response;

/** Blocking server directory loader. Policy failures degrade independently to static rules. */
public final class RunModeRepository {
    private static final Gson GSON = new Gson();
    private final CampusApi api;
    public RunModeRepository(CampusApi api) { this.api = api; }

    public RunModeCatalog refresh(int unid) throws IOException, ApiException {
        try {
            // V38-D1 实测修正：openRunModes 从 **body** 读取 unid（header 注入无效→10146；body={"unid":N}→10000）
            Map<String, Object> openBody = new LinkedHashMap<>();
            openBody.put("unid", unid);
            Object open = require(api.openRunModes(openBody).execute());
            return refreshWithOpenModes(unid, open);
        } catch (Exception e) {
            return RunModeCatalog.apkFallback();
        }
    }

    public RunModeCatalog refreshWithOpenModes(int unid, Object openData) {
        boolean freeEnabled = openData instanceof Map
                && Boolean.TRUE.equals(((Map<?, ?>) openData).get("freedomRunCalculate"));
        List<String> warnings = new ArrayList<>();
        List<RunModeConfig> configs = new ArrayList<>();
        configs.add(loadPolicy(1, unid, warnings));
        RunModeConfig free = loadPolicy(4, unid, warnings);
        if (freeEnabled) configs.add(free);
        configs.add(loadPolicy(5, unid, warnings));
        configs.add(RunModeConfig.fallback(RunMode.OUTDOOR));
        return RunModeCatalog.of(configs, configs.get(0).mode(), warnings);
    }

    private RunModeConfig loadPolicy(int runMode, int unid, List<String> warnings) {
        try {
            Map<String, Object> request = new LinkedHashMap<>();
            request.put("runMode", runMode);
            request.put("ruleUpdateTime", 0);
            request.put("geoFenceUpdateTime", 0);
            request.put("selectUnid", unid);
            request.put("operateType", 0);
            Response<BasicBean<Object>> response = runMode == 5
                    ? api.indoorRunModePolicy(request).execute() : api.runModePolicy(request).execute();
            Map<String, Object> data = asMap(require(response));
            int policy = RunModeConfig.intValue(data.get("policy"), 0);
            RunMode mode = runMode == 1 ? RunMode.of(1, policy) : RunMode.of(runMode, 0);
            return RunModeConfig.fromServer(mode, data);
        } catch (Exception e) {
            RunMode fallback = runMode == 1 ? RunMode.CREDIT_RANDOM : RunMode.of(runMode, 0);
            com.campus.rollrun.net.Gt4Diag.exception("runMode.loadPolicy", e);
            warnings.add(fallback.displayName() + "规则拉取失败，使用 APK 默认值");
            return RunModeConfig.fallback(fallback);
        }
    }

    private static Object require(Response<BasicBean<Object>> response) throws ApiException {
        BasicBean<Object> bean = response.body();
        if (!response.isSuccessful() || bean == null) throw new ApiException(response.code(), -1, "HTTP " + response.code());
        if (!bean.isSuccess() || bean.data == null) throw new ApiException(response.code(), bean.error, bean.describe());
        return bean.data;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object data) throws ApiException {
        if (!(data instanceof Map)) throw new ApiException(200, -1, "runModePolicy data is not an object");
        return (Map<String, Object>) data;
    }
}

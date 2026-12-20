package com.campus.rollrun.jumprope;

import android.content.Context;

import com.campus.rollrun.net.BasicBean;
import com.campus.rollrun.net.CampusApi;
import com.campus.rollrun.net.NetClient;
import com.google.gson.Gson;

import java.io.File;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import retrofit2.Response;

/** Sends exactly the original record contract through the shared auth/header/crypto stack. */
public final class JumpRopeUploader implements JumpRopeRepository.Uploader {
    private final CampusApi api;
    private final OkHttpClient objectClient;

    public JumpRopeUploader(Context context) {
        this(NetClient.get(context).common(), new OkHttpClient.Builder()
                .followRedirects(false).retryOnConnectionFailure(false).build());
    }
    JumpRopeUploader(CampusApi api, OkHttpClient objectClient) {
        this.api = api;
        this.objectClient = objectClient;
    }

    /** Server catalog is authoritative; callers retain AiSportCatalog.all() as offline fallback. */
    public List<AiSport> listSports() throws Exception {
        Response<BasicBean<com.campus.rollrun.net.AiSportListData>> response = api.aiSportList().execute();
        if (!response.isSuccessful() || response.body() == null || !response.body().isSuccess()
                || response.body().data == null || response.body().data.list == null) {
            throw new IOException("AI catalog failed: http=" + response.code());
        }
        Map<Integer, AiSport> unique = new LinkedHashMap<>();
        for (com.campus.rollrun.net.AiSportItem item : response.body().data.list) {
            if (item != null && item.id > 0 && item.name != null && !item.name.isEmpty()) {
                unique.put(item.id, AiSportCatalog.forRecord(item.id, item.name));
            }
        }
        if (unique.isEmpty()) throw new IOException("AI catalog is empty");
        return new ArrayList<>(unique.values());
    }

    /**
     * V78 主链路：D4 目标 = <b>每日达标数</b>（GET api/v1/ai/sport/score/info，原厂
     * CommonServer.java:197-199）。sport/ai/info 的 number/frequency 仅作 frequency 来源与兜底。
     *
     * <p>链路（与原厂语义一致）：
     * <ol>
     *   <li>{@code GET api/v1/sport/ai/info?id=} → frequency/name/type/model（必填，fail-closed）；</li>
     *   <li>{@code GET api/v592/sport/ai/aiTask} → 当前任务 taskId（缺失不阻断指标读取）；</li>
     *   <li>taskId &gt; 0 时 {@code GET api/v1/ai/sport/score/info?taskId&scoreDate=yyyy-MM-dd}
     *       → SportRecord.scoreList[] 取 sportId 匹配条目的 goalCount（每日达标数）。</li>
     * </ol>
     *
     * <p>第 3 步任何失败（无任务、请求失败、响应缺条目、model 漂移）都退回第 1 步的
     * number 兜底并标记 {@link AiTargetProfile#SOURCE_NUMBER_FALLBACK}（原厂若无则保留现状并标注）。
     *
     * @param scoreDate yyyy-MM-dd（原厂 AppExtendKt.OooOO0O/dateFormat1）；null = 当天（设备时区）
     */
    public AiTargetProfile loadDailyTargetProfile(int sportId, String scoreDate) throws Exception {
        Response<BasicBean<com.campus.rollrun.net.AiSportDetail>> detail =
                api.aiSportDetail(sportId).execute();
        if (!detail.isSuccessful() || detail.body() == null || !detail.body().isSuccess()
                || detail.body().data == null) {
            throw new IOException("AI sport detail failed: http=" + detail.code()
                    + (detail.body() == null ? "" : " " + detail.body().describe()));
        }
        com.campus.rollrun.net.AiSportDetail data = detail.body().data;
        if (data.frequency <= 0) {
            throw new IOException("AI sport detail missing frequency: " + data.frequency);
        }
        long taskId = 0L;
        try {
            Response<BasicBean<com.campus.rollrun.net.AiTaskStatus>> task = api.aiTaskStatus().execute();
            if (task.isSuccessful() && task.body() != null && task.body().isSuccess()
                    && task.body().data != null) {
                taskId = task.body().data.taskId();
            }
        } catch (Exception ignored) {
            // 任务缺失不阻断指标读取，但 taskId 保持 0（不编造）。
        }
        boolean onlyTime = data.model == 1 || AiSportCatalog.forRecord(sportId, data.name).onlyTime;
        String date = scoreDate != null ? scoreDate : todayScoreDate();
        if (taskId > 0) {
            AiTargetProfile daily = tryDailyGoal(sportId, taskId, date, data, onlyTime);
            if (daily != null) return daily;
        }
        // 兜底：score/info 链路不可用 → 保留现状（number），来源标注 server_number_fallback。
        if (!data.hasTargetMetrics()) {
            throw new IOException("AI sport detail missing target metrics: frequency="
                    + data.frequency + " number=" + data.number);
        }
        return AiTargetProfile.fromServer(sportId, taskId, data.number, data.frequency,
                data.name, data.type, onlyTime, new Gson().toJson(data),
                System.currentTimeMillis(), AiTargetProfile.SOURCE_NUMBER_FALLBACK);
    }

    /** score/info 单次尝试；任何失败返回 null（含日志语义的异常吞并——兜底路径已标注来源）。 */
    private AiTargetProfile tryDailyGoal(int sportId, long taskId, String scoreDate,
                                         com.campus.rollrun.net.AiSportDetail data, boolean onlyTime) {
        try {
            Response<BasicBean<com.campus.rollrun.net.AiScoreRecord>> record =
                    api.aiSportScoreInfo(taskId, scoreDate).execute();
            if (!record.isSuccessful() || record.body() == null || !record.body().isSuccess()
                    || record.body().data == null) {
                return null;
            }
            com.campus.rollrun.net.AiScoreRecord data2 = record.body().data;
            com.campus.rollrun.net.AiDailyScore score = data2.forSport(sportId);
            if (score == null || score.goalCount <= 0) return null;
            return AiTargetProfile.fromDailyGoal(sportId, taskId, score.goalCount, score.model,
                    data.frequency, data.name, data.type, onlyTime, data.number, scoreDate,
                    new Gson().toJson(data2), System.currentTimeMillis());
        } catch (Exception | LinkageError failure) {
            return null;
        }
    }

    /** 原厂 AppExtendKt.OooOO0O/dateFormat1：yyyy-MM-dd（SimpleDateFormat，设备时区）。 */
    static String todayScoreDate() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date());
    }

    /**
     * D4：抓取服务端目标指标。两个来源缺一不可判定：
     * <ul>
     *   <li>{@code GET api/v1/sport/ai/info?id=<sportId>} → number/frequency</li>
     *   <li>{@code GET api/v592/sport/ai/aiTask} → 当前任务 id（上传 taskId）</li>
     * </ul>
     * 任一失败或字段不完整即抛错；**不返回本地默认值**。
     *
     * @deprecated V78 起 D4 默认走 {@link #loadDailyTargetProfile(int, String)}（每日达标数）；
     *             本方法保留为 legacy 兜底路径的单测入口。
     */
    @Deprecated
    public AiTargetProfile loadTargetProfile(int sportId) throws Exception {
        Response<BasicBean<com.campus.rollrun.net.AiSportDetail>> detail =
                api.aiSportDetail(sportId).execute();
        if (!detail.isSuccessful() || detail.body() == null || !detail.body().isSuccess()
                || detail.body().data == null) {
            throw new IOException("AI sport detail failed: http=" + detail.code()
                    + (detail.body() == null ? "" : " " + detail.body().describe()));
        }
        com.campus.rollrun.net.AiSportDetail data = detail.body().data;
        if (!data.hasTargetMetrics()) {
            throw new IOException("AI sport detail missing target metrics: frequency="
                    + data.frequency + " number=" + data.number);
        }
        long taskId = 0L;
        try {
            Response<BasicBean<com.campus.rollrun.net.AiTaskStatus>> task = api.aiTaskStatus().execute();
            if (task.isSuccessful() && task.body() != null && task.body().isSuccess()
                    && task.body().data != null) {
                taskId = task.body().data.taskId();
            }
        } catch (Exception ignored) {
            // 任务缺失不阻断指标读取，但 taskId 保持 0（不编造）。
        }
        AiSport sport = AiSportCatalog.forRecord(sportId, data.name);
        // V64 F1：纯时长判定以服务端 model=1 为准（V62 实采 4 行与目录 onlyTime 完全一致），
        // 目录名匹配作兜底并集，任一信号判定纯时长即按秒→ms 换算（AiTargetProfile.fromServer）。
        boolean onlyTime = data.model == 1 || sport.onlyTime;
        return AiTargetProfile.fromServer(sportId, taskId, data.number, data.frequency,
                data.name, data.type, onlyTime, new Gson().toJson(data), System.currentTimeMillis());
    }

    /**
     * D4 补充：原包 aiConfig 真实契约 {id: taskId, effectTime: ...}，返回减免配置（非目标指标）。
     * 用于验收报告留档服务端原文并证明 aiConfig 不含次数/时长/频率/阈值。
     */
    public com.campus.rollrun.net.AiConfigData loadAiConfig(long taskId, String effectTime) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", taskId);
        body.put("effectTime", effectTime == null ? "" : effectTime);
        Response<BasicBean<com.campus.rollrun.net.AiConfigData>> response = api.aiConfig(body).execute();
        if (!response.isSuccessful() || response.body() == null || !response.body().isSuccess()
                || response.body().data == null) {
            throw new IOException("aiConfig failed: http=" + response.code()
                    + (response.body() == null ? "" : " " + response.body().describe()));
        }
        return response.body().data;
    }

    @Override public long upload(JumpRopePayload payload) throws Exception {
        Response<BasicBean<com.campus.rollrun.net.AiRecordId>> response =
                api.uploadAiRecord(payload.toBody()).execute();
        if (!response.isSuccessful() || response.body() == null || !response.body().isSuccess()
                || response.body().data == null || response.body().data.id <= 0) {
            throw new IOException("record upload failed: http=" + response.code()
                    + (response.body() == null ? "" : " " + response.body().describe()));
        }
        return response.body().data.id;
    }

    @Override public void attachVideo(long serverId, String localVideoPath) throws Exception {
        File file = new File(localVideoPath);
        if (!file.isFile() || file.length() == 0L) throw new IOException("video missing");
        String date = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(new Date());
        String objectKey = "ydsj/app/ai-video/" + date + "/" + UUID.randomUUID() + ".mp4";
        Map<String, Object> auth = new LinkedHashMap<>();
        auth.put("bucketName", "gxapp-vedio");
        auth.put("objectKey", objectKey);
        auth.put("method", "Put");
        auth.put("contentType", "video/mp4");
        Response<BasicBean<String>> signed = api.obsTemporaryUrl(auth).execute();
        if (!signed.isSuccessful() || signed.body() == null || !signed.body().isSuccess()) {
            throw new IOException("video authorization failed");
        }
        com.campus.rollrun.net.ObsTemporary temporary = signed.body().data == null ? null :
                new com.google.gson.Gson().fromJson(signed.body().data, com.campus.rollrun.net.ObsTemporary.class);
        if (temporary == null || temporary.signedUrl == null) throw new IOException("missing signed URL");
        Request.Builder put = new Request.Builder().url(temporary.signedUrl)
                .put(RequestBody.create(file, MediaType.get("video/mp4")));
        if (temporary.actualSignedRequestHeaders != null) {
            for (Map.Entry<String, String> header : temporary.actualSignedRequestHeaders.entrySet()) {
                put.header(header.getKey(), header.getValue());
            }
        }
        try (okhttp3.Response response = objectClient.newCall(put.build()).execute()) {
            if (!response.isSuccessful()) throw new IOException("video PUT http=" + response.code());
        }
        String url = "https://gxapp-vedio.iydsj.com/" + objectKey;
        Response<BasicBean<String>> linked = api.uploadAiMedia(JumpRopePayload.mediaLink(serverId, url)).execute();
        if (!linked.isSuccessful() || linked.body() == null || !linked.body().isSuccess()) {
            throw new IOException("media link failed");
        }
    }
}

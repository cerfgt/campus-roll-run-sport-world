package com.campus.rollrun.net;

import java.util.Map;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.POST;
import retrofit2.http.Path;
import retrofit2.http.Query;

/** 运动世界 Retrofit 接口（GLM 速查表 §4 / §5 直译）。 */
public interface CampusApi {

    // ---------- 登录 / 会话（§4） ----------
    @GET("api/v3/getserver/gmttime")
    Call<BasicBean<Long>> serverTime();

    @POST("api/v65/security/checkGeeUse")
    Call<BasicBean<Boolean>> checkGeeUse(@Body Map<String, Object> body);

    @POST("api/v70270/security/geevalidate")
    Call<BasicBean<String>> geeValidate(@Body Map<String, Object> body);

    @POST("api/v70100/login")
    Call<BasicBean<UserInfo>> login(@Header("Authorization") String basicAuth,
                                    @Body Map<String, Object> body);

    // ---------- 退出登录（V91：释放服务端账号会话，免 1 小时 10121 冷却） ----------
    /**
     * V91：原包 CommonServer.java:428 直译 —— {@code @POST("api/v6/user/logout")}。
     * 原厂方法 {@code getLogout(...)} **无 @Body**（与登录不同）：鉴权/签名/信封全部由
     * 拦截器链（Error→Header→Crypto）带出，因此这里也不可加 body。
     * 不用 {@code api/v61300/user/userLogout}（带 body，注销账号）与
     * {@code api/v20/signin/index/signout}（签到签退）。
     */
    @POST("api/v6/user/logout")
    Call<BasicBean<String>> logout();

    @POST("api/v75/users/check/code")
    Call<BasicBean<String>> sendCode(@Body Map<String, Object> body);

    // ---------- 设备绑定恢复（§7.2，discovery 域） ----------
    @POST("api/v30/binding")
    Call<BasicBean<UserInfo>> bindDevice(@Header("Authorization") String basicAuth,
                                         @Body Map<String, Object> body);

    @POST("api/v30/switch/apply")
    Call<BasicBean<UserInfo>> switchApply(@Header("Authorization") String basicAuth,
                                          @Body Map<String, Object> body);

    @POST("api/v30/switch/confirm")
    Call<BasicBean<UserInfo>> switchConfirm(@Header("Authorization") String basicAuth,
                                            @Body Map<String, Object> body);

    // ---------- 学校 / 首页 / 规则（§5.1-5.6） ----------
    @POST("api/v3/university/get/list")
    Call<BasicBean<Object>> schoolList();

    @POST("api/v77/home/page")
    Call<BasicBean<Object>> homePage();

    @POST("api/v14/home/openRunModes")
    Call<BasicBean<Object>> openRunModes(@Body Map<String, Object> body);

    @POST("api/v70103/runModePolicy")
    Call<BasicBean<Object>> runModePolicy(@Body Map<String, Object> body);

    @POST("api/v59/indoorRunModePolicy")
    Call<BasicBean<Object>> indoorRunModePolicy(@Body Map<String, Object> body);

    @POST("api/v1/getGeoFenceForRun")
    Call<BasicBean<Object>> geoFenceForRun(@Body Map<String, Object> body);

    @POST("api/v560/get/{key}/distance/{distance}")
    Call<BasicBean<Object>> creditRunPoints(@Path("key") int key,
                                            @Path("distance") int distance,
                                            @Body Map<String, Object> body);

    @POST("api/v560/get/destinationRun/points")
    Call<BasicBean<Object>> destinationRunPoints(@Body Map<String, Object> body);

    @GET("api/v630/announcement/list")
    Call<BasicBean<Object>> announcementList(@Query("isTop") int isTop);

    @GET("api/v630/announcement/detail")
    Call<BasicBean<Object>> announcementDetail(@Query("id") long id);

    // ---------- 跑步上传（§5.7 / §5.8） ----------
    @POST("api/v70260/runnings/save/record")
    Call<BasicBean<Object>> saveRunRecord(@Body Map<String, Object> body);

    @POST("api/v68/indoor/save/record")
    Call<BasicBean<Object>> saveIndoorRecord(@Body Map<String, Object> body);

    @POST("api/runnings/upload/originalSign")
    Call<BasicBean<String>> retryOriginalSign(@Body Map<String, Object> body);

    @POST("api/obs/temporary/url")
    Call<BasicBean<String>> obsTemporaryUrl(@Body Map<String, Object> body);

    @POST("api/v1/obs/error")
    Call<BasicBean<String>> obsError(@Body Map<String, Object> body);

    // ---------- AI 运动目录 / 成绩 / 视频 ----------
    @GET("api/v1/sport/ai/list")
    Call<BasicBean<AiSportListData>> aiSportList();

    @POST("api/v65/sport/ai/record/upload")
    Call<BasicBean<AiRecordId>> uploadAiRecord(@Body Map<String, Object> body);

    @POST("api/v1/sport/ai/record/uploadUrl")
    Call<BasicBean<String>> uploadAiMedia(@Body Map<String, Object> body);

    @GET("api/v1/ai/sport/video/auth")
    Call<BasicBean<Integer>> aiVideoAuth(@Query("sportId") int sportId);

    @GET("api/v1/sport/ai/info")
    Call<BasicBean<AiSportDetail>> aiSportDetail(@Query("id") int sportId);

    /**
     * V78：原包 CommonServer.java:197-199 直译
     * {@code getAISportScoreInfo(taskId, scoreDate) → BasicBean<SportRecord>}。
     * scoreDate 格式 yyyy-MM-dd（原厂 AppExtendKt.OooOO0O/dateFormat1）；
     * data.scoreList[] 含每运动“每日达标数” goalCount（计数类=次，纯时长类=分钟）。
     */
    @GET("api/v1/ai/sport/score/info")
    Call<BasicBean<AiScoreRecord>> aiSportScoreInfo(@Query("taskId") long taskId,
                                                    @Query("scoreDate") String scoreDate);

    /**
     * D4：原包 CommonApiManager$getAISportConfig$1 的真实请求体
     * {"id": taskId, "effectTime": effectTime}（参数名是 id）。响应仅减免配置。
     */
    @POST("api/v1/sport/ai/config")
    Call<BasicBean<AiConfigData>> aiConfig(@Body Map<String, Object> body);

    @POST("api/v592/sport/ai/aiTask/list")
    Call<BasicBean<AiTaskListData>> aiTaskList(@Body Map<String, Object> body);

    @GET("api/v592/sport/ai/aiTask")
    Call<BasicBean<AiTaskStatus>> aiTaskStatus();

    // ---------- 回读：账户 / 跑步记录 / AI 记录（原包 CommonServer 直译） ----------
    @POST("api/v70230/runnings/records")
    Call<BasicBean<Object>> runHistoryRecords(@Body Map<String, Object> body);

    @POST("api/v70320/runnings/get_one_record")
    Call<BasicBean<Object>> runOneRecord(@Body Map<String, Object> body);

    @GET("api/v66/sport/ai/record/infos")
    Call<BasicBean<Object>> aiRecordInfos(@Query("sportId") int sportId,
                                          @Query("pageSize") int pageSize,
                                          @Query("pageNum") int pageNum);

    @GET("api/v66/sport/ai/record/info")
    Call<BasicBean<Object>> aiRecordInfo(@Query("id") long id);

    @POST("api/v70300/user/info")
    Call<BasicBean<Object>> userInfo();

    /**
     * V97：原包 CommonServer.java:718 / smali dex7/…/net/CommonServer.smali:4890/:4920 直译 ——
     * {@code @GET("api/v1/runnings/getUserScore")} + {@code @Query("sid")}。
     *
     * <p>原厂调用点 {@code NoticeDetailActivity.refreshData(String sid)} →
     * {@code CommonApiManager.o0OoO0o(String sid, …)} → 本方法（sid 为学期 id 的字符串形式，
     * 取自 {@code NoticeDetailBean.getSid()}）。此前误标 {@code @POST} 无参 → 服务端
     * 「Request method 'POST' not supported」(-10000)。
     */
    @GET("api/v1/runnings/getUserScore")
    Call<BasicBean<Object>> userScore(@Query("sid") String sid);

    // ---------- 埋点（§5.10，datapoint 域，白名单） ----------
    @POST("api/v70240/run/pv")
    Call<BasicBean<Object>> runPv(@Body Map<String, Object> body);
}

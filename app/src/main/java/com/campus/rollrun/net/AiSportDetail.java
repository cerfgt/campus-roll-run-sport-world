package com.campus.rollrun.net;

/**
 * 原包 {@code entity/ai/SportDetailEntity} 的字段直译（GET api/v1/sport/ai/info?id=&lt;sportId&gt;）。
 *
 * <p>D4 依据（静态 RE，jadx_r7 runtime_7.dex）：该实体是服务端唯一携带单运动目标指标的模型——
 * {@code number}（long，目标数/次数）与 {@code frequency}（int，频率）。原包
 * {@code AiSportExplainActivity.setUi(SportDongleMovement, SportDetailEntity)} 以它初始化计时/计数面板；
 * {@code aiConfig} / {@code aiSportList} 均不含这两个字段（见 D4D5_SERVER_CONTRACT.md）。
 */
public final class AiSportDetail {
    public String attention;
    public int frequency;
    public int id;
    public String method;
    public int model;
    public int modelId;
    public String name;
    public long number;
    public String type;
    public String video;
    public String topImg;

    /** 目标指标是否可用：缺 frequency/number 时服务端等于没下发指标。 */
    public boolean hasTargetMetrics() {
        return frequency > 0 && number > 0;
    }
}

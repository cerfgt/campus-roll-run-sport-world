package com.campus.rollrun.net;

/**
 * 原包 {@code entity/ai/AiConfig} 直译（POST api/v1/sport/ai/config）。
 *
 * <p>真实请求体由原包 {@code CommonApiManager$getAISportConfig$1} 构造：
 * {@code {"id": <taskId>, "effectTime": <String>}}——参数名是 {@code id}，不是 {@code taskId}/{@code sportId}，
 * 这解释了 V38 第三轮 {@code {}}/{@code {sportId}}/{@code {sportIds}} 全部 {@code -10000 参数错误}。
 *
 * <p>响应只含 {@code taskId} 与 {@link ReductionConfig}（跑步减免），**不含**次数/时长/频率/阈值，
 * 因此 D4 的目标指标不能来自本端点。
 */
public final class AiConfigData {
    public int taskId;
    public ReductionConfig reductionConfig;

    /** 原包 {@code entity/ai/AiReductionConfig}：AI 运动可减免的跑步量（男/女）。 */
    public static final class ReductionConfig {
        public int boyReductionNum;
        public int girlReductionNum;
        public int modelType;
        public int type;
    }
}

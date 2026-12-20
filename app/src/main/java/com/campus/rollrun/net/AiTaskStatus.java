package com.campus.rollrun.net;

/**
 * 原包 {@code entity/ai/HomeAiStatus} 直译（GET api/v592/sport/ai/aiTask）。
 * 当前生效的 AI 任务；{@code id} 在原包中是字符串，需 Long.parseLong 后作为上传 taskId。
 */
public final class AiTaskStatus {
    public Integer allDate;
    public String hasFinish;
    public String id;
    public int leftDate;
    public String name;
    public int status;
    public Integer successDate;
    public String taskEndTime;
    public String taskStartTime;
    public String updateTime;

    /** 服务端 current task id；缺失返回 0（不本地编造任务号）。 */
    public long taskId() {
        if (id == null || id.trim().isEmpty()) return 0L;
        try {
            return Long.parseLong(id.trim());
        } catch (NumberFormatException e) {
            return 0L;
        }
    }
}
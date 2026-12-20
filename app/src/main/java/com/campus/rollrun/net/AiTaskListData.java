package com.campus.rollrun.net;

import java.util.List;

/**
 * 原包 {@code entity/ai/AiTaskParent} 直译（POST api/v592/sport/ai/aiTask/list）。
 * 服务端 AI 任务列表；{@code taskId} 来自 {@link Item#id}，上传记录必须回填该值。
 */
public final class AiTaskListData {
    public List<Item> list;
    public String pageNumber;
    public String pageTotal;
    public String totalCount;

    /** 原包 {@code entity/ai/AiTaskItem}。 */
    public static final class Item {
        public int allDate;
        public int hasFinish;
        public long id;
        public int leftDate;
        public Integer mid;
        public String name;
        public int status;
        public int successDate;
        public long taskEndTime;
        public long taskStartTime;
        public String updateTime;

        public boolean isOpen() {
            return status == 1 && (taskEndTime <= 0 || taskEndTime > System.currentTimeMillis());
        }
    }
}
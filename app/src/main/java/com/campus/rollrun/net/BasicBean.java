package com.campus.rollrun.net;

import com.google.gson.annotations.SerializedName;

/**
 * BasicBean 响应外壳。成功码 error=10000（原包 RequestManager.java:24 默认比较码），
 * 10006 / 11019 按成功放行。键别名兼容 error|status|code|resultCode。
 */
public final class BasicBean<T> {
    @SerializedName(value = "error", alternate = {"status", "code", "resultCode"})
    public int error;
    @SerializedName(value = "message", alternate = {"msg", "desc"})
    public String message;
    @SerializedName("data")
    public T data;

    public boolean isSuccess() {
        return error == 10000 || error == 10006 || error == 11019;
    }

    public String describe() {
        return "error=" + error + " message=" + (message == null ? "" : message);
    }
}

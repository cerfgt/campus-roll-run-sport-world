package com.campus.rollrun.net;

/** 业务异常：HTTP 非 2xx 或 BasicBean 非成功码。 */
public class ApiException extends Exception {
    public final int httpCode;
    public final int errorCode;

    public ApiException(int httpCode, int errorCode, String message) {
        super(message);
        this.httpCode = httpCode;
        this.errorCode = errorCode;
    }

    public boolean isTokenExpired() { return httpCode == 401; }
}

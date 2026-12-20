package com.campus.rollrun.run;

import android.content.Context;
import com.amap.api.location.*;

/** Real high-accuracy AMap source, configured like the original five-second running collector. */
public final class AMapLocationSource {
    public interface Listener { void onLocation(AMapLocationData location); void onError(String message); }
    private AMapLocationClient client;
    public void start(Context context, Listener listener) {
        stop();
        try {
            AMapLocationClient.updatePrivacyShow(context, true, true);
            AMapLocationClient.updatePrivacyAgree(context, true);
            client = new AMapLocationClient(context.getApplicationContext());
            AMapLocationClientOption option = new AMapLocationClientOption();
            option.setLocationMode(AMapLocationClientOption.AMapLocationMode.Hight_Accuracy);
            option.setGpsFirst(true); option.setInterval(5000); option.setMockEnable(true);
            option.setOnceLocation(false); option.setLocationCacheEnable(false);
            client.setLocationOption(option);
            client.setLocationListener(location -> {
                if (location == null || location.getErrorCode() != 0) listener.onError(location == null ? "No location" : location.getErrorInfo());
                else listener.onLocation(new AMapLocationData(location));
            });
            client.startLocation();
        } catch (Exception e) { listener.onError(e.toString()); }
    }
    public void stop() { if (client != null) { client.stopLocation(); client.onDestroy(); client = null; } }
}

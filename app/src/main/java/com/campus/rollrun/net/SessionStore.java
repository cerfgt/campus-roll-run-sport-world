package com.campus.rollrun.net;

import android.content.Context;

import androidx.datastore.core.DataStore;
import androidx.datastore.preferences.core.MutablePreferences;
import androidx.datastore.preferences.core.Preferences;
import androidx.datastore.preferences.core.PreferencesKeys;
import androidx.datastore.preferences.rxjava3.RxPreferenceDataStoreBuilder;
import androidx.datastore.rxjava3.RxDataStore;

import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.reactivex.rxjava3.core.Single;

/**
 * 会话/设备标识持久化（androidx DataStore Preferences，RxJava3 桥）。
 * 键名与原包对齐：http_token / http_uid / deviceOAID。
 * 保存登录凭据（username/password）供 401 静默重登（等价原 App 存 psw 自动重登能力）。
 * 读操作用内存缓存；写操作经 DataStore 后台落盘。
 *
 * V67（修 V66 次因）：saveLogin 改为同步落盘——写完（updateDataAsync().blockingGet()
 * 返回或确定失败）才返回，不再经单线程 io 执行器排队（登录链占死时写入排队未执行
 * 即进程死亡 → token 不持久化）。缺 token 时拒绝写。对外接口不变。
 */
public final class SessionStore {
    private static volatile SessionStore instance;

    private static final Preferences.Key<String> K_TOKEN = PreferencesKeys.stringKey("http_token");
    private static final Preferences.Key<Integer> K_UID = PreferencesKeys.intKey("http_uid");
    private static final Preferences.Key<String> K_DEVICE = PreferencesKeys.stringKey("deviceOAID");
    private static final Preferences.Key<String> K_USER = PreferencesKeys.stringKey("username");
    private static final Preferences.Key<String> K_PASS = PreferencesKeys.stringKey("password");
    private static final Preferences.Key<String> K_NICK = PreferencesKeys.stringKey("nickname");
    private static final Preferences.Key<Integer> K_UNID = PreferencesKeys.intKey("unid");
    private static final Preferences.Key<Float> K_WEIGHT = PreferencesKeys.floatKey("weight");
    private static final Preferences.Key<String> K_RUN_MODES = PreferencesKeys.stringKey("run_mode_catalog_v2");

    private final RxDataStore<Preferences> dataStore; // null：单测假通道
    private final Persist persist;
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    private volatile String token = "";
    private volatile int uid = -1;
    private volatile int unid = 0;
    private volatile float weightKg = 70.0f;
    private volatile String nickname = "";
    private volatile String deviceId = "";
    private volatile String username = "";
    private volatile String password = "";
    private volatile String runModesJson = "";

    public static SessionStore get(Context context) {
        if (instance == null) {
            synchronized (SessionStore.class) {
                if (instance == null) instance = new SessionStore(context.getApplicationContext());
            }
        }
        return instance;
    }

    private SessionStore(Context context) {
        dataStore = new RxPreferenceDataStoreBuilder(context, "campus_session").build();
        persist = new DataStorePersist(dataStore);
        Preferences p = readBlocking();
        loadFrom(p);
        if (deviceId.isEmpty()) {
            deviceId = Signature.md5Old();
            String v = deviceId;
            writeAsync(m -> m.set(K_DEVICE, v));
        }
    }

    /** 单测专用构造：注入假落盘通道（无 Android/DataStore 依赖）。 */
    SessionStore(Persist persist) {
        this.dataStore = null;
        this.persist = persist;
        loadFrom(readBlocking());
    }

    private void loadFrom(Preferences p) {
        token = str(p, K_TOKEN);
        Integer u = p.get(K_UID);
        Integer un = p.get(K_UNID);
        uid = u == null ? -1 : u;
        unid = un == null ? 0 : un;
        Float w = p.get(K_WEIGHT);
        weightKg = w == null || w <= 0.0f ? 70.0f : w;
        nickname = str(p, K_NICK);
        username = str(p, K_USER);
        password = str(p, K_PASS);
        runModesJson = str(p, K_RUN_MODES);
        deviceId = str(p, K_DEVICE);
    }

    private static String str(Preferences p, Preferences.Key<String> k) {
        String v = p.get(k);
        return v == null ? "" : v;
    }

    private Preferences readBlocking() {
        if (dataStore == null) return new MutablePreferences();
        try {
            return dataStore.data().blockingFirst();
        } catch (Exception e) {
            return new MutablePreferences();
        }
    }

    /** 落盘通道：生产 = DataStore（updateDataAsync().blockingGet() 同步落盘）；单测注入假通道。 */
    interface Persist { boolean write(Action action); }

    private static final class DataStorePersist implements Persist {
        private final RxDataStore<Preferences> dataStore;

        DataStorePersist(RxDataStore<Preferences> dataStore) { this.dataStore = dataStore; }

        @Override public boolean write(Action action) {
            try {
                dataStore.updateDataAsync(p -> {
                    MutablePreferences m = p.toMutablePreferences();
                    action.apply(m);
                    return Single.just((Preferences) m);
                }).blockingGet();
                return true;
            } catch (Exception e) {
                return false;
            }
        }
    }

    private void writeAsync(Action action) {
        io.execute(() -> persist.write(action));
    }

    /** V67: 同步落盘——写完（或确定失败）才返回；调用线程直接阻塞在 DataStore 落盘上。 */
    private boolean writeBlocking(Action action) {
        return persist.write(action);
    }

    interface Action { void apply(MutablePreferences m); }

    public String token() { return token; }
    public int uid() { return uid; }
    public int unid() { return unid; }
    public float weightKg() { return weightKg; }
    public String nickname() { return nickname; }
    public String deviceId() { return deviceId; }
    public String username() { return username; }
    public String password() { return password; }
    public boolean loggedIn() { return !token.isEmpty() && uid > 0; }
    public boolean hasCredentials() { return !username.isEmpty() && !password.isEmpty(); }

    /**
     * V67: 同步落盘（写完才返回）+ 缺 token 拒绝写。对外接口不变。
     * 缺 token = 无有效会话，不落盘（防止半登录覆盖已有持久化凭据/内存态）。
     */
    public void saveLogin(UserInfo info, String user, String pass) {
        if (info == null || info.token == null || info.token.isEmpty()) return;
        token = info.token;
        uid = info.uid;
        unid = info.unid;
        if (info.weight > 0.0f) weightKg = info.weight;
        nickname = info.nickname == null ? "" : info.nickname;
        username = user;
        password = pass;
        writeBlocking(m -> {
            m.set(K_TOKEN, token);
            m.set(K_UID, uid);
            m.set(K_UNID, unid);
            m.set(K_WEIGHT, weightKg);
            m.set(K_NICK, nickname);
            m.set(K_USER, username);
            m.set(K_PASS, password);
        });
    }

    public String runModesJson() { return runModesJson; }

    public void saveRunModes(String json) {
        runModesJson = json == null ? "" : json;
        String value = runModesJson;
        writeAsync(m -> m.set(K_RUN_MODES, value));
    }

    public void clearSession() {
        token = "";
        uid = -1;
        runModesJson = "";
        writeAsync(m -> { m.remove(K_TOKEN); m.remove(K_UID); m.remove(K_RUN_MODES); });
    }

    public void logout() {
        clearSession();
        nickname = "";
        username = "";
        password = "";
        writeAsync(m -> { m.remove(K_NICK); m.remove(K_USER); m.remove(K_PASS); });
    }

    /** 每次登录请求一次性 uuid（非设备指纹）。 */
    public static String newNonce() { return UUID.randomUUID().toString(); }

    public ExecutorService io() { return io; }
}

package com.campus.rollrun.net;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.Test;

/**
 * V67 单测：SessionStore.saveLogin 同步落盘语义（修 V66 次因）。
 *
 * 1) saveLoginBlocksUntilWriteCompletes —— saveLogin 必须阻塞到写通道完成后才返回，
 *    且写发生在调用线程（不经单线程 io 执行器排队）；
 * 2) saveLoginRejectsMissingToken —— 缺 token（null info / token=null / token=空串）
 *    时拒绝写：不触发落盘通道、不改内存登录态。
 *
 * 测试通过包内构造 SessionStore(Persist) 注入假落盘通道，无 Android/DataStore 依赖。
 */
public class SessionStoreTest {

    private static UserInfo user(String token, int uid) {
        UserInfo u = new UserInfo();
        u.token = token;
        u.uid = uid;
        u.unid = 3;
        u.nickname = "nick";
        u.weight = 55.0f;
        return u;
    }

    /** 同步语义：写完才返回（阻塞在写通道上），且在调用线程直接执行、不经 io 执行器排队。 */
    @Test(timeout = 10_000)
    public void saveLoginBlocksUntilWriteCompletes() {
        final AtomicBoolean written = new AtomicBoolean(false);
        final AtomicReference<Thread> writerThread = new AtomicReference<>();
        SessionStore store = new SessionStore(action -> {
            try { Thread.sleep(200L); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            writerThread.set(Thread.currentThread());
            written.set(true);
            return true;
        });
        long t0 = System.nanoTime();
        store.saveLogin(user("tok_v67", 42), "userA", "passA");
        long elapsedMs = (System.nanoTime() - t0) / 1_000_000L;
        assertTrue("写通道必须在 saveLogin 返回前完成", written.get());
        assertTrue("saveLogin 必须阻塞到写完才返回（elapsed=" + elapsedMs + "ms）", elapsedMs >= 190L);
        assertSame("同步写发生在调用线程，不经单线程 io 执行器排队", Thread.currentThread(), writerThread.get());
        assertTrue(store.loggedIn());
        assertEquals("tok_v67", store.token());
        assertEquals(42, store.uid());
    }

    /** 缺 token 拒绝写：null info / token=null / token=空串 均不触发落盘，也不改内存态。 */
    @Test(timeout = 10_000)
    public void saveLoginRejectsMissingToken() {
        final AtomicBoolean written = new AtomicBoolean(false);
        SessionStore store = new SessionStore(action -> { written.set(true); return true; });
        store.saveLogin(null, "userA", "passA");
        store.saveLogin(user(null, 42), "userA", "passA");
        store.saveLogin(user("", 42), "userA", "passA");
        assertFalse("缺 token 时不得触发任何落盘", written.get());
        assertFalse(store.loggedIn());
        assertEquals("", store.token());
        assertEquals("无 token 的半登录不得覆盖内存凭据", "", store.username());
        assertEquals("", store.password());
    }
}

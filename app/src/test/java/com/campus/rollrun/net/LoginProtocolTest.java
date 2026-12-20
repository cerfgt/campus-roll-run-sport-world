package com.campus.rollrun.net;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.google.gson.JsonObject;

import org.junit.Test;

public final class LoginProtocolTest {
    @Test public void checkGeeUseBodyUsesTheSameSessionUuid() throws Exception {
        JsonObject body = LoginProtocol.checkGeeUseBody("13800138000", "same-session");
        assertEquals("same-session", body.get("uuid").getAsString());
        assertEquals(2, body.get("type").getAsInt());
        assertEquals("", body.get("unid").getAsString());
    }

    @Test public void trueMeansNoCaptchaAndFalseMeansCaptcha() throws Exception {
        JsonObject body = LoginProtocol.checkGeeUseBody("u", "u");
        body.addProperty("data", true);
        assertTrue(LoginProtocol.isDirectLogin(body));
        body.addProperty("data", false);
        assertTrue(!LoginProtocol.isDirectLogin(body));
    }

    @Test public void geeValidateHasExactNineFields() throws Exception {
        String result = "{\"lot_number\":\"lot\",\"captcha_output\":\"out\",\"pass_token\":\"pass\",\"gen_time\":\"123\"}";
        JsonObject body = LoginProtocol.geeValidateBody(result, "same-session", "user");
        assertEquals(9, body.size());
        assertEquals("lot", body.get("lotNumber").getAsString());
        assertEquals("out", body.get("captchaOutput").getAsString());
        assertEquals("pass", body.get("passToken").getAsString());
        assertEquals("123", body.get("genTime").getAsString());
        assertEquals("same-session", body.get("uuid").getAsString());
        assertEquals("user", body.get("username").getAsString());
        assertTrue(!body.get("isOffline").getAsBoolean());
        assertEquals(0, body.get("osType").getAsInt());
        assertEquals(0, body.get("businessType").getAsInt());
    }

    @Test public void forgedOrIncompleteCaptchaResultsAreRejected() throws Exception {
        try {
            LoginProtocol.geeValidateBody("{\"lot_number\":\"x\"}", "u", "u");
            fail("missing fields must not reach geevalidate");
        } catch (ApiException expected) {
            assertTrue(expected.getMessage().contains("四元组"));
        }
    }

    @Test public void postLoginProbeMustUsePersistedIdentity() throws Exception {
        try {
            LoginProtocol.verifySession("", 42);
            fail("empty token must not be persisted");
        } catch (ApiException expected) {
            assertTrue(expected.getMessage().contains("token"));
        }
        try {
            LoginProtocol.verifySession("secret", 0);
            fail("missing uid must not be persisted");
        } catch (ApiException expected) {
            assertTrue(expected.getMessage().contains("uid"));
        }
        LoginProtocol.verifySession("secret", 42);
    }
}

package com.astroptis.bilitv.net;

import org.junit.Test;
import static org.junit.Assert.*;

public class ApiResponseTest {
    public static class NavData {
        public int code;
    }

    @Test
    public void parsesCodeAndData() {
        String json = "{\"code\":0,\"message\":\"0\",\"data\":{\"code\":0}}";
        ApiResponse<NavData> r = ApiResponse.parse(json, NavData.class);
        assertEquals(0, r.code);
        assertTrue(r.isOk());
        assertNotNull(r.data);
        assertEquals(0, r.data.code);
    }

    @Test
    public void nullDataTolerated() {
        ApiResponse<Object> r = ApiResponse.parse(
                "{\"code\":-101,\"message\":\"账号未登录\"}", Object.class);
        assertEquals(-101, r.code);
        assertFalse(r.isOk());
        assertNull(r.data);
        assertEquals("账号未登录", r.message);
        assertEquals(ErrorClassifier.Kind.NOT_LOGGED_IN, r.kind());
    }
}

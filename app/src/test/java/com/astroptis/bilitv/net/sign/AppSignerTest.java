package com.astroptis.bilitv.net.sign;

import java.util.HashMap;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.*;

public class AppSignerTest {
    // 测试用的假凭据（不是任何真实 appkey）
    private static final String APPKEY = "testappkey";
    private static final String APPSEC = "testsecret";

    @Test
    public void signMatchesMd5Vector() {
        Map<String, String> params = new HashMap<>();
        params.put("id", "114514");
        params.put("str", "1919810");
        params.put("test", "いいよ，こいよ");
        Map<String, String> signed = AppSigner.sign(params, APPKEY, APPSEC);
        assertEquals("2f5d9b74f1954330f6619cc1718142ef", signed.get("sign"));
        assertEquals(APPKEY, signed.get("appkey"));
        assertEquals(5, signed.size());
        assertEquals("入参不得被修改", "114514", params.get("id"));
        assertFalse(params.containsKey("appkey"));
    }

    @Test
    public void signIsLowercaseHex32() {
        Map<String, String> signed = AppSigner.sign(new HashMap<>(), APPKEY, APPSEC);
        assertTrue(signed.get("sign").matches("[0-9a-f]{32}"));
    }
}

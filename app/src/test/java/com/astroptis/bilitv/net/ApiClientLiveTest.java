package com.astroptis.bilitv.net;

import okhttp3.Request;
import okhttp3.Response;
import org.junit.Test;
import static org.junit.Assert.*;

public class ApiClientLiveTest {
    @Test
    public void reachesBilibiliApi() throws Exception {
        Request req = new Request.Builder()
                .url("https://api.bilibili.com/x/web-interface/nav")
                .header("User-Agent", "Mozilla/5.0 BiliDroid/8.0.0")
                .header("Referer", "https://www.bilibili.com/")
                .build();
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            assertEquals(200, resp.code());
            String body = resp.body().string();
            assertTrue("expect code field: " + body.substring(0, Math.min(80, body.length())),
                    body.contains("\"code\""));
        }
    }
}

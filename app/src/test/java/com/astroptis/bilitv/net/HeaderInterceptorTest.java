package com.astroptis.bilitv.net;

import com.astroptis.bilitv.store.Account;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

public class HeaderInterceptorTest {
    private MockWebServer server;

    @Before public void setUp() throws Exception {
        server = new MockWebServer();
        server.start();
    }
    @After public void tearDown() throws Exception { server.shutdown(); }

    @Test
    public void injectsUaBuvidAndTraceId() throws Exception {
        server.enqueue(new MockResponse().setBody("{\"code\":0}"));
        OkHttpClient client = new OkHttpClient.Builder()
                .addInterceptor(new HeaderInterceptor())
                .build();
        client.newCall(new Request.Builder().url(server.url("/x/test")).build())
                .execute();
        RecordedRequest r = server.takeRequest(2, TimeUnit.SECONDS);
        assertNotNull(r.getHeader("User-Agent"));
        assertTrue(r.getHeader("User-Agent").contains("BiliDroid"));
        assertEquals(DeviceIds.buvid(), r.getHeader("Buvid"));
        assertNotNull(r.getHeader("x-bili-trace-id"));
        assertNull("标记头不得透传", r.getHeader("X-App-Sign"));
    }

    @Test
    public void injectsLoginCookieWhenSessionExists() throws Exception {
        Account a = new Account();
        a.sessdata = "sess-value";
        a.csrf = "csrf-value";
        Session.set(a);
        try {
            server.enqueue(new MockResponse().setBody("{\"code\":0}"));
            OkHttpClient client = new OkHttpClient.Builder()
                    .addInterceptor(new HeaderInterceptor())
                    .build();
            client.newCall(new Request.Builder().url(server.url("/x/test")).build())
                    .execute();
            RecordedRequest r = server.takeRequest(2, TimeUnit.SECONDS);
            assertEquals("SESSDATA=sess-value; bili_jct=csrf-value",
                    r.getHeader("Cookie"));
        } finally {
            Session.clear();
        }
    }

    @Test
    public void keepsExplicitCookie() throws Exception {
        Account a = new Account();
        a.sessdata = "session";
        a.csrf = "csrf";
        Session.set(a);
        try {
            server.enqueue(new MockResponse().setBody("{\"code\":0}"));
            OkHttpClient client = new OkHttpClient.Builder()
                    .addInterceptor(new HeaderInterceptor())
                    .build();
            client.newCall(new Request.Builder().url(server.url("/x/test"))
                    .header("Cookie", "custom=1").build()).execute();
            RecordedRequest r = server.takeRequest(2, TimeUnit.SECONDS);
            assertEquals("custom=1", r.getHeader("Cookie"));
        } finally {
            Session.clear();
        }
    }

    @Test
    public void appSignAddsSignQueryParam() throws Exception {
        server.enqueue(new MockResponse().setBody("{\"code\":0}"));
        OkHttpClient client = new OkHttpClient.Builder()
                .addInterceptor(new HeaderInterceptor())
                .build();
        client.newCall(new Request.Builder()
                .url(server.url("/x/test?mobi_app=android&device=android"))
                .header("X-App-Sign", "1")
                .build()).execute();
        RecordedRequest r = server.takeRequest(2, TimeUnit.SECONDS);
        assertNotNull(r.getRequestUrl().queryParameter("sign"));
        assertNotNull(r.getRequestUrl().queryParameter("appkey"));
        assertEquals(SignKeys.APPKEY, r.getRequestUrl().queryParameter("appkey"));
        assertNull(r.getHeader("X-App-Sign"));
    }
}

package com.astroptis.bilitv.api;

import com.astroptis.bilitv.net.HeaderInterceptor;
import okhttp3.OkHttpClient;
import org.junit.Test;
import static org.junit.Assert.*;

public class AuthApiLiveTest {
    @Test
    public void createQrReturnsUrl() throws Exception {
        OkHttpClient client = new OkHttpClient.Builder()
                .addInterceptor(new HeaderInterceptor())
                .build();
        AuthApi api = new AuthApi(client);
        AuthApi.QrSession s = api.createQr();
        System.out.println("[PROBE] qr code=" + s.code);
        System.out.println("[PROBE] qr url=" + s.url);
        assertNotNull(s.url);
        assertTrue(s.url.startsWith("http"));
    }
}

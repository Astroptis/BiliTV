package com.astroptis.bilitv.net;

import java.security.KeyStore;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;
import okhttp3.ConnectionSpec;
import okhttp3.OkHttpClient;
import okhttp3.TlsVersion;

public final class ApiClient {
    private static volatile OkHttpClient client;

    public static OkHttpClient get() {
        if (client == null) {
            synchronized (ApiClient.class) {
                if (client == null) client = build();
            }
        }
        return client;
    }

    static OkHttpClient build() {
        try {
            TrustManagerFactory tmf = TrustManagerFactory.getInstance(
                    TrustManagerFactory.getDefaultAlgorithm());
            tmf.init((KeyStore) null);
            List<TrustManager> trust = new ArrayList<>();
            for (TrustManager tm : tmf.getTrustManagers()) {
                if (tm instanceof X509TrustManager) trust.add(tm);
            }
            SSLContext ctx = SSLContext.getInstance("TLS");
            ctx.init(null, trust.toArray(new TrustManager[0]), null);
            Tls12SocketFactory tls = new Tls12SocketFactory(
                    (SSLSocketFactory) ctx.getSocketFactory());

            List<ConnectionSpec> specs = new ArrayList<>();
            specs.add(new ConnectionSpec.Builder(ConnectionSpec.COMPATIBLE_TLS)
                    .tlsVersions(TlsVersion.TLS_1_2, TlsVersion.TLS_1_1, TlsVersion.TLS_1_0)
                    .build());
            specs.add(ConnectionSpec.CLEARTEXT);

            return new OkHttpClient.Builder()
                    .addInterceptor(new HeaderInterceptor())
                    .sslSocketFactory(tls, (X509TrustManager) trust.get(0))
                    .connectionSpecs(specs)
                    .connectTimeout(15, TimeUnit.SECONDS)
                    .readTimeout(20, TimeUnit.SECONDS)
                    .writeTimeout(20, TimeUnit.SECONDS)
                    .retryOnConnectionFailure(true)
                    .build();
        } catch (Exception e) {
            throw new RuntimeException("init ApiClient failed", e);
        }
    }

    private ApiClient() {}
}

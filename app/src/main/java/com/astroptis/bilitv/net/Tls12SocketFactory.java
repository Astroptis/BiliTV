package com.astroptis.bilitv.net;

import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** Android 4.1~4.3 默认关闭 TLS1.1/1.2，握手后强制启用。 */
public final class Tls12SocketFactory extends SSLSocketFactory {
    private static final String[] PREFERRED = {"TLSv1.2", "TLSv1.1", "TLSv1"};

    /** 纯函数：从系统可用协议中挑出优先级最高的若干，保持优先级顺序且去重。 */
    public static String[] enableProtocols(String[] available) {
        List<String> out = new ArrayList<>();
        for (String want : PREFERRED) {
            for (String have : available) {
                if (want.equals(have) && !out.contains(want)) {
                    out.add(want);
                    break;
                }
            }
        }
        return out.toArray(new String[0]);
    }

    private final SSLSocketFactory delegate;

    public Tls12SocketFactory(SSLSocketFactory delegate) {
        this.delegate = delegate;
    }

    private Socket configure(Socket socket) {
        if (socket instanceof SSLSocket) {
            SSLSocket ssl = (SSLSocket) socket;
            ssl.setEnabledProtocols(enableProtocols(ssl.getSupportedProtocols()));
        }
        return socket;
    }

    @Override public Socket createSocket(Socket s, String h, int p, boolean autoClose) throws IOException {
        return configure(delegate.createSocket(s, h, p, autoClose));
    }
    @Override public Socket createSocket(String h, int p) throws IOException {
        return configure(delegate.createSocket(h, p));
    }
    @Override public Socket createSocket(String h, int p, InetAddress lh, int lp) throws IOException {
        return configure(delegate.createSocket(h, p, lh, lp));
    }
    @Override public Socket createSocket(InetAddress h, int p) throws IOException {
        return configure(delegate.createSocket(h, p));
    }
    @Override public Socket createSocket(InetAddress a, int p, InetAddress la, int lp) throws IOException {
        return configure(delegate.createSocket(a, p, la, lp));
    }
    @Override public String[] getDefaultCipherSuites() { return delegate.getDefaultCipherSuites(); }
    @Override public String[] getSupportedCipherSuites() { return delegate.getSupportedCipherSuites(); }
}

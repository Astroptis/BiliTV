package com.astroptis.bilitv.net;

import org.junit.Test;
import static org.junit.Assert.*;

public class Tls12SocketFactoryTest {
    @Test
    public void enablesTls12FirstWhenAvailable() {
        String[] out = Tls12SocketFactory.enableProtocols(
                new String[]{"TLSv1", "TLSv1.1", "TLSv1.2"});
        assertArrayEquals(new String[]{"TLSv1.2", "TLSv1.1", "TLSv1"}, out);
    }

    @Test
    public void keepsOlderWhenNoTls12() {
        String[] out = Tls12SocketFactory.enableProtocols(new String[]{"TLSv1"});
        assertArrayEquals(new String[]{"TLSv1"}, out);
    }

    @Test
    public void neverProducesDuplicates() {
        String[] out = Tls12SocketFactory.enableProtocols(
                new String[]{"TLSv1.2", "TLSv1.2", "TLSv1"});
        assertEquals(2, out.length);
    }
}

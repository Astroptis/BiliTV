package com.astroptis.bilitv.api;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.util.zip.Deflater;
import org.junit.Test;
import static org.junit.Assert.*;

public class DanmakuApiDecodeTest {
    private static final Charset UTF8 = Charset.forName("UTF-8");

    private static byte[] deflate(String s, boolean nowrap) {
        byte[] in = s.getBytes(UTF8);
        Deflater d = new Deflater(Deflater.DEFAULT_COMPRESSION, nowrap);
        d.setInput(in);
        d.finish();
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        while (!d.finished()) {
            int n = d.deflate(buf);
            bos.write(buf, 0, n);
        }
        d.end();
        return bos.toByteArray();
    }

    @Test
    public void plainXmlPassesThrough() {
        String xml = "<?xml version=\"1.0\"?><i><d p=\"1,1,25,0\">hi</d></i>";
        assertEquals(xml, DanmakuApi.decode(xml.getBytes(UTF8)));
    }

    @Test
    public void decodesRawDeflate() {
        String xml = "<?xml version=\"1.0\"?><i><d p=\"1,1,25,0\">hello</d></i>";
        assertEquals(xml, DanmakuApi.decode(deflate(xml, true)));
    }

    @Test
    public void decodesZlibWrapped() {
        String xml = "<?xml version=\"1.0\"?><i><d p=\"1,1,25,0\">hello</d></i>";
        assertEquals(xml, DanmakuApi.decode(deflate(xml, false)));
    }

    @Test
    public void garbageYieldsEmpty() {
        assertEquals("", DanmakuApi.decode(new byte[]{1, 2, 3, 4, 5}));
        assertEquals("", DanmakuApi.decode(new byte[0]));
    }
}

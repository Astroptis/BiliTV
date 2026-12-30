package com.astroptis.bilitv.danmaku;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class DanmakuParserTest {
    static String fixture() throws Exception {
        try (InputStream in = DanmakuParserTest.class.getResourceAsStream("/fixtures/danmaku.xml")) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), Charset.forName("UTF-8"));
        }
    }

    @Test
    public void parsesRealXmlShape() throws Exception {
        List<DanmakuItem> items = DanmakuParser.parse(fixture());
        assertEquals(5, items.size());
        assertEquals(1230, items.get(0).timeMs);
        assertEquals("hello world", items.get(0).text);
        assertEquals(16777215, items.get(0).color);
        assertEquals(2500, items.get(1).timeMs);
        assertEquals(4, items.get(1).mode);
        assertEquals(16711680, items.get(1).color);
    }

    @Test
    public void brokenXmlYieldsEmptyNotCrash() {
        assertTrue(DanmakuParser.parse("<i><d p=\"bad").isEmpty());
        assertTrue(DanmakuParser.parse("").isEmpty());
    }
}

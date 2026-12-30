package com.astroptis.bilitv.danmaku;

import static org.junit.Assert.assertEquals;
import org.junit.Test;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.Charset;

/** 直播弹幕协议组包：16 字节头（总长/头长/版本/操作码/序号）+ 正文。 */
public class LiveDanmakuPacketTest {
    private static final Charset UTF8 = Charset.forName("UTF-8");

    @Test public void headerFieldsAreBigEndian() {
        byte[] body = "{\"roomid\":1}".getBytes(UTF8);
        byte[] p = LiveDanmakuClient.packet(7, body);
        ByteBuffer bb = ByteBuffer.wrap(p).order(ByteOrder.BIG_ENDIAN);
        assertEquals(16 + body.length, bb.getInt());   // 总长
        assertEquals(16, bb.getShort());               // 头长
        assertEquals(1, bb.getShort());                // 协议版本
        assertEquals(7, bb.getInt());                  // 操作码
        assertEquals(1, bb.getInt());                  // 序号
        assertEquals(body.length, p.length - 16);
    }

    @Test public void emptyBodyKeepsHeaderOnly() {
        byte[] p = LiveDanmakuClient.packet(2, new byte[0]);
        assertEquals(16, p.length);
        ByteBuffer bb = ByteBuffer.wrap(p).order(ByteOrder.BIG_ENDIAN);
        assertEquals(16, bb.getInt());
        assertEquals(2, bb.getInt(8));                 // 偏移 8 处是操作码
    }

    @Test public void bodyIsCopiedVerbatim() {
        byte[] body = "abc".getBytes(UTF8);
        byte[] p = LiveDanmakuClient.packet(5, body);
        assertEquals('a', (char) p[16]);
        assertEquals('c', (char) p[18]);
    }
}

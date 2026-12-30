package com.astroptis.bilitv.store;

import org.junit.Test;
import static org.junit.Assert.*;

public class AesCipherTest {
    private final AesCipher c = new AesCipher("0123456789abcdef",
            new AesCipher.Base64Codec() {
                @Override public String encode(byte[] in) {
                    return java.util.Base64.getEncoder().encodeToString(in);
                }
                @Override public byte[] decode(String in) {
                    return java.util.Base64.getDecoder().decode(in);
                }
            });

    @Test
    public void roundTrip() {
        String cipher = c.encrypt("access-token-abc");
        assertNotEquals("access-token-abc", cipher);
        assertEquals("access-token-abc", c.decrypt(cipher));
    }

    @Test
    public void freshIvEachEncrypt() {
        assertNotEquals(c.encrypt("x"), c.encrypt("x"));
    }

    @Test(expected = RuntimeException.class)
    public void garbageThrows() {
        c.decrypt("!!!!not-a-cipher!!!!");
    }
}

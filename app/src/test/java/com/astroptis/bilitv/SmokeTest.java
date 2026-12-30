package com.astroptis.bilitv;

import org.junit.Test;
import static org.junit.Assert.assertTrue;

public class SmokeTest {
    @Test
    public void toolchainWorks() {
        assertTrue(System.getProperty("java.version") != null);
    }
}

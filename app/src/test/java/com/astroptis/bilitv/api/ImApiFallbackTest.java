package com.astroptis.bilitv.api;

import org.junit.Test;
import static org.junit.Assert.*;

public class ImApiFallbackTest {
    @Test
    public void parameterAndContentErrorsDoNotFallBack() {
        assertFalse(ImApi.shouldFallbackToText(21046));
        assertFalse(ImApi.shouldFallbackToText(21047));
        assertFalse(ImApi.shouldFallbackToText(25003));
        assertFalse(ImApi.shouldFallbackToText(25005));
        assertFalse(ImApi.shouldFallbackToText(21015));
    }

    @Test
    public void transientErrorsFallBackToText() {
        assertTrue(ImApi.shouldFallbackToText(-1));
        assertTrue(ImApi.shouldFallbackToText(-500));
        assertTrue(ImApi.shouldFallbackToText(25000));
    }
}

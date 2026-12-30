package com.astroptis.bilitv.api;

import org.junit.Test;
import static org.junit.Assert.*;

public class TaskOutcomeTest {
    @Test public void zeroIsOk() {
        assertEquals(TaskOutcome.Kind.OK, TaskOutcome.classify(0));
        assertTrue(TaskOutcome.of(0, "").isSuccessLike());
    }

    @Test public void alreadyDoneCodes() {
        assertEquals(TaskOutcome.Kind.ALREADY, TaskOutcome.classify(69198));
        assertEquals(TaskOutcome.Kind.ALREADY, TaskOutcome.classify(71000));
        assertTrue(TaskOutcome.of(71000, "").isSuccessLike());
    }

    @Test public void notLoggedIn() {
        assertEquals(TaskOutcome.Kind.NOT_LOGGED_IN, TaskOutcome.classify(-101));
        assertFalse(TaskOutcome.of(-101, "").isSuccessLike());
    }

    @Test public void riskAndError() {
        assertEquals(TaskOutcome.Kind.RISK, TaskOutcome.classify(-412));
        assertEquals(TaskOutcome.Kind.ERROR, TaskOutcome.classify(-500));
    }
}

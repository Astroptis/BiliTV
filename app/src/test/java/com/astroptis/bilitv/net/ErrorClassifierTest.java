package com.astroptis.bilitv.net;

import org.junit.Test;
import static org.junit.Assert.*;

public class ErrorClassifierTest {
    @Test public void zeroIsOk() {
        assertEquals(ErrorClassifier.Kind.OK, ErrorClassifier.classify(0));
    }
    @Test public void notLoggedIn() {
        assertEquals(ErrorClassifier.Kind.NOT_LOGGED_IN, ErrorClassifier.classify(-101));
    }
    @Test public void riskControl() {
        assertEquals(ErrorClassifier.Kind.RISK_CONTROL, ErrorClassifier.classify(-412));
        assertEquals(ErrorClassifier.Kind.RISK_CONTROL, ErrorClassifier.classify(-352));
        assertEquals(ErrorClassifier.Kind.RISK_CONTROL, ErrorClassifier.classify(-361));
    }
    @Test public void alreadyDone() {
        assertEquals(ErrorClassifier.Kind.ALREADY_DONE, ErrorClassifier.classify(69198));
        assertEquals(ErrorClassifier.Kind.ALREADY_DONE, ErrorClassifier.classify(71000));
    }
    @Test public void rateLimited() {
        assertEquals(ErrorClassifier.Kind.RATE_LIMITED, ErrorClassifier.classify(21020));
    }
    @Test public void serverError() {
        assertEquals(ErrorClassifier.Kind.SERVER_ERROR, ErrorClassifier.classify(-500));
    }
    @Test public void network() {
        assertEquals(ErrorClassifier.Kind.NETWORK,
                ErrorClassifier.classifyThrowable(new java.io.IOException("timeout")));
    }
}

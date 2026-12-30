package com.astroptis.bilitv.net;

public final class ErrorClassifier {
    public enum Kind {
        OK, NOT_LOGGED_IN, RISK_CONTROL, ALREADY_DONE,
        RATE_LIMITED, SERVER_ERROR, NETWORK
    }

    public static Kind classify(int code) {
        switch (code) {
            case 0: return Kind.OK;
            case -101: return Kind.NOT_LOGGED_IN;
            case -412: case -352: case -361: return Kind.RISK_CONTROL;
            case 69198: case 71000: return Kind.ALREADY_DONE;
            case 21020: case 21046: return Kind.RATE_LIMITED;
            default: return code < 0 ? Kind.SERVER_ERROR : Kind.OK;
        }
    }

    public static Kind classifyThrowable(Throwable t) {
        if (t instanceof java.io.IOException) return Kind.NETWORK;
        return Kind.SERVER_ERROR;
    }

    private ErrorClassifier() {}
}

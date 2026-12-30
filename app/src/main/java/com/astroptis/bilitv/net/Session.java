package com.astroptis.bilitv.net;

import com.astroptis.bilitv.store.Account;

/** 当前登录会话的凭据字段，由 TokenStore 维护。 */
public final class Session {
    private static volatile String sessdata;
    private static volatile String csrf;
    private static volatile String accessToken;

    public static void set(Account a) {
        if (a == null) {
            clear();
            return;
        }
        sessdata = a.sessdata == null ? "" : a.sessdata;
        csrf = a.csrf == null ? "" : a.csrf;
        accessToken = a.accessToken == null ? "" : a.accessToken;
    }

    public static void clear() {
        sessdata = "";
        csrf = "";
        accessToken = "";
    }

    public static String sessdata() { return sessdata == null ? "" : sessdata; }
    public static String csrf() { return csrf == null ? "" : csrf; }
    public static String accessToken() { return accessToken == null ? "" : accessToken; }

    private Session() {}
}

package com.astroptis.bilitv.store;

public class Account {
    public String accessToken;
    public String refreshToken;
    public long mid;
    public String sessdata;
    public String csrf;

    public boolean isLoggedIn() {
        return accessToken != null && !accessToken.isEmpty();
    }
}

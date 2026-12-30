package com.astroptis.bilitv.store;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import com.astroptis.bilitv.net.DeviceIds;
import com.astroptis.bilitv.net.Session;
import com.google.gson.Gson;

public final class TokenStore {
    private static final String PREF = "account";
    private static final String KEY = "enc_account";
    private static Account cached;

    private static AesCipher cipher() {
        return new AesCipher(DeviceIds.buvid(), new AesCipher.Base64Codec() {
            @Override public String encode(byte[] in) {
                return Base64.encodeToString(in, Base64.NO_WRAP);
            }
            @Override public byte[] decode(String in) {
                return Base64.decode(in, Base64.NO_WRAP);
            }
        });
    }

    public static synchronized void save(Context ctx, Account a) {
        SharedPreferences sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        sp.edit().putString(KEY, cipher().encrypt(new Gson().toJson(a))).apply();
        cached = a;
        Session.set(a);
    }

    public static synchronized Account get(Context ctx) {
        if (cached != null) {
            Session.set(cached);
            return cached;
        }
        SharedPreferences sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        String enc = sp.getString(KEY, null);
        if (enc == null) {
            Session.clear();
            return null;
        }
        try {
            cached = new Gson().fromJson(cipher().decrypt(enc), Account.class);
            Session.set(cached);
        } catch (RuntimeException e) {
            clear(ctx);
        }
        return cached;
    }

    public static synchronized void clear(Context ctx) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().clear().apply();
        cached = null;
        Session.clear();
    }

    private TokenStore() {}
}

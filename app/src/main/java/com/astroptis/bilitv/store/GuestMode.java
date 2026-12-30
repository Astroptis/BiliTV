package com.astroptis.bilitv.store;

import android.content.Context;
import android.content.SharedPreferences;

/** 游客模式标记：选择「下次一定」后持久化，直到用户主动登录。 */
public final class GuestMode {
    private static final String PREF = "guest";
    private static final String KEY = "guest_mode";

    public static boolean isGuest(Context ctx) {
        return ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getBoolean(KEY, false);
    }

    public static void setGuest(Context ctx, boolean v) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putBoolean(KEY, v).apply();
    }

    public static void clear(Context ctx) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().clear().apply();
    }

    private GuestMode() {}
}

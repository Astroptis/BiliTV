package com.astroptis.bilitv.net;

import android.content.Context;
import android.content.SharedPreferences;
import java.nio.charset.Charset;
import java.security.SecureRandom;
import java.util.UUID;

/**
 * 设备标识。buvid 为 XY 前缀 + 35 位随机大写字母数字；
 * 初始化后写入 SharedPreferences，保证进程重启后解密 token 的密钥不变。
 * auroraEid = mid 与固定 key 循环异或后 Base64（android.util.Base64，仅真机路径调用）。
 */
public final class DeviceIds {
    private static final String EID_KEY = "ad1va46a7lza";
    private static final String PREF = "device";
    private static final String KEY = "buvid";
    private static final String ALPHABET = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";

    interface Store {
        String get();
        void put(String value);
    }

    private static volatile Store store;
    private static volatile String buvid;

    public static synchronized void init(Context ctx) {
        final SharedPreferences sp =
                ctx.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
        init(new Store() {
            @Override public String get() { return sp.getString(KEY, null); }
            @Override public void put(String value) {
                sp.edit().putString(KEY, value).apply();
            }
        });
    }

    static synchronized void init(Store s) {
        store = s;
        buvid = null;
        String saved = s == null ? null : s.get();
        if (saved != null && !saved.isEmpty()) {
            buvid = saved;
        } else {
            buvid = generate();
            if (s != null) s.put(buvid);
        }
    }

    static synchronized void resetForTest() {
        store = null;
        buvid = null;
    }

    public static synchronized String buvid() {
        if (buvid == null) {
            String saved = store == null ? null : store.get();
            if (saved != null && !saved.isEmpty()) {
                buvid = saved;
            } else {
                buvid = generate();
                if (store != null) store.put(buvid);
            }
        }
        return buvid;
    }

    private static String generate() {
        SecureRandom random = new SecureRandom();
        StringBuilder sb = new StringBuilder(37);
        sb.append("XY");
        for (int i = 0; i < 35; i++) {
            sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    public static byte[] xorMid(long mid) {
        byte[] midBytes = String.valueOf(mid).getBytes(Charset.forName("UTF-8"));
        byte[] key = EID_KEY.getBytes(Charset.forName("UTF-8"));
        byte[] out = new byte[midBytes.length];
        for (int i = 0; i < midBytes.length; i++) {
            out[i] = (byte) (midBytes[i] ^ key[i % key.length]);
        }
        return out;
    }

    public static String auroraEid(long mid) {
        return android.util.Base64.encodeToString(xorMid(mid),
                android.util.Base64.NO_WRAP);
    }

    public static String uuid() {
        return UUID.randomUUID().toString();
    }

    private DeviceIds() {}
}

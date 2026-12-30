package com.astroptis.bilitv.net.sign;

import java.nio.charset.Charset;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/** Web 端 WBI 签名，见 bilibili-api-collect docs/misc/sign/wbi.md。 */
public final class WbiSigner {
    public static final int[] MIXIN_KEY_ENC_TAB = {
        46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35, 27, 43, 5, 49,
        33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13, 37, 48, 7, 16, 24, 55, 40,
        61, 26, 17, 0, 1, 60, 51, 30, 4, 22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11,
        36, 20, 34, 44, 52
    };

    public static String getMixinKey(String imgKey, String subKey) {
        String raw = imgKey + subKey;
        StringBuilder sb = new StringBuilder(32);
        for (int i = 0; i < MIXIN_KEY_ENC_TAB.length && sb.length() < 32; i++) {
            sb.append(raw.charAt(MIXIN_KEY_ENC_TAB[i]));
        }
        return sb.toString();
    }

    /** 对参数追加 wts 与 w_rid，返回新 map；wts 由调用方传入（秒级时间戳）便于测试。 */
    public static Map<String, String> sign(Map<String, String> params,
                                           String wts, String mixinKey) {
        Map<String, String> filtered = new HashMap<>();
        for (Map.Entry<String, String> e : params.entrySet()) {
            String k = e.getKey().replaceAll("[!'()*]", "");
            filtered.put(k, e.getValue());
        }
        filtered.put("wts", wts);
        TreeMap<String, String> sorted = new TreeMap<>(filtered);
        StringBuilder query = new StringBuilder();
        for (Map.Entry<String, String> e : sorted.entrySet()) {
            if (query.length() > 0) query.append('&');
            query.append(e.getKey()).append('=').append(percentEncode(e.getValue()));
        }
        Map<String, String> out = new HashMap<>(filtered);
        out.put("w_rid", AppSigner.md5Hex(query.append(mixinKey).toString()));
        return out;
    }

    static String percentEncode(String v) {
        StringBuilder sb = new StringBuilder();
        for (byte b : v.getBytes(Charset.forName("UTF-8"))) {
            int c = b & 0xff;
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')
                    || (c >= '0' && c <= '9') || c == '-' || c == '_' || c == '.' || c == '~') {
                sb.append((char) c);
            } else {
                sb.append(String.format("%%%02X", c));
            }
        }
        return sb.toString();
    }

    private WbiSigner() {}
}

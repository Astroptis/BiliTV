package com.astroptis.bilitv.net.sign;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.nio.charset.Charset;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/**
 * APP 签名：加 appkey → 按 key 排序 → url query 序列化 → 拼接 appsec → md5(小写)。
 * 与 bilibili-api-collect docs/misc/sign/APP.md 官方 Demo 一致。
 */
public final class AppSigner {
    public static Map<String, String> sign(Map<String, String> params,
                                           String appkey, String appsec) {
        Map<String, String> all = new HashMap<>(params);
        all.put("appkey", appkey);
        TreeMap<String, String> sorted = new TreeMap<>(all);
        StringBuilder query = new StringBuilder();
        for (Map.Entry<String, String> e : sorted.entrySet()) {
            if (query.length() > 0) query.append('&');
            query.append(encode(e.getKey())).append('=').append(encode(e.getValue()));
        }
        Map<String, String> out = new HashMap<>(all);
        out.put("sign", md5Hex(query.append(appsec).toString()));
        return out;
    }

    private static String encode(String v) {
        try {
            return URLEncoder.encode(v, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new RuntimeException(e);
        }
    }

    public static String md5Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest(input.getBytes(Charset.forName("UTF-8")))) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new RuntimeException(e);
        }
    }

    private AppSigner() {}
}

package com.astroptis.bilitv.api;

import com.astroptis.bilitv.danmaku.DanmakuItem;
import com.astroptis.bilitv.danmaku.DanmakuParser;
import com.astroptis.bilitv.net.ApiClient;
import com.astroptis.bilitv.net.Session;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import okhttp3.FormBody;
import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.Response;

/** 弹幕拉取（XML）与发送。 */
public final class DanmakuApi {
    public static List<DanmakuItem> fetch(long cid) throws IOException {
        // 主接口失败或为空时依次回退：老域名 XML、带 type 参数的主接口
        List<DanmakuItem> items = tryFetch(
                "https://api.bilibili.com/x/v1/dm/list.so?oid=" + cid);
        if (items.isEmpty()) {
            items = tryFetch("https://comment.bilibili.com/" + cid + ".xml");
        }
        if (items.isEmpty()) {
            items = tryFetch("https://api.bilibili.com/x/v1/dm/list.so?oid=" + cid + "&type=1");
        }
        return items;
    }

    private static List<DanmakuItem> tryFetch(String url) {
        try {
            Request req = new Request.Builder().url(url)
                    .header("Referer", "https://www.bilibili.com/")
                    .build();
            byte[] raw;
            try (Response resp = ApiClient.get().newCall(req).execute()) {
                raw = resp.body().bytes();
            }
            String body = decode(raw);
            if (body.startsWith("{")) return new ArrayList<>();
            return DanmakuParser.parse(body);
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    /** list.so 返回 deflate 压缩的 XML（无 Content-Encoding），需手动解压。 */
    static String decode(byte[] raw) {
        if (raw == null || raw.length == 0) return "";
        if (raw[0] == '<') {
            return new String(raw, java.nio.charset.Charset.forName("UTF-8"));
        }
        try {
            return inflate(raw, false);
        } catch (Exception ignored) {
        }
        try {
            return inflate(raw, true);
        } catch (Exception e) {
            return "";
        }
    }

    private static String inflate(byte[] raw, boolean nowrap) throws Exception {
        final int maxBytes = 16 * 1024 * 1024;
        java.util.zip.Inflater inf = new java.util.zip.Inflater(nowrap);
        try {
            inf.setInput(raw);
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream(raw.length * 3);
            byte[] buf = new byte[8192];
            while (!inf.finished()) {
                int n = inf.inflate(buf);
                if (n == 0) {
                    if (inf.needsInput() || inf.needsDictionary()) break;
                    continue;
                }
                int room = maxBytes - bos.size();
                if (room <= 0) break;
                bos.write(buf, 0, Math.min(n, room));
                if (bos.size() >= maxBytes) break;
            }
            return new String(bos.toByteArray(), java.nio.charset.Charset.forName("UTF-8"));
        } finally {
            inf.end();
        }
    }

    public static TaskOutcome send(long cid, String bvid, String text,
                                   long progressMs, int mode) throws IOException {
        FormBody body = new FormBody.Builder()
                .add("type", "1")
                .add("oid", String.valueOf(cid))
                .add("msg", text)
                .add("bvid", bvid)
                .add("progress", String.valueOf(progressMs))
                .add("mode", String.valueOf(mode))
                .add("plat", "1")
                .add("csrf", Session.csrf() == null ? "" : Session.csrf())
                .build();
        Request req = new Request.Builder()
                .url("https://api.bilibili.com/x/v2/dm/post/send")
                .post(body).build();
        String resp;
        try (Response r = ApiClient.get().newCall(req).execute()) {
            resp = r.body().string();
        }
        JsonObject root = JsonParser.parseString(resp).getAsJsonObject();
        int code = root.has("code") ? root.get("code").getAsInt() : -1;
        String msg = root.has("message") ? root.get("message").getAsString() : "";
        return TaskOutcome.of(code, msg);
    }

    private DanmakuApi() {}
}

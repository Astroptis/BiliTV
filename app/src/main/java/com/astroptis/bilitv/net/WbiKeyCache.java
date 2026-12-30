package com.astroptis.bilitv.net;

import com.astroptis.bilitv.net.sign.WbiSigner;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import okhttp3.Request;
import okhttp3.Response;

/** 从 nav 接口取 wbi_img 并缓存 mixin_key，24 小时刷新；失败保留旧值。 */
public final class WbiKeyCache {
    private static volatile String mixinKey;
    private static volatile long fetchedAt;

    public static synchronized String getMixinKeySync() {
        if (mixinKey != null && !mixinKey.isEmpty()
                && System.currentTimeMillis() - fetchedAt < TimeUnit.HOURS.toMillis(24)) {
            return mixinKey;
        }
        try {
            Request req = new Request.Builder()
                    .url("https://api.bilibili.com/x/web-interface/nav")
                    .header("User-Agent", HeaderInterceptor.UA)
                    .header("Referer", "https://www.bilibili.com/")
                    .build();
            try (Response resp = ApiClient.get().newCall(req).execute()) {
                if (!resp.isSuccessful()) return mixinKey == null ? "" : mixinKey;
                String body = resp.body().string();
                JsonObject data = JsonParser.parseString(body).getAsJsonObject()
                        .getAsJsonObject("data");
                String img = data.getAsJsonObject("wbi_img").get("img_url").getAsString();
                String sub = data.getAsJsonObject("wbi_img").get("sub_url").getAsString();
                String imgKey = img.substring(img.lastIndexOf('/') + 1).replace(".png", "");
                String subKey = sub.substring(sub.lastIndexOf('/') + 1).replace(".png", "");
                mixinKey = WbiSigner.getMixinKey(imgKey, subKey);
                fetchedAt = System.currentTimeMillis();
            }
        } catch (IOException | RuntimeException e) {
            // 保留旧值；无旧值返回空串，调用方降级为不带 WBI 的请求
        }
        return mixinKey == null ? "" : mixinKey;
    }

    private WbiKeyCache() {}
}

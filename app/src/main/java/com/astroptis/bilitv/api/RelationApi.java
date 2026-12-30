package com.astroptis.bilitv.api;

import com.astroptis.bilitv.net.ApiClient;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.Response;

/** 关注关系：attribute 0 未关注 / 2 已关注 / 6 互相关注。 */
public final class RelationApi {
    public static int attribute(long fid) throws IOException {
        HttpUrl url = HttpUrl.parse("https://api.bilibili.com/x/relation")
                .newBuilder().addQueryParameter("fid", String.valueOf(fid)).build();
        Request req = new Request.Builder().url(url)
                .header("Referer", "https://space.bilibili.com/" + fid)
                .build();
        String body;
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            body = resp.body().string();
        }
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        if (!root.has("code") || root.get("code").getAsInt() != 0) return 0;
        JsonObject data = root.getAsJsonObject("data");
        if (data == null) return 0;
        return data.has("attribute") ? data.get("attribute").getAsInt() : 0;
    }

    public static String label(int attribute) {
        if (attribute == 6) return "互相关注";
        if (attribute == 2) return "已关注";
        return "关注";
    }

    public static boolean isFollowing(int attribute) {
        return attribute == 2 || attribute == 6;
    }

    private RelationApi() {}
}

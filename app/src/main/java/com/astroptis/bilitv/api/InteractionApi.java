package com.astroptis.bilitv.api;

import com.astroptis.bilitv.net.ApiClient;
import com.astroptis.bilitv.net.Session;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import okhttp3.FormBody;
import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.Response;

/** 点赞 / 投币 / 收藏 / 稍后再看。全部为 web 域，依赖 Cookie + csrf。 */
public final class InteractionApi {
    public static TaskOutcome like(long aid, boolean on) throws IOException {
        Map<String, String> p = new HashMap<>();
        p.put("aid", String.valueOf(aid));
        p.put("like", on ? "1" : "2");
        return toOutcome(postForm("https://api.bilibili.com/x/web-interface/archive/like", p));
    }

    public static TaskOutcome coin(String bvid, int multiply, boolean selectLike)
            throws IOException {
        return TaskApi.coinAdd(bvid, multiply, selectLike);
    }

    public static TaskOutcome addToView(long aid) throws IOException {
        Map<String, String> p = new HashMap<>();
        p.put("aid", String.valueOf(aid));
        return toOutcome(postForm("https://api.bilibili.com/x/v2/history/toview/add", p));
    }

    /** 从稍后再看移除。 */
    public static TaskOutcome removeFromView(long aid) throws IOException {
        Map<String, String> p = new HashMap<>();
        p.put("aid", String.valueOf(aid));
        return toOutcome(postForm("https://api.bilibili.com/x/v2/history/toview/del", p));
    }

    /** 收藏夹条目。 */
    public static final class Folder {
        public long id;
        public String title;
        public int count;
        /** 视频是否已在这个收藏夹里（仅当传入 rid 时接口会返回）。 */
        public boolean contains;
    }

    /** 取默认收藏夹（第一个），失败返回 0。 */
    public static long defaultFavFolder(long mid) throws IOException {
        HttpUrl url = HttpUrl.parse("https://api.bilibili.com/x/v3/fav/folder/created/list-all")
                .newBuilder().addQueryParameter("up_mid", String.valueOf(mid)).build();
        JsonObject root = getJson(url);
        if (root.get("code").getAsInt() != 0) return 0;
        JsonObject data = root.getAsJsonObject("data");
        if (data == null || !data.has("list") || data.getAsJsonArray("list").size() == 0) return 0;
        return data.getAsJsonArray("list").get(0).getAsJsonObject().get("id").getAsLong();
    }

    /**
     * 取用户的全部收藏夹（用于收藏时选择）。
     *
     * @param rid 视频 aid；传了的话每个收藏夹会带 fav_state，表示该视频是否已在这个夹里
     */
    public static java.util.List<Folder> folders(long mid, long rid) throws IOException {
        HttpUrl.Builder ub = HttpUrl.parse(
                        "https://api.bilibili.com/x/v3/fav/folder/created/list-all")
                .newBuilder().addQueryParameter("up_mid", String.valueOf(mid));
        if (rid > 0) {
            ub.addQueryParameter("rid", String.valueOf(rid));
            ub.addQueryParameter("type", "2");
        }
        JsonObject root = getJson(ub.build());
        int code = root.has("code") ? root.get("code").getAsInt() : -1;
        if (code != 0) {
            throw new IOException("folders code=" + code + " "
                    + (root.has("message") ? root.get("message").getAsString() : ""));
        }
        java.util.List<Folder> out = new java.util.ArrayList<>();
        JsonObject data = root.getAsJsonObject("data");
        if (data != null && data.has("list") && data.get("list").isJsonArray()) {
            com.google.gson.JsonArray arr = data.getAsJsonArray("list");
            for (int i = 0; i < arr.size(); i++) {
                JsonObject o = arr.get(i).getAsJsonObject();
                Folder f = new Folder();
                f.id = o.has("id") ? o.get("id").getAsLong() : 0;
                f.title = o.has("title") ? o.get("title").getAsString() : "收藏夹";
                f.count = o.has("media_count") ? o.get("media_count").getAsInt() : 0;
                f.contains = o.has("fav_state") && o.get("fav_state").getAsInt() == 1;
                if (f.id > 0) out.add(f);
            }
        }
        return out;
    }

    public static TaskOutcome favorite(long aid, long folderId) throws IOException {
        Map<String, String> p = new HashMap<>();
        p.put("rid", String.valueOf(aid));
        p.put("type", "2");
        p.put("add_media_ids", String.valueOf(folderId));
        return toOutcome(postForm("https://api.bilibili.com/x/v3/fav/resource/deal", p));
    }

    /** 取消收藏（同一接口，用 del_media_ids）。 */
    public static TaskOutcome unfavorite(long aid, long folderId) throws IOException {
        Map<String, String> p = new HashMap<>();
        p.put("rid", String.valueOf(aid));
        p.put("type", "2");
        p.put("del_media_ids", String.valueOf(folderId));
        return toOutcome(postForm("https://api.bilibili.com/x/v3/fav/resource/deal", p));
    }

    private static JsonObject getJson(HttpUrl url) throws IOException {
        Request req = new Request.Builder().url(url).get().build();
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            return JsonParser.parseString(resp.body().string()).getAsJsonObject();
        }
    }

    private static JsonObject postForm(String url, Map<String, String> extra) throws IOException {
        FormBody.Builder fb = new FormBody.Builder();
        fb.add("csrf", Session.csrf() == null ? "" : Session.csrf());
        for (Map.Entry<String, String> e : extra.entrySet()) {
            fb.add(e.getKey(), e.getValue());
        }
        Request req = new Request.Builder().url(url).post(fb.build()).build();
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            return JsonParser.parseString(resp.body().string()).getAsJsonObject();
        }
    }

    private static TaskOutcome toOutcome(JsonObject root) {
        int code = root.has("code") ? root.get("code").getAsInt() : -1;
        String msg = root.has("message") ? root.get("message").getAsString() : "";
        return TaskOutcome.of(code, msg);
    }

    private InteractionApi() {}
}

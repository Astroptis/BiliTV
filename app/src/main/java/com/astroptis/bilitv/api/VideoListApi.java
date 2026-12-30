package com.astroptis.bilitv.api;

import com.astroptis.bilitv.net.ApiClient;
import com.astroptis.bilitv.net.HeaderInterceptor;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.Response;

/** 历史 / 收藏 / 稍后再看 列表。 */
public final class VideoListApi {
    private static long cursorMax;
    private static long cursorViewAt;
    private static int cursorPage;

    public static List<FeedCard> history(int page) throws IOException {
        if (page <= 1 || page != cursorPage + 1) {
            cursorMax = 0;
            cursorViewAt = 0;
        }
        try {
            List<FeedCard> out = historyCursor();
            cursorPage = page;
            return out;
        } catch (IOException e) {
            cursorPage = 0;
            cursorMax = 0;
            cursorViewAt = 0;
            return historyLegacy(page);
        }
    }

    /** 新历史接口（游标分页），支持番剧历史（business=pgc）。 */
    private static List<FeedCard> historyCursor() throws IOException {
        HttpUrl url = HttpUrl.parse(
                        "https://api.bilibili.com/x/web-interface/history/cursor")
                .newBuilder()
                .addQueryParameter("max", String.valueOf(cursorMax))
                .addQueryParameter("view_at", String.valueOf(cursorViewAt))
                .addQueryParameter("business", "")
                .build();
        JsonObject root = get(url, "历史");
        JsonArray list = arrayOf(root, "data", "list");
        List<FeedCard> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            JsonElement el = list.get(i);
            if (!el.isJsonObject()) continue;
            JsonObject o = el.getAsJsonObject();
            FeedCard c = new FeedCard();
            c.title = str(o, "title");
            c.pic = str(o, "cover");
            c.ownerName = str(o, "author_name");
            c.duration = (int) num(o, "duration");
            String business = "";
            if (o.has("history") && o.get("history").isJsonObject()) {
                JsonObject h = o.getAsJsonObject("history");
                c.bvid = str(h, "bvid");
                c.cid = num(h, "cid");
                business = str(h, "business");
                if ("pgc".equals(business)) {
                    c.epId = num(h, "oid");
                } else {
                    c.aid = num(h, "oid");
                }
            }
            if ("pgc".equals(business) && c.epId > 0) {
                out.add(c);
            } else if (c.bvid.startsWith("BV")) {
                out.add(c);
            }
        }
        if (root.has("data") && root.get("data").isJsonObject()) {
            JsonObject data = root.getAsJsonObject("data");
            if (data.has("cursor") && data.get("cursor").isJsonObject()) {
                JsonObject cursor = data.getAsJsonObject("cursor");
                cursorMax = num(cursor, "max");
                cursorViewAt = num(cursor, "view_at");
            }
        }
        return out;
    }

    private static List<FeedCard> historyLegacy(int page) throws IOException {
        HttpUrl url = HttpUrl.parse("https://api.bilibili.com/x/v2/history")
                .newBuilder()
                .addQueryParameter("pn", String.valueOf(page))
                .addQueryParameter("ps", "20")
                .build();
        JsonObject root = get(url, "历史");
        JsonArray list = arrayOf(root, "data", "list");
        List<FeedCard> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            JsonElement el = list.get(i);
            if (!el.isJsonObject()) continue;
            JsonObject o = el.getAsJsonObject();
            FeedCard c = new FeedCard();
            c.bvid = str(o, "bvid");
            c.aid = num(o, "aid");
            c.cid = num(o, "cid");
            c.title = str(o, "title");
            c.pic = firstNonEmpty(str(o, "cover"), str(o, "pic"));
            c.ownerName = firstNonEmpty(str(o, "author_name"), str(o, "author"));
            c.ownerFace = str(o, "face");
            c.duration = (int) num(o, "duration");
            if (c.bvid.startsWith("BV")) out.add(c);
        }
        return out;
    }

    public static List<FeedCard> toView(int page) throws IOException {
        HttpUrl url = HttpUrl.parse("https://api.bilibili.com/x/v2/history/toview")
                .newBuilder()
                .addQueryParameter("pn", String.valueOf(page))
                .addQueryParameter("ps", "20")
                .build();
        JsonObject root = get(url, "稍后再看");
        JsonArray list = arrayOf(root, "data", "list");
        List<FeedCard> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            JsonElement el = list.get(i);
            if (!el.isJsonObject()) continue;
            JsonObject o = el.getAsJsonObject();
            FeedCard c = new FeedCard();
            c.bvid = str(o, "bvid");
            c.aid = num(o, "aid");
            c.cid = num(o, "cid");
            c.title = str(o, "title");
            c.pic = str(o, "pic");
            if (o.has("owner") && o.get("owner").isJsonObject()) {
                JsonObject owner = o.getAsJsonObject("owner");
                c.ownerName = str(owner, "name");
                c.ownerFace = str(owner, "face");
            }
            c.duration = (int) num(o, "duration");
            if (c.bvid.startsWith("BV")) out.add(c);
        }
        return out;
    }

    public static List<FeedCard> favorites(long folderId, int page) throws IOException {
        HttpUrl url = HttpUrl.parse("https://api.bilibili.com/x/v3/fav/resource/list")
                .newBuilder()
                .addQueryParameter("media_id", String.valueOf(folderId))
                .addQueryParameter("pn", String.valueOf(page))
                .addQueryParameter("ps", "20")
                .addQueryParameter("platform", "web")
                .build();
        JsonObject root = get(url, "收藏");
        JsonArray list = arrayOf(root, "data", "medias");
        List<FeedCard> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            JsonElement el = list.get(i);
            if (!el.isJsonObject()) continue;
            JsonObject o = el.getAsJsonObject();
            FeedCard c = new FeedCard();
            c.bvid = str(o, "bvid");
            c.aid = num(o, "id");
            c.title = str(o, "title");
            c.pic = str(o, "cover");
            if (o.has("upper") && o.get("upper").isJsonObject()) {
                JsonObject upper = o.getAsJsonObject("upper");
                c.ownerName = str(upper, "name");
                c.ownerFace = str(upper, "face");
            }
            c.duration = (int) num(o, "duration");
            if (c.bvid.startsWith("BV")) out.add(c);
        }
        return out;
    }

    private static JsonObject get(HttpUrl url, String what) throws IOException {
        Request req = new Request.Builder().url(url)
                .header(HeaderInterceptor.MARK_WBI, "1")
                .header("Referer", "https://www.bilibili.com/")
                .build();
        String body;
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            body = resp.body().string();
        }
        JsonObject root;
        try {
            root = JsonParser.parseString(body).getAsJsonObject();
        } catch (RuntimeException e) {
            throw new IOException(what + "接口返回异常（可能触发风控，请稍后重试）");
        }
        int code = root.has("code") ? root.get("code").getAsInt() : -1;
        if (code != 0) {
            String msg = root.has("message") ? root.get("message").getAsString() : "";
            if (code == -101) throw new IOException("账号未登录");
            throw new IOException(what + " code=" + code + " " + msg);
        }
        return root;
    }

    private static JsonArray arrayOf(JsonObject root, String obj, String arr) {
        if (root == null || !root.has(obj) || !root.get(obj).isJsonObject()) return new JsonArray();
        JsonObject data = root.getAsJsonObject(obj);
        if (!data.has(arr) || !data.get(arr).isJsonArray()) return new JsonArray();
        return data.getAsJsonArray(arr);
    }

    private static String str(JsonObject o, String key) {
        if (o == null || !o.has(key) || o.get(key).isJsonNull()) return "";
        try {
            return o.get(key).getAsString();
        } catch (RuntimeException e) {
            return "";
        }
    }

    private static long num(JsonObject o, String key) {
        if (o == null || !o.has(key) || o.get(key).isJsonNull()) return 0;
        try {
            return o.get(key).getAsLong();
        } catch (RuntimeException e) {
            return 0;
        }
    }

    private static String firstNonEmpty(String a, String b) {
        return a == null || a.isEmpty() ? (b == null ? "" : b) : a;
    }

    private VideoListApi() {}
}

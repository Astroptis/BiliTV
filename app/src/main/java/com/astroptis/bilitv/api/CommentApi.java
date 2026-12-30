package com.astroptis.bilitv.api;

import com.astroptis.bilitv.net.ApiClient;
import com.astroptis.bilitv.net.HeaderInterceptor;
import com.astroptis.bilitv.net.Session;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.List;
import okhttp3.FormBody;
import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.Response;

/** 评论：WBI 主楼列表 + 楼中楼回复 + 发布。 */
public final class CommentApi {
    public static final class Comment {
        public long rpid;
        public long mid;
        public String uname;
        public String message;
        public int like;
        public long ctime;
        /** 该评论下的回复数（0 表示没有回复）。 */
        public int rcount;
        /** 楼中楼里被回复的人（主楼为空）。 */
        public String replyTo;
    }

    public static final class Page {
        public final List<Comment> comments = new ArrayList<>();
        public String nextOffset = "";
        /** 楼中楼：总回复数；主楼列表不用。 */
        public int total;
        /** 楼中楼：是否已经没有下一页。 */
        public boolean end;
    }

    public static Page list(long aid, String offset) throws IOException {
        String pagination = "{\"offset\":\"" + (offset == null ? "" : offset) + "\"}";
        HttpUrl url = HttpUrl.parse("https://api.bilibili.com/x/v2/reply/wbi/main")
                .newBuilder()
                .addQueryParameter("oid", String.valueOf(aid))
                .addQueryParameter("type", "1")
                .addQueryParameter("mode", "3")
                .addQueryParameter("plat", "1")
                .addQueryParameter("pagination_str", pagination)
                .build();
        Request req = new Request.Builder().url(url)
                .header(HeaderInterceptor.MARK_WBI, "1")
                .build();
        String body;
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            body = resp.body().string();
        }
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        if (root.get("code").getAsInt() != 0) {
            throw new IOException("reply code=" + root.get("code")
                    + " msg=" + (root.has("message") ? root.get("message") : ""));
        }
        Page page = new Page();
        JsonObject data = root.getAsJsonObject("data");
        if (data.has("replies") && data.get("replies").isJsonArray()) {
            JsonArray arr = data.getAsJsonArray("replies");
            for (int i = 0; i < arr.size(); i++) {
                page.comments.add(parse(arr.get(i).getAsJsonObject()));
            }
        }
        if (data.has("cursor") && data.get("cursor").isJsonObject()) {
            JsonObject cursor = data.getAsJsonObject("cursor");
            if (cursor.has("pagination_reply")
                    && cursor.get("pagination_reply").isJsonObject()) {
                JsonObject pr = cursor.getAsJsonObject("pagination_reply");
                if (pr.has("next_offset")) page.nextOffset = pr.get("next_offset").getAsString();
            }
            if (cursor.has("is_end") && cursor.get("is_end").getAsBoolean()) {
                page.nextOffset = "";
            }
        }
        return page;
    }

    /**
     * 楼中楼：某个主楼评论下的回复列表。
     *
     * @param oid     视频 aid（番剧为 epId）
     * @param rootRpid 主楼评论的 rpid
     * @param pn      页码，从 1 开始
     */
    public static Page replies(long oid, long rootRpid, int pn) throws IOException {
        HttpUrl url = HttpUrl.parse("https://api.bilibili.com/x/v2/reply/reply")
                .newBuilder()
                .addQueryParameter("oid", String.valueOf(oid))
                .addQueryParameter("type", "1")
                .addQueryParameter("root", String.valueOf(rootRpid))
                .addQueryParameter("ps", "20")
                .addQueryParameter("pn", String.valueOf(Math.max(1, pn)))
                .addQueryParameter("plat", "1")
                .build();
        Request req = new Request.Builder().url(url).build();
        String body;
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            body = resp.body().string();
        }
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        int code = root.has("code") ? root.get("code").getAsInt() : -1;
        if (code != 0) {
            throw new IOException("reply/reply code=" + code
                    + " msg=" + (root.has("message") ? root.get("message") : ""));
        }
        Page page = new Page();
        JsonObject data = root.getAsJsonObject("data");
        if (data != null && data.has("replies") && data.get("replies").isJsonArray()) {
            JsonArray arr = data.getAsJsonArray("replies");
            for (int i = 0; i < arr.size(); i++) {
                page.comments.add(parse(arr.get(i).getAsJsonObject()));
            }
        }
        if (data != null && data.has("page") && data.get("page").isJsonObject()) {
            JsonObject p = data.getAsJsonObject("page");
            page.total = p.has("count") ? p.get("count").getAsInt() : 0;
            int num = p.has("num") ? p.get("num").getAsInt() : pn;
            int size = p.has("size") ? p.get("size").getAsInt() : 20;
            page.end = num * size >= page.total;
        } else {
            page.end = page.comments.isEmpty();
        }
        android.util.Log.i("BiliTV", "reply replies root=" + rootRpid + " pn=" + pn
                + " got=" + page.comments.size() + " total=" + page.total
                + " end=" + page.end);
        return page;
    }

    private static Comment parse(JsonObject o) {
        Comment c = new Comment();
        c.rpid = o.has("rpid") ? o.get("rpid").getAsLong() : 0;
        c.like = o.has("like") ? o.get("like").getAsInt() : 0;
        c.ctime = o.has("ctime") ? o.get("ctime").getAsLong() : 0;
        c.rcount = o.has("rcount") ? o.get("rcount").getAsInt() : 0;
        if (o.has("member") && o.get("member").isJsonObject()) {
            JsonObject m = o.getAsJsonObject("member");
            c.uname = m.has("uname") ? m.get("uname").getAsString() : "";
            c.mid = m.has("mid") ? m.get("mid").getAsLong() : 0;
        }
        if (o.has("content") && o.get("content").isJsonObject()) {
            JsonObject ct = o.getAsJsonObject("content");
            c.message = ct.has("message") ? ct.get("message").getAsString() : "";
        }
        // 楼中楼的「回复 @某人」结构在不同接口版本里不一致，
        // 这里不做猜测，界面上只显示回复者昵称，避免显示错误的被回复人。
        return c;
    }

    /** 在主楼评论下回复（楼中楼）。root/parent 都填主楼 rpid。 */
    public static TaskOutcome addReply(long aid, long rootRpid, String message) throws IOException {
        return addReply(aid, rootRpid, rootRpid, message);
    }

    /**
     * 楼中楼回复指定的人：parent 填被回复的那条子评论 rpid，
     * 这样对方会收到「某某回复了你」的提醒。
     */
    public static TaskOutcome addReply(long aid, long rootRpid, long parentRpid, String message)
            throws IOException {
        FormBody body = new FormBody.Builder()
                .add("oid", String.valueOf(aid))
                .add("type", "1")
                .add("root", String.valueOf(rootRpid))
                .add("parent", String.valueOf(parentRpid))
                .add("message", message)
                .add("plat", "1")
                .add("csrf", Session.csrf() == null ? "" : Session.csrf())
                .build();
        Request req = new Request.Builder()
                .url("https://api.bilibili.com/x/v2/reply/add")
                .post(body).build();
        String resp;
        try (Response r = ApiClient.get().newCall(req).execute()) {
            resp = r.body().string();
        }
        JsonObject root = JsonParser.parseString(resp).getAsJsonObject();
        int code = root.has("code") ? root.get("code").getAsInt() : -1;
        String msg = root.has("message") ? root.get("message").getAsString() : "";
        android.util.Log.i("BiliTV", "reply add root=" + rootRpid + " parent=" + parentRpid
                + " -> code=" + code + " " + msg);
        return TaskOutcome.of(code, msg);
    }

    public static TaskOutcome add(long aid, String message) throws IOException {
        FormBody body = new FormBody.Builder()
                .add("oid", String.valueOf(aid))
                .add("type", "1")
                .add("message", message)
                .add("plat", "1")
                .add("csrf", Session.csrf() == null ? "" : Session.csrf())
                .build();
        Request req = new Request.Builder()
                .url("https://api.bilibili.com/x/v2/reply/add")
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

    private CommentApi() {}
}

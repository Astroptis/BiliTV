package com.astroptis.bilitv.api;

import com.astroptis.bilitv.net.ApiClient;
import com.astroptis.bilitv.net.DeviceIds;
import com.astroptis.bilitv.net.Session;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import okhttp3.FormBody;
import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.Response;

/**
 * 站内私信分享。
 * 设计原定 gRPC SendMsg(msg_type=7)，但本机无法获取 im.proto 字段定义，
 * 因此改为 web_im send_msg 先尝试 msg_type=7 卡片，失败自动回退 msg_type=1 文本+链接。
 */
public final class ImApi {
    public static final class Friend {
        public long mid;
        public String uname;
        public String face;
        public int attribute;

        public boolean isMutual() { return attribute == 6; }
    }

    /**
     * 关注列表。
     *
     * 这个接口对请求「身份」很敏感：带 access_key + app 签名、纯 cookie、WBI 签名
     * 三种方式的通过率不同，所以按顺序试，哪次成功用哪次（失败原因都会打进日志）。
     */
    public static List<Friend> followings(long mid, int page) throws IOException {
        HttpUrl url = HttpUrl.parse("https://api.bilibili.com/x/relation/followings")
                .newBuilder()
                .addQueryParameter("vmid", String.valueOf(mid))
                .addQueryParameter("pn", String.valueOf(page))
                .addQueryParameter("ps", "20")
                .addQueryParameter("order", "desc")
                .build();
        IOException last = null;
        for (String mode : new String[]{"default", "web", "wbi"}) {
            try {
                return fetchFollowings(url, mode);
            } catch (IOException e) {
                last = e;
                android.util.Log.i("BiliTV", "followings mode=" + mode
                        + " failed: " + e.getMessage());
            }
        }
        throw last == null ? new IOException("followings 全部方式失败") : last;
    }

    private static List<Friend> fetchFollowings(HttpUrl url, String mode) throws IOException {
        Request.Builder rb = new Request.Builder().url(url).get();
        if ("web".equals(mode)) {
            // 纯 cookie（不带 access_key / app 参数）
            rb.header(com.astroptis.bilitv.net.HeaderInterceptor.MARK_NO_APP_PARAMS, "1");
        } else if ("wbi".equals(mode)) {
            rb.header(com.astroptis.bilitv.net.HeaderInterceptor.MARK_WBI, "1");
        }
        String body;
        try (Response resp = ApiClient.get().newCall(rb.build()).execute()) {
            body = resp.body().string();
        }
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        if (root.get("code").getAsInt() != 0) {
            throw new IOException("followings code=" + root.get("code")
                    + " msg=" + (root.has("message") ? root.get("message") : ""));
        }
        List<Friend> out = new ArrayList<>();
        JsonObject data = root.getAsJsonObject("data");
        if (data != null && data.has("list") && data.get("list").isJsonArray()) {
            JsonArray arr = data.getAsJsonArray("list");
            for (int i = 0; i < arr.size(); i++) {
                JsonObject o = arr.get(i).getAsJsonObject();
                Friend f = new Friend();
                f.mid = o.get("mid").getAsLong();
                f.uname = o.has("uname") ? o.get("uname").getAsString() : "";
                f.face = o.has("face") ? o.get("face").getAsString() : "";
                f.attribute = o.has("attribute") ? o.get("attribute").getAsInt() : 0;
                out.add(f);
            }
        }
        return out;
    }

    /**
     * 分享视频：发**分享卡片**（msg_type=7），和官方 App 一致；失败才回退文本+链接。
     *
     * 卡片 content 的结构在不同版本上不一致，这里按「最常见 → 备选」依次尝试，
     * 命中即停（每次都会真的发一条，所以只在确实需要时逐个试）。
     */
    public static TaskOutcome shareVideo(FeedCard card, long receiverMid, long selfMid)
            throws IOException {
        String thumb = esc(card.pic);
        String title = esc(card.title);
        String author = esc(card.ownerName);

        String[] payloads = new String[] {
                // A: 官方结构（source=bilibili，type=8 视频）
                "{\"id\":" + card.aid + ",\"rid\":" + card.aid + ",\"type\":8"
                        + ",\"source\":\"bilibili\""
                        + ",\"title\":\"" + title + "\",\"headline\":\"" + title + "\""
                        + ",\"thumb\":\"" + thumb + "\""
                        + ",\"author\":\"" + author + "\",\"author_id\":" + card.ownerMid
                        + ",\"from\":0}",
                // B: 额外带 bvid
                "{\"id\":" + card.aid + ",\"rid\":" + card.aid + ",\"type\":8"
                        + ",\"source\":\"bilibili\",\"bvid\":\"" + esc(card.bvid) + "\""
                        + ",\"title\":\"" + title + "\",\"headline\":\"" + title + "\""
                        + ",\"thumb\":\"" + thumb + "\""
                        + ",\"author\":\"" + author + "\",\"author_id\":" + card.ownerMid
                        + ",\"from\":0}",
                // C: id/rid 用字符串、desc 代替 headline
                "{\"id\":\"" + card.aid + "\",\"rid\":\"" + card.aid + "\",\"type\":8"
                        + ",\"source\":\"bilibili\""
                        + ",\"title\":\"" + title + "\",\"desc\":\"" + title + "\""
                        + ",\"thumb\":\"" + thumb + "\""
                        + ",\"author\":\"" + author + "\",\"author_id\":\"" + card.ownerMid + "\"}"
        };
        String[] names = {"A", "B", "C"};

        for (int i = 0; i < payloads.length; i++) {
            try {
                Send s = send(selfMid, receiverMid, 7, payloads[i]);
                android.util.Log.i("BiliTV", "share card " + names[i]
                        + " msg_type=7 -> code=" + s.code + " " + s.outcome.message);
                if (s.outcome.isSuccessLike()) {
                    return new TaskOutcome(TaskOutcome.Kind.OK, "已以视频卡片发送");
                }
                if (!shouldFallbackToText(s.code)) return s.outcome;
            } catch (IOException e) {
                android.util.Log.i("BiliTV", "share card " + names[i] + " failed: " + e.getMessage());
            }
        }

        // web 私信接口不接受 msg_type=7（三种卡片结构都返回 -400），
        // 退而求其次：**只发 BV 链接本身**（不带「分享视频：」前缀），
        // B 站客户端会把它自动解析成视频卡片。
        String text = "https://www.bilibili.com/video/" + card.bvid;
        TaskOutcome textResult = send(selfMid, receiverMid, 1,
                "{\"content\":\"" + esc(text) + "\"}").outcome;
        android.util.Log.i("BiliTV", "share text(url only) -> " + textResult.kind
                + " " + textResult.message);
        if (textResult.isSuccessLike()) {
            return new TaskOutcome(TaskOutcome.Kind.OK, "已发送视频链接（客户端会自动展开）");
        }
        return textResult;
    }

    /** 卡片消息失败后是否值得回退为文本：参数/内容类错误重试也不会成功。 */
    static boolean shouldFallbackToText(int code) {
        switch (code) {
            case 21046: case 21047: case 25003: case 25005: case 21015:
                return false;
            default:
                return true;
        }
    }

    public static TaskOutcome shareAdd(long aid, String bvid) throws IOException {
        return TaskApi.shareAdd(aid, bvid);
    }

    private static final class Send {
        final int code;
        final TaskOutcome outcome;
        Send(int code, TaskOutcome outcome) { this.code = code; this.outcome = outcome; }
    }

    private static Send send(long senderUid, long receiverId, int msgType, String content)
            throws IOException {
        FormBody.Builder fb = new FormBody.Builder()
                .add("msg[sender_uid]", String.valueOf(senderUid))
                .add("msg[receiver_id]", String.valueOf(receiverId))
                .add("msg[receiver_type]", "1")
                .add("msg[msg_type]", String.valueOf(msgType))
                .add("msg[msg_status]", "0")
                .add("msg[content]", content)
                .add("msg[timestamp]", String.valueOf(System.currentTimeMillis()))
                .add("msg[new_face_version]", "1")
                .add("msg[dev_id]", DeviceIds.uuid())
                .add("csrf", Session.csrf() == null ? "" : Session.csrf())
                .add("csrf_token", Session.csrf() == null ? "" : Session.csrf())
                .add("platform", "web");
        Request req = new Request.Builder()
                .url("https://api.vc.bilibili.com/web_im/v1/web_im/send_msg")
                .post(fb.build()).build();
        String body;
        try (Response resp = ApiClient.get().newCall(req).execute()) {
            body = resp.body().string();
        }
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        int code = root.has("code") ? root.get("code").getAsInt() : -1;
        String msg = root.has("message") ? root.get("message").getAsString() : "";
        return new Send(code, TaskOutcome.of(code, msg));
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\n", "\\n").replace("\r", "");
    }

    private ImApi() {}
}

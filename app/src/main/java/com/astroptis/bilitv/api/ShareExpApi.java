package com.astroptis.bilitv.api;

import android.content.Context;
import android.content.SharedPreferences;
import com.astroptis.bilitv.net.ApiClient;
import com.astroptis.bilitv.net.HeaderInterceptor;
import com.astroptis.bilitv.net.Session;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import okhttp3.FormBody;
import okhttp3.Request;
import okhttp3.Response;

/**
 * 分享领经验（每日任务）。
 *
 * 事实：网页版 `x/web-interface/share/add` 只累加分享数，**不计入**每日分享经验任务，
 * 所以「显示成功但经验没涨」。App 端分享究竟打在哪个接口上，不同版本不一致，
 * 因此这里维护一份候选清单，逐个请求并记录服务端返回码：
 * - 任务未完成时：命中真正计入的接口会立刻从 exp/reward 的 share 标记或经验值变化看出来
 * - 任务已完成时：仍然探测一遍，把各接口的返回码返回给界面显示，便于确认哪个是「真接口」
 * 探测结果会记住首个 code=0 的候选，下次优先用它。
 */
public final class ShareExpApi {
    private static final String PREF = "share_exp";
    private static final String KEY_PREFERRED = "preferred";

    /** 候选：label / url / 是否 app 签名 / 额外参数。 */
    private static final class Candidate {
        final String label;
        final String url;
        final boolean appSign;
        final boolean channel;
        final boolean session;
        Candidate(String label, String url, boolean appSign, boolean channel, boolean session) {
            this.label = label;
            this.url = url;
            this.appSign = appSign;
            this.channel = channel;
            this.session = session;
        }
    }

    private static final String API = "https://api.bilibili.com";
    private static final List<Candidate> CANDIDATES = new ArrayList<>();
    static {
        // 新版 App：带渠道 + 分享会话 id + 来源
        CANDIDATES.add(new Candidate("api+channel+session",
                API + "/x/web-interface/share/add", true, true, true));
        CANDIDATES.add(new Candidate("api+channel",
                API + "/x/web-interface/share/add", true, true, false));
        CANDIDATES.add(new Candidate("api-x-share",
                API + "/x/share/add", true, true, false));
        CANDIDATES.add(new Candidate("app-v2-share",
                "https://app.bilibili.com/x/v2/share/add", true, true, true));
        CANDIDATES.add(new Candidate("api-v2-share",
                API + "/x/v2/share/add", true, true, true));
        CANDIDATES.add(new Candidate("web-cookie",
                API + "/x/web-interface/share/add", false, false, false));
    }

    public static final class Result {
        public String endpoint = "";
        public long expBefore = -1;
        public long expAfter = -1;
        public boolean shareTaskBefore;
        public boolean shareTaskAfter;
        public boolean granted;
        public boolean alreadyToday;
        /** 每个候选一行：label -> code/msg */
        public final List<String> probeLog = new ArrayList<>();

        public String describe() {
            if (granted) {
                long delta = expAfter - expBefore;
                return "已发放" + (delta > 0 ? " +" + delta : "") + " 经验";
            }
            if (alreadyToday) {
                return "今日已领过（探测结果见日志）";
            }
            return "未计入，探测结果：" + joinProbe();
        }

        public String joinProbe() {
            StringBuilder sb = new StringBuilder();
            for (String s : probeLog) {
                if (sb.length() > 0) sb.append("；");
                sb.append(s);
            }
            return sb.toString();
        }
    }

    /** 尝试领取并核对；任务已完成时只做探测（不会重复加经验）。 */
    public static Result claim(Context ctx, long aid, String bvid) {
        Result r = new Result();
        readBaseline(r);
        if (r.expBefore < 0) {
            r.probeLog.add("无法读取经验值（可能未登录）");
            return r;
        }
        r.alreadyToday = r.shareTaskBefore;

        int preferred = preferred(ctx);
        List<Candidate> order = new ArrayList<>(CANDIDATES);
        if (preferred >= 0 && preferred < order.size()) {
            Candidate c = order.remove(preferred);
            order.add(0, c);
        }

        for (int i = 0; i < order.size(); i++) {
            Candidate c = order.get(i);
            String code = tryOne(r, c, aid, bvid);
            r.probeLog.add(c.label + "=" + code);
            if (!r.alreadyToday && r.granted) {
                savePreferred(ctx, CANDIDATES.indexOf(c));
                return r;
            }
        }
        return r;
    }

    /** 执行一次候选请求，返回 "0"/"-400 请求错误" 这样的可读结果。 */
    private static String tryOne(Result r, Candidate c, long aid, String bvid) {
        Map<String, String> p = new HashMap<>();
        if (aid > 0) p.put("aid", String.valueOf(aid));
        if (bvid != null && !bvid.isEmpty()) p.put("bvid", bvid);
        if (c.channel) p.put("share_channel", "COPY");
        if (c.session) p.put("share_session_id", java.util.UUID.randomUUID().toString());
        p.put("share_origin", "video_detail");
        try {
            FormBody.Builder fb = new FormBody.Builder();
            fb.add("csrf", Session.csrf() == null ? "" : Session.csrf());
            for (Map.Entry<String, String> e : p.entrySet()) fb.add(e.getKey(), e.getValue());
            Request.Builder rb = new Request.Builder().url(c.url).post(fb.build());
            if (c.appSign) rb.header(HeaderInterceptor.MARK_APP_SIGN_TV, "1");
            String body;
            try (Response resp = ApiClient.get().newCall(rb.build()).execute()) {
                body = resp.body().string();
            }
            JsonObject root = parseLenient(body);
            int code = root.has("code") ? root.get("code").getAsInt() : -1;
            String msg = root.has("message") ? root.get("message").getAsString() : "";
            android.util.Log.i("BiliTV", "share exp probe " + c.label
                    + " -> code=" + code + " msg=" + msg);

            if (code == 0 && !r.alreadyToday) {
                // 只有任务未完成时才校验是否真的到账
                readAfter(r);
                if ((!r.shareTaskBefore && r.shareTaskAfter)
                        || (r.expBefore >= 0 && r.expAfter > r.expBefore)) {
                    r.granted = true;
                    r.endpoint = c.label;
                }
            }
            return code == 0 ? "0" : (code + (msg.isEmpty() ? "" : " " + msg));
        } catch (Exception e) {
            String m = e.getMessage() == null ? "网络错误" : e.getMessage();
            android.util.Log.i("BiliTV", "share exp probe " + c.label + " failed: " + m);
            return "异常 " + m;
        }
    }

    /** 容错解析：候选接口有些会返回 HTML/非 JSON（例如 404 页面）。 */
    private static JsonObject parseLenient(String body) {
        String text = body == null ? "" : body.trim();
        if (!text.isEmpty() && text.charAt(0) == '\u001f') text = text.substring(1);
        try {
            com.google.gson.stream.JsonReader reader =
                    new com.google.gson.stream.JsonReader(new java.io.StringReader(text));
            reader.setLenient(true);
            return new com.google.gson.JsonParser().parse(reader).getAsJsonObject();
        } catch (Exception e) {
            JsonObject o = new JsonObject();
            o.addProperty("code", -1);
            o.addProperty("message", "非 JSON");
            return o;
        }
    }

    private static int preferred(Context ctx) {
        return prefs(ctx).getInt(KEY_PREFERRED, -1);
    }

    private static void savePreferred(Context ctx, int index) {
        if (index < 0) return;
        prefs(ctx).edit().putInt(KEY_PREFERRED, index).apply();
    }

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getApplicationContext()
                .getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    private static void readBaseline(Result r) {
        try {
            TaskApi.ExpStatus st = new TaskApi.ExpStatus();
            if (TaskApi.expReward(st).isSuccessLike()) r.shareTaskBefore = st.share;
            r.expBefore = TaskApi.nav().currentExp;
        } catch (Exception ignored) {
        }
    }

    private static void readAfter(Result r) {
        try {
            TaskApi.ExpStatus st = new TaskApi.ExpStatus();
            if (TaskApi.expReward(st).isSuccessLike()) r.shareTaskAfter = st.share;
            r.expAfter = TaskApi.nav().currentExp;
        } catch (Exception ignored) {
        }
    }

    private ShareExpApi() {}
}

package com.astroptis.bilitv.api;

import com.astroptis.bilitv.net.ApiClient;
import com.astroptis.bilitv.net.Session;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import okhttp3.FormBody;
import okhttp3.Request;
import okhttp3.Response;

/** 关注 / 取关 UP 主。 */
public final class FollowApi {
    public static TaskOutcome modify(long fid, boolean follow) throws IOException {
        FormBody body = new FormBody.Builder()
                .add("fid", String.valueOf(fid))
                .add("act", follow ? "1" : "2")
                .add("re_src", "11")
                .add("csrf", Session.csrf() == null ? "" : Session.csrf())
                .build();
        Request req = new Request.Builder()
                .url("https://api.bilibili.com/x/relation/modify")
                .post(body).build();
        String resp;
        try (Response r = ApiClient.get().newCall(req).execute()) {
            resp = r.body().string();
        }
        JsonObject root = JsonParser.parseString(resp).getAsJsonObject();
        int code = root.has("code") ? root.get("code").getAsInt() : -1;
        String msg = root.has("message") ? root.get("message").getAsString() : "";
        if (code == 22014) return new TaskOutcome(TaskOutcome.Kind.ALREADY, "已关注");
        return TaskOutcome.of(code, msg);
    }

    private FollowApi() {}
}

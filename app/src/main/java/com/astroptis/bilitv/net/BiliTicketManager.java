package com.astroptis.bilitv.net;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import okhttp3.FormBody;
import okhttp3.Request;
import okhttp3.Response;

/**
 * bili_ticket 获取（POST https://api.bilibili.com/bilibili/v1/generate/bili_ticket）。
 * 参数以 bilibili-api-collect docs/misc/bili_ticket.md 为准；
 * LiveTest 打印真实请求响应后若字段不符，按真实结构修正本类。
 */
public final class BiliTicketManager {
    private static volatile String ticket;

    public static synchronized String getTicketSync() {
        if (ticket != null && !ticket.isEmpty()) return ticket;
        try {
            FormBody form = new FormBody.Builder()
                    .add("key", "null")
                    .build();
            Request req = new Request.Builder()
                    .url("https://api.bilibili.com/bilibili/v1/generate/bili_ticket")
                    .post(form)
                    .header("User-Agent", HeaderInterceptor.UA)
                    .build();
            try (Response resp = ApiClient.get().newCall(req).execute()) {
                if (!resp.isSuccessful()) {
                    ticket = "";
                    return ticket;
                }
                String responseBody = resp.body().string();
                JsonObject obj = JsonParser.parseString(responseBody).getAsJsonObject();
                ticket = obj.getAsJsonObject("data").get("ticket").getAsString();
            }
        } catch (IOException | RuntimeException e) {
            ticket = "";
        }
        return ticket;
    }

    private BiliTicketManager() {}
}

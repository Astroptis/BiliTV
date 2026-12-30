package com.astroptis.bilitv.api;

import com.astroptis.bilitv.net.ApiClient;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import okhttp3.HttpUrl;
import okhttp3.Request;
import okhttp3.Response;

/** 关注列表（直播中的排在前面）。 */
public final class FollowingApi {
    public static final class User {
        public long mid;
        public String name;
        public String face;
        public boolean live;
        public long roomId;
        public String liveTitle;
    }

    /** 只取关注列表本身（不做直播状态探测，保证秒出）。 */
    public static List<User> page(long mid, int page) throws IOException {
        List<ImApi.Friend> friends = ImApi.followings(mid, page);
        List<User> out = new ArrayList<>();
        for (ImApi.Friend f : friends) {
            User u = new User();
            u.mid = f.mid;
            u.name = f.uname;
            u.face = f.face;
            out.add(u);
        }
        return out;
    }

    /**
     * 并发补齐「是否在直播」。
     *
     * 原来在 page() 里对每个用户串行请求一次直播状态，关注 20 人就是 20 次串行请求，
     * 慢盒子上表现成「关注列表一直加载不出来」。这里改成固定 4 个线程并发，
     * 每个请求 3 秒超时，整体最多等 8 秒。
     */
    public static void fillLive(List<User> users) {
        if (users == null || users.isEmpty()) return;
        java.util.concurrent.ExecutorService pool =
                java.util.concurrent.Executors.newFixedThreadPool(4);
        final java.util.concurrent.CountDownLatch done =
                new java.util.concurrent.CountDownLatch(users.size());
        for (final User u : users) {
            pool.execute(new Runnable() {
                @Override public void run() {
                    try { fillLive(u); } catch (Exception ignored) {
                    } finally { done.countDown(); }
                }
            });
        }
        pool.shutdown();
        try {
            done.await(8, java.util.concurrent.TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
    }

    /** 直播中的排前面（其余保持原顺序）。 */
    public static void sortLiveFirst(List<User> users) {
        if (users == null) return;
        Collections.sort(users, new Comparator<User>() {
            @Override public int compare(User a, User b) {
                if (a.live == b.live) return 0;
                return a.live ? -1 : 1;
            }
        });
    }

    private static void fillLive(User u) {
        try {
            HttpUrl url = HttpUrl.parse(
                            "https://api.live.bilibili.com/room/v1/Room/getRoomInfoOld")
                    .newBuilder().addQueryParameter("mid", String.valueOf(u.mid)).build();
            Request req = new Request.Builder().url(url)
                    .header("Referer", "https://live.bilibili.com/")
                    .build();
            String body;
            try (Response resp = ApiClient.get().newCall(req).execute()) {
                body = resp.body().string();
            }
            JsonObject root = JsonParser.parseString(body).getAsJsonObject();
            if (root.get("code").getAsInt() != 0) return;
            JsonObject d = root.getAsJsonObject("data");
            if (d == null) return;
            u.live = d.has("liveStatus") && d.get("liveStatus").getAsInt() == 1;
            u.roomId = d.has("roomid") ? d.get("roomid").getAsLong() : 0;
            u.liveTitle = d.has("title") ? d.get("title").getAsString() : "";
        } catch (Exception ignored) {
        }
    }

    private FollowingApi() {}
}

package com.astroptis.bilitv;

import android.content.Context;
import androidx.multidex.MultiDex;
import androidx.multidex.MultiDexApplication;
import com.astroptis.bilitv.net.DeviceIds;
import com.astroptis.bilitv.net.SessionRefresh;

public class BiliTvApp extends MultiDexApplication {
    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        MultiDex.install(this);
    }

    @Override public void onCreate() {
        super.onCreate();
        DeviceIds.init(this);
        // 刷流用的「换一批」游标与已看过去重（持久化，重启后继续往前推）
        com.astroptis.bilitv.api.FeedRotation.init(this);
        com.astroptis.bilitv.api.SeenVideos.init(this);
        // 清掉旧版本遗留的「全局硬解降级」标记：它会把所有视频钉在 480P 且重启不恢复
        com.astroptis.bilitv.playback.HardDecodeStore.clearAll(this);
        SessionRefresh.refreshAsync(this);
        // 预热 WBI key / bili_ticket，减少首个播放请求的额外 RTT
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    com.astroptis.bilitv.net.WbiKeyCache.getMixinKeySync();
                    com.astroptis.bilitv.net.BiliTicketManager.getTicketSync();
                } catch (Throwable ignored) {
                }
            }
        }, "api-warmup").start();
    }
}

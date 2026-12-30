package com.astroptis.bilitv.api;

public class FeedCard {
    public long aid;
    public String bvid;
    public long cid;
    public String title;
    public String pic;
    public String ownerName;
    public String ownerFace;
    public long ownerMid;
    public int duration;
    /** 播放量（来自 x/web-interface/view 的 stat.view，未知为 0）。 */
    public long viewCount;
    /** 弹幕数（stat.danmaku，未知为 0）。 */
    public long danmakuCount;
    /** 点赞 / 投币 / 收藏 / 分享 / 评论数（来自 view 接口的 stat，未知为 0）。 */
    public long likeCount;
    public long coinCount;
    public long favCount;
    public long shareCount;
    public long replyCount;
    public long epId;
    public long seasonId;
    public transient String streamUrl;
    public transient String streamLevel;
    public transient long streamCachedAt;
}

package com.astroptis.bilitv.api;

public final class FeedQueueHolder {
    private static final FeedQueue QUEUE = new FeedQueue();
    private static volatile String source = "feed";
    private static int feedPage;

    public static FeedQueue get() { return QUEUE; }

    /** 当前队列来源：feed（首页推荐，可翻页补充）或 list（搜索/历史/收藏等）。 */
    public static void setSource(String s) { source = s; }
    public static String getSource() { return source; }

    public static synchronized int getFeedPage() { return feedPage; }
    public static synchronized void setFeedPage(int page) { feedPage = page; }
    public static synchronized int claimNextFeedPage() { return ++feedPage; }

    private FeedQueueHolder() {}
}

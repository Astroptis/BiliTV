package com.astroptis.bilitv.ui.player;

import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import com.astroptis.bilitv.R;
import com.astroptis.bilitv.api.FeedCard;

/**
 * 仿 TV 客户端的播放控件：顶部标题/UP 栏 + 底部进度条与胶囊按钮行。
 * 播放中隐藏；暂停后显示，左右切换按钮、OK 执行、上/BACK 继续播放。
 */
public final class PlayerControls {
    public interface Actions {
        void onPlayPause();
        void onSeekBack();
        void onSeekForward();
        void onLike();
        void onCoin();
        void onFavorite();
        void onShare();
        void onComment();
        void onToggleDanmaku();
        void onSendDanmaku();
        void onQuality();
        void onVolume();
        void onToView();
        void onEpisodes();
        void onFollow();
        void onOpenUp();
    }

    private final View topBar;
    private final View bottomBar;
    private final TextView title;
    private final TextView upName;
    private final ImageView avatar;
    private final TextView position;
    private final TextView duration;
    private final ProgressBar progress;
    private final TextView playPause;
    private final TextView followBtn;
    private final TextView qualityBtn;
    private final TextView volumeBtn;
    private final TextView favBtn;
    private final TextView likeBtn;
    private final TextView coinBtn;
    private final TextView toViewBtn;
    private final TextView danmakuBtn;
    private final TextView clock;
    private final TextView episodesBtn;
    private final TextView shareBtn;
    private final TextView commentBtn;

    /**
     * 底部按钮统一成「胶囊」样式：40dp 高、左右 16dp 内边距、文字居中。
     * 背景由 capsule_bg 提供（圆角 20dp + 焦点粉色描边），这里只负责尺寸，
     * 避免一个个改 XML 时出现高度不一致。
     */
    private static void applyCapsuleStyle(View root) {
        final int[] caps = {
                R.id.ctrl_playpause, R.id.ctrl_back10, R.id.ctrl_fwd10,
                R.id.ctrl_quality_btn, R.id.ctrl_volume, R.id.ctrl_danmaku,
                R.id.ctrl_send_dm, R.id.ctrl_like, R.id.ctrl_coin, R.id.ctrl_fav,
                R.id.ctrl_share, R.id.ctrl_comment, R.id.ctrl_toview
        };
        float d = root.getResources().getDisplayMetrics().density;
        int h = Math.max(1, (int) (40 * d));
        int padH = Math.max(1, (int) (16 * d));
        for (int id : caps) {
            View v = root.findViewById(id);
            if (v == null) continue;
            v.setMinimumHeight(h);
            if (v instanceof android.widget.TextView) {
                android.widget.TextView t = (android.widget.TextView) v;
                t.setGravity(android.view.Gravity.CENTER);
                t.setPadding(padH, 0, padH, 0);
            }
        }
    }

    public PlayerControls(View root, final Actions a) {
        this.topBar = root.findViewById(R.id.top_bar);
        this.bottomBar = root.findViewById(R.id.bottom_bar);
        this.title = root.findViewById(R.id.ctrl_title);
        this.upName = root.findViewById(R.id.ctrl_upname);
        this.avatar = root.findViewById(R.id.ctrl_avatar);
        this.position = root.findViewById(R.id.ctrl_position);
        this.duration = root.findViewById(R.id.ctrl_duration);
        this.progress = root.findViewById(R.id.ctrl_progress);
        this.playPause = root.findViewById(R.id.ctrl_playpause);
        this.followBtn = root.findViewById(R.id.ctrl_follow);
        this.qualityBtn = root.findViewById(R.id.ctrl_quality_btn);
        this.volumeBtn = root.findViewById(R.id.ctrl_volume);
        this.favBtn = root.findViewById(R.id.ctrl_fav);
        this.likeBtn = root.findViewById(R.id.ctrl_like);
        this.coinBtn = root.findViewById(R.id.ctrl_coin);
        this.toViewBtn = root.findViewById(R.id.ctrl_toview);
        this.danmakuBtn = root.findViewById(R.id.ctrl_danmaku);
        this.clock = root.findViewById(R.id.ctrl_clock);
        this.episodesBtn = root.findViewById(R.id.ctrl_episodes);
        this.shareBtn = root.findViewById(R.id.ctrl_share);
        this.commentBtn = root.findViewById(R.id.ctrl_comment);
        applyCapsuleStyle(root);
        episodesBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.onEpisodes(); }
        });

        followBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.onFollow(); }
        });
        upName.setFocusable(true);
        upName.setFocusableInTouchMode(true);
        upName.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.onOpenUp(); }
        });
        playPause.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.onPlayPause(); }
        });
        root.findViewById(R.id.ctrl_back10).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.onSeekBack(); }
        });
        root.findViewById(R.id.ctrl_fwd10).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.onSeekForward(); }
        });
        qualityBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.onQuality(); }
        });
        if (volumeBtn != null) {
            volumeBtn.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { a.onVolume(); }
            });
        }
        root.findViewById(R.id.ctrl_danmaku).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.onToggleDanmaku(); }
        });
        root.findViewById(R.id.ctrl_send_dm).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.onSendDanmaku(); }
        });
        root.findViewById(R.id.ctrl_like).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.onLike(); }
        });
        root.findViewById(R.id.ctrl_coin).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.onCoin(); }
        });
        root.findViewById(R.id.ctrl_fav).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.onFavorite(); }
        });
        root.findViewById(R.id.ctrl_share).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.onShare(); }
        });
        root.findViewById(R.id.ctrl_comment).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.onComment(); }
        });
        root.findViewById(R.id.ctrl_toview).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { a.onToView(); }
        });
    }

    public void show(FeedCard card, long posMs, long durMs,
                     String qualityLabel, boolean playing) {
        if (card != null) {
            title.setText(card.title);
            upName.setText(card.ownerName == null || card.ownerName.isEmpty()
                    ? "未知 UP 主" : card.ownerName);
            if (card.ownerFace != null && !card.ownerFace.isEmpty()) {
                com.bumptech.glide.Glide.with(avatar)
                        .load(card.ownerFace).centerCrop().into(avatar);
            } else {
                avatar.setImageDrawable(null);
            }
        }
        if (card != null) {
            setEpisodesVisible(card.epId > 0);
        }
        setQuality(qualityLabel);
        setPlaying(playing);
        update(posMs, durMs);
        boolean wasHidden = bottomBar.getVisibility() != View.VISIBLE
                || topBar.getVisibility() != View.VISIBLE;
        boolean focusInside = bottomBar.findFocus() != null || topBar.findFocus() != null;
        topBar.setVisibility(View.VISIBLE);
        bottomBar.setVisibility(View.VISIBLE);
        // 只在控制条从隐藏变显示、或焦点不在控制条内时才抢焦点，
        // 避免切清晰度/缓冲结束后焦点莫名跳回“播放/暂停”
        if (wasHidden || !focusInside) playPause.requestFocus();
    }

    public void update(long posMs, long durMs) {
        update(posMs, durMs, 0);
    }

    /** 更新进度：bufferedMs 用于画「已缓冲」段（半透明粉色）。 */
    public void update(long posMs, long durMs, long bufferedMs) {
        int pos = durMs > 0 ? (int) Math.min(1000, posMs * 1000L / durMs) : 0;
        progress.setProgress(pos);
        int buf = durMs > 0 ? (int) Math.min(1000, bufferedMs * 1000L / durMs) : 0;
        progress.setSecondaryProgress(Math.max(pos, buf));
        position.setText(fmt(posMs));
        duration.setText(fmt(durMs));
    }

    public void setPlaying(boolean playing) {
        playPause.setText(playing ? "暂停" : "播放");
    }

    public void setFollowText(String text) {
        if (followBtn != null) followBtn.setText(text);
    }

    public void setQuality(String label) {
        qualityBtn.setText("清晰度 " + label);
    }

    /** 音量增强档位文案（标准 / 增强 +50% / 强力 +100%）。 */
    public void setVolumeLabel(String label) {
        if (volumeBtn != null) volumeBtn.setText("音量 " + label);
    }

    /** 收藏按钮状态文案（收藏 / 已收藏）。 */
    public void setFavText(String label) {
        if (favBtn != null) favBtn.setText(label);
    }

    /** 点赞按钮状态文案（点赞 / 已点赞）。 */
    public void setLikeText(String label) {
        if (likeBtn != null) likeBtn.setText(label);
    }

    /** 投币按钮状态文案（投币 / 已投币）。 */
    public void setCoinText(String label) {
        if (coinBtn != null) coinBtn.setText(label);
    }

    /** 分享按钮文案（分享 / 分享 1,234）。 */
    public void setShareText(String label) {
        if (shareBtn != null) shareBtn.setText(label);
    }

    /** 评论按钮文案（评论 / 评论 456）。 */
    public void setCommentText(String label) {
        if (commentBtn != null) commentBtn.setText(label);
    }

    /** 稍后再看按钮状态文案（稍后再看 / 已加入）。 */
    public void setToViewText(String label) {
        if (toViewBtn != null) toViewBtn.setText(label);
    }

    /** 弹幕开关文案（弹幕 / 弹幕关）。 */
    public void setDanmakuText(String label) {
        if (danmakuBtn != null) danmakuBtn.setText(label);
    }

    /** 右上角时钟（暂停态显示）。 */
    public void setClock(String text) {
        if (clock != null) clock.setText(text);
    }

    /** 选集入口只对番剧显示。 */
    public void setEpisodesVisible(boolean visible) {
        if (episodesBtn != null) {
            episodesBtn.setVisibility(visible ? View.VISIBLE : View.GONE);
        }
    }

    public void hide() {
        topBar.setVisibility(View.GONE);
        bottomBar.setVisibility(View.GONE);
    }

    public boolean isVisible() {
        return bottomBar.getVisibility() == View.VISIBLE;
    }

    public View firstButton() { return playPause; }

    public View upTarget() { return upName; }

    public View followTarget() { return followBtn; }

    static String fmt(long ms) {
        long total = Math.max(0, ms / 1000);
        return String.format("%d:%02d:%02d", total / 3600,
                (total % 3600) / 60, total % 60);
    }
}

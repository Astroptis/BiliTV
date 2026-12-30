package com.astroptis.bilitv.ui.live;

import android.os.Bundle;
import android.os.Handler;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;
import androidx.fragment.app.Fragment;
import com.astroptis.bilitv.R;
import com.astroptis.bilitv.api.LiveApi;
import com.astroptis.bilitv.player.PlayerEngine;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 直播播放（HLS）。 */
public class LivePlayerFragment extends Fragment {
    private static final String ARG_ROOM = "room_id";
    private static final String ARG_TITLE = "title";

    private final Handler handler = new Handler();
    private PlayerEngine engine;
    private ExecutorService io;
    private TextView status;
    private long roomId;
    private boolean playing;
    private boolean requested;
    private boolean failed;
    private java.util.List<String> candidates;
    private int candidateIndex;
    private int liveRetries;
    /** 直播清晰度：默认 1080P（400），解码器超限时降到 720P/480P 并记住。 */
    private int liveQn = 400;
    private boolean readyLogged;

    /** 直播弹幕：长连接 + 上屏时钟。 */
    private com.astroptis.bilitv.danmaku.LiveDanmakuClient danmaku;
    private com.astroptis.bilitv.danmaku.DanmakuView danmakuView;
    private final Handler danmakuTick = new Handler();
    private long lastTrimMs;

    /** 顶部标题 / 底部提示：按键时显示，4 秒后淡出。 */
    private View overlayTitle;
    private View overlayHint;
    private final Handler overlayHandler = new Handler();
    private final Runnable hideOverlay = new Runnable() {
        @Override public void run() {
            fade(overlayTitle, 0f);
            fade(overlayHint, 0f);
        }
    };

    private static void fade(View v, float alpha) {
        if (v == null) return;
        v.animate().cancel();
        v.animate().alpha(alpha).setDuration(220).start();
    }

    private void setupOverlay(final View root) {
        overlayTitle = root.findViewById(R.id.live_title);
        overlayHint = root.findViewById(R.id.live_hint);
        showOverlay();
        // attach 完成后再抢一次焦点（在 onCreateView 里直接 requestFocus 无效）
        root.postDelayed(new Runnable() {
            @Override public void run() {
                if (root.isAttachedToWindow() && !root.hasFocus()) root.requestFocus();
            }
        }, 300);
    }

    /** 显示标题和操作提示，并重新计时自动隐藏。 */
    private void showOverlay() {
        fade(overlayTitle, 1f);
        fade(overlayHint, 1f);
        overlayHandler.removeCallbacks(hideOverlay);
        overlayHandler.postDelayed(hideOverlay, 4000);
    }

    public static LivePlayerFragment newInstance(long roomId, String title) {
        LivePlayerFragment f = new LivePlayerFragment();
        Bundle b = new Bundle();
        b.putLong(ARG_ROOM, roomId);
        b.putString(ARG_TITLE, title);
        f.setArguments(b);
        return f;
    }

    @Override public View onCreateView(LayoutInflater inf, ViewGroup parent, Bundle b) {
        View v = inf.inflate(R.layout.fragment_live_player, parent, false);
        roomId = getArguments() == null ? 0 : getArguments().getLong(ARG_ROOM, 0);
        String title = getArguments() == null ? "" : getArguments().getString(ARG_TITLE, "");
        ((TextView) v.findViewById(R.id.live_title)).setText(title);
        status = v.findViewById(R.id.live_hint);
        liveQn = com.astroptis.bilitv.playback.LiveQualityStore.qn(requireContext());
        setupDanmaku(v);
        setupOverlay(v);

        engine = new PlayerEngine(requireContext(), true);
        engine.setListener(new PlayerEngine.Listener() {
            @Override public void onReady() {
                playing = true;
                failed = false;
                liveRetries = 0;
                if (!readyLogged) {
                    // 直播会反复 READY↔BUFFERING，只在首次就绪时打一条日志
                    readyLogged = true;
                    android.util.Log.i("BiliTV", "live ready room=" + roomId + " qn=" + liveQn
                            + " candidate=" + (candidateIndex + 1)
                            + (candidates == null ? "" : "/" + candidates.size()));
                }
                status.setText("OK 暂停 · MENU 发弹幕 · BACK 返回");
                showOverlay();
            }
            @Override public void onEnded() {
                playing = false;
                status.setText("直播已结束 · BACK 返回");
            }
            @Override public void onPlaybackError(com.astroptis.bilitv.net.ErrorClassifier.Kind kind,
                                                  boolean renderer) {
                onPlaybackError(kind, renderer, false);
            }
            @Override public void onPlaybackError(com.astroptis.bilitv.net.ErrorClassifier.Kind kind,
                                                  boolean renderer, boolean behindLiveWindow) {
                playing = false;
                // 解码器报「格式超出能力」（直播间原画常见 2K/4K）→ 降清晰度重新取地址
                if (renderer && liveQn > 150) {
                    liveQn = liveQn >= 400 ? 250 : 150;
                    android.util.Log.i("BiliTV", "live decoder exceeds capability, lower qn="
                            + liveQn);
                    com.astroptis.bilitv.playback.LiveQualityStore.lower(
                            requireContext(), liveQn);
                    reloadWithQn();
                    return;
                }
                if (behindLiveWindow && liveRetries < 2 && candidates != null
                        && candidateIndex < candidates.size()) {
                    // 掉出直播窗口：同一条流重新准备即可回到最新位置（ExoPlayer 官方建议做法）
                    liveRetries++;
                    android.util.Log.i("BiliTV", "live behind window, retry " + liveRetries
                            + " candidate=" + (candidateIndex + 1));
                    playCandidate();
                    return;
                }
                // 换下一条候选（不同 CDN / ts 与 fmp4 / flv 兜底），全部失败才提示重试
                if (candidates != null && candidateIndex + 1 < candidates.size()) {
                    candidateIndex++;
                    liveRetries = 0;
                    android.util.Log.i("BiliTV", "live candidate failed, next=" + candidateIndex);
                    playCandidate();
                    return;
                }
                failed = true;
                status.setText("直播播放失败 · 按 OK 重新获取地址 · BACK 返回");
            }
            @Override public void onVideoSize(int width, int height) {
                com.astroptis.bilitv.player.VideoContainer frame =
                        v.findViewById(R.id.live_frame);
                if (frame != null && width > 0 && height > 0) {
                    frame.setAspectRatio((float) width / (float) height);
                }
            }
        });
        engine.attach((SurfaceView) v.findViewById(R.id.live_surface));
        com.astroptis.bilitv.player.VideoContainer frame =
                v.findViewById(R.id.live_frame);
        frame.setAspectRatio(16f / 9f);

        v.setFocusable(true);
        v.setFocusableInTouchMode(true);
        // requestFocus 必须在 attach 之后才有效，否则会「谁都没有焦点」，
        // 表现就是遥控器按什么都没反应（包括打不开「发弹幕」）。
        v.post(new Runnable() {
            @Override public void run() {
                if (v.isAttachedToWindow() && !v.hasFocus()) v.requestFocus();
            }
        });
        v.setOnKeyListener(new View.OnKeyListener() {
            @Override public boolean onKey(View view, int keyCode, KeyEvent event) {
                if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
                showOverlay();          // 任何按键都让标题/提示短暂出现
                if (keyCode == KeyEvent.KEYCODE_BACK) {
                    exit();
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_MENU) {
                    // 直播页没有可聚焦控件（避免焦点停在按钮上挡画面），
                    // 所以发弹幕走菜单键
                    askSendDanmaku();
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER
                        || keyCode == KeyEvent.KEYCODE_ENTER) {
                    togglePauseOrRetry();
                    return true;
                }
                return false;
            }
        });

        io = Executors.newSingleThreadExecutor();
        loadStream();
        return v;
    }

    /** OK：失败时重新拉流，否则暂停/继续。Activity 与 View 两处入口共用。 */
    public void togglePauseOrRetry() {
        if (failed) {
            retry();
            showOverlay();
            return;
        }
        if (engine == null) return;
        if (playing) {
            engine.pause();
            playing = false;
            status.setText("已暂停 · OK 继续");
        } else {
            engine.resume();
            playing = true;
            status.setText("OK 暂停 · MENU 发弹幕 · BACK 返回");
        }
        showOverlay();
    }

    /** 初始化直播弹幕：上屏时钟 + 弹幕服务器长连接。 */
    private void setupDanmaku(View root) {
        android.util.Log.i("BiliTV", "live danmaku setup room=" + roomId);
        danmakuView = root.findViewById(R.id.live_danmaku);
        danmakuView.setSettings(com.astroptis.bilitv.danmaku.DanmakuSettings.of(requireContext()));
        danmakuView.setTimeMs(android.os.SystemClock.uptimeMillis());
        danmakuTick.post(new Runnable() {
            @Override public void run() {
                if (danmakuView == null) return;
                long now = android.os.SystemClock.uptimeMillis();
                danmakuView.setTimeMs(now);
                // 只保留最近一分钟的条目，避免长时间看直播后 items 无限增长
                if (now - lastTrimMs > 30000) {
                    lastTrimMs = now;
                    danmakuView.trimOlderThan(now - 60000);
                }
                danmakuTick.postDelayed(this, 100);
            }
        });
        startDanmakuConnection();
    }

    private void startDanmakuConnection() {
        if (io == null) io = Executors.newSingleThreadExecutor();
        if (danmaku != null) danmaku.close();
        danmaku = new com.astroptis.bilitv.danmaku.LiveDanmakuClient();
        com.astroptis.bilitv.store.Account acc =
                com.astroptis.bilitv.store.TokenStore.get(requireContext());
        final long uid = acc == null ? 0 : acc.mid;
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    android.util.Log.i("BiliTV", "live danmuinfo request room=" + roomId);
                    final com.astroptis.bilitv.danmaku.LiveDanmakuClient.DanmuInfo info =
                            com.astroptis.bilitv.danmaku.LiveDanmakuClient.danmuInfo(roomId);
                    android.util.Log.i("BiliTV", "live danmuinfo ok hosts=" + info.hosts.size());
                    danmaku.connect(roomId, uid, info,
                            new com.astroptis.bilitv.danmaku.LiveDanmakuClient.Listener() {
                                @Override public void onDanmaku(String text, int color) {
                                    if (danmakuView != null) {
                                        danmakuView.addLive(text, color,
                                                android.os.SystemClock.uptimeMillis());
                                    }
                                }
                                @Override public void onState(String s) {
                                    android.util.Log.i("BiliTV", "live danmaku " + s);
                                }
                            });
                } catch (Exception e) {
                    android.util.Log.i("BiliTV", "live danmaku connect failed: " + e.getMessage());
                }
            }
        });
    }

    /** 发直播弹幕（走系统输入法）。 */
    public void askSendDanmaku() {
        if (com.astroptis.bilitv.store.TokenStore.get(requireContext()) == null) {
            Toast.makeText(requireContext(), "游客模式，登录后才能发弹幕",
                    Toast.LENGTH_SHORT).show();
            ((com.astroptis.bilitv.ui.MainActivity) requireActivity()).openLogin();
            return;
        }
        com.astroptis.bilitv.ui.input.SystemInputDialog.show(requireContext(), "发弹幕", "",
                new com.astroptis.bilitv.ui.input.SystemInputDialog.OnSubmit() {
                    @Override public void onSubmit(final String text) {
                        if (text == null || text.trim().isEmpty()) return;
                        final String msg = text.trim();
                        if (io == null) io = Executors.newSingleThreadExecutor();
                        io.execute(new Runnable() {
                            @Override public void run() {
                                try {
                                    final com.astroptis.bilitv.api.TaskOutcome o =
                                            com.astroptis.bilitv.danmaku.LiveDanmakuClient
                                                    .send(roomId, msg);
                                    handler.post(new Runnable() {
                                        @Override public void run() {
                                            if (getView() == null) return;
                                            Toast.makeText(requireContext(),
                                                    "弹幕：" + com.astroptis.bilitv.api
                                                            .TaskRepository.describe(o),
                                                    Toast.LENGTH_SHORT).show();
                                        }
                                    });
                                } catch (final Exception e) {
                                    handler.post(new Runnable() {
                                        @Override public void run() {
                                            if (getView() == null) return;
                                            Toast.makeText(requireContext(),
                                                    "发送失败：" + e.getMessage(),
                                                    Toast.LENGTH_SHORT).show();
                                        }
                                    });
                                }
                            }
                        });
                    }
                });
    }

    private void loadStream() {
        if (io == null || requested) return;
        requested = true;
        failed = false;
        status.setText("正在获取直播地址…");
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final java.util.List<String> urls = LiveApi.playUrls(roomId, liveQn);
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (getView() == null) return;
                            if (urls == null || urls.isEmpty()) {
                                failed = true;
                                status.setText("未获取到直播地址 · 按 OK 重试 · BACK 返回");
                                return;
                            }
                            candidates = urls;
                            candidateIndex = 0;
                            playCandidate();
                        }
                    });
                } catch (final Exception e) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (getView() == null) return;
                            failed = true;
                            status.setText("直播地址获取失败：" + e.getMessage()
                                    + " · 按 OK 重试 · BACK 返回");
                        }
                    });
                }
            }
        });
    }

    /** 重新拉流（地址过期/首次失败时用）。 */
    private void retry() {
        requested = false;
        failed = false;
        candidates = null;
        candidateIndex = 0;
        liveRetries = 0;
        liveQn = com.astroptis.bilitv.playback.LiveQualityStore.qn(requireContext());
        if (engine != null) engine.stop();
        loadStream();
    }

    /** 保持清晰度降低后的设置，重新取地址。 */
    private void reloadWithQn() {
        requested = false;
        failed = false;
        candidates = null;
        candidateIndex = 0;
        liveRetries = 0;
        if (engine != null) engine.stop();
        loadStream();
    }

    /** 按候选顺序尝试播放（HLS avc → HLS 其它 → FLV）。 */
    private void playCandidate() {
        if (engine == null || candidates == null || candidateIndex >= candidates.size()) {
            failed = true;
            status.setText("直播流都不可用 · 按 OK 重试 · BACK 返回");
            return;
        }
        String url = candidates.get(candidateIndex);
        readyLogged = false;
        android.util.Log.i("BiliTV", "live candidate " + (candidateIndex + 1) + "/"
                + candidates.size() + " url=" + (url.length() > 90 ? url.substring(0, 90) : url));
        status.setText("正在缓冲直播…（" + (candidateIndex + 1) + "/" + candidates.size() + "）");
        // 先停再准备：确保重新拉取播放列表、从最新直播位置开始
        engine.stop();
        engine.prepareLive(url);
    }

    @Override public void onPause() {
        super.onPause();
        // 只暂停不销毁：旧实现 stop() 后再回前台会停在黑屏且 OK 无法恢复
        if (engine != null) engine.pause();
        playing = false;
    }

    @Override public void onResume() {
        super.onResume();
        if (engine == null || getView() == null) return;
        if (engine.isPrepared()) {
            engine.resume();
            playing = true;
            status.setText("OK 暂停 · MENU 发弹幕 · BACK 返回");
            showOverlay();
        } else {
            loadStream();
        }
    }
    @Override public void onDestroyView() {
        handler.removeCallbacksAndMessages(null);
        danmakuTick.removeCallbacksAndMessages(null);
        overlayHandler.removeCallbacksAndMessages(null);
        if (danmaku != null) danmaku.close();
        danmaku = null;
        danmakuView = null;
        requested = false;
        if (engine != null) engine.release();
        engine = null;
        if (io != null) io.shutdown();
        super.onDestroyView();
    }

    private void exit() {
        if (!isAdded()) return;
        ((com.astroptis.bilitv.ui.MainActivity) requireActivity()).closeImmersive();
    }
}

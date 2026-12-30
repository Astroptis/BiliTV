package com.astroptis.bilitv.ui.settings;

import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.fragment.app.Fragment;
import com.astroptis.bilitv.R;
import com.astroptis.bilitv.danmaku.DanmakuSettings;
import com.astroptis.bilitv.playback.HardDecodeStore;
import com.astroptis.bilitv.playback.PlaybackSettings;
import com.astroptis.bilitv.store.TokenStore;
import com.astroptis.bilitv.ui.MainActivity;

public class SettingsFragment extends Fragment {
    private DanmakuSettings danmaku;
    private PlaybackSettings playback;
    private LinearLayout rows;
    private int pendingFocusIndex = -1;

    public static SettingsFragment newInstance() { return new SettingsFragment(); }

    @Override public View onCreateView(LayoutInflater inf, ViewGroup parent, Bundle b) {
        View v = inf.inflate(R.layout.fragment_settings, parent, false);
        rows = v.findViewById(R.id.settings_rows);
        danmaku = DanmakuSettings.of(requireContext());
        playback = PlaybackSettings.of(requireContext());
        pendingFocusIndex = 0;
        render();
        return v;
    }

    private void render() {
        // 记住当前选中的行，重建后把焦点放回同一行，避免每次切换设置焦点丢失
        View focused = rows.findFocus();
        if (focused != null && pendingFocusIndex < 0) {
            pendingFocusIndex = rows.indexOfChild(focused);
        }
        rows.removeAllViews();
        row("清晰度偏好：" + playback.qnLabel(), new Runnable() {
            @Override public void run() {
                playback.cycleQn();
                render();
            }
        });
        row("音量增强：" + com.astroptis.bilitv.playback.AudioGain.label(requireContext()),
                new Runnable() {
            @Override public void run() {
                com.astroptis.bilitv.playback.AudioGain.cycle(requireContext());
                render();
            }
        });
        row("夜间超低音量：" + com.astroptis.bilitv.playback.AudioGain
                .nightLabel(com.astroptis.bilitv.playback.AudioGain.nightLevel(requireContext())),
                new Runnable() {
            @Override public void run() {
                int lv = com.astroptis.bilitv.playback.AudioGain.cycleNight(requireContext());
                toast("夜间音量：" + com.astroptis.bilitv.playback.AudioGain.nightLabel(lv));
                render();
            }
        });
        row("弹幕：" + (danmaku.enabled() ? "开启" : "关闭"), new Runnable() {
            @Override public void run() {
                danmaku.setEnabled(!danmaku.enabled());
                render();
            }
        });
        row("弹幕数量上限：" + DanmakuSettings.maxLabel(danmaku.maxCount()), new Runnable() {
            @Override public void run() {
                danmaku.cycleMaxCount();
                render();
            }
        });
        row("弹幕显示区域：" + DanmakuSettings.areaLabel(danmaku.areaRatio()), new Runnable() {
            @Override public void run() {
                danmaku.cycleAreaRatio();
                render();
            }
        });
        row("解码方式：" + com.astroptis.bilitv.playback.DecodeMode.label(requireContext()),
                new Runnable() {
            @Override public void run() {
                int lv = com.astroptis.bilitv.playback.DecodeMode.cycle(requireContext());
                toast("解码方式：" + com.astroptis.bilitv.playback.DecodeMode.label(requireContext())
                        + "（重新打开视频生效）");
                android.util.Log.i("BiliTV", "decode mode set to " + lv);
                render();
            }
        });
        row("硬解降级记录：" + (com.astroptis.bilitv.playback.HardDecodeStore.failedCount() > 0
                ? com.astroptis.bilitv.playback.HardDecodeStore.failedCount()
                        + " 个视频（OK 清空）" : "无"), new Runnable() {
            @Override public void run() {
                com.astroptis.bilitv.playback.HardDecodeStore.clearAll(requireContext());
                toast("已清空降级记录");
                render();
            }
        });
        if (TokenStore.get(requireContext()) == null) {
            row("当前为游客浏览 · 点此登录", new Runnable() {
                @Override public void run() {
                    ((MainActivity) requireActivity()).openLogin();
                }
            });
        } else {
            row("退出登录", new Runnable() {
                @Override public void run() {
                    toast("已退出登录");
                    ((MainActivity) requireActivity()).logout();
                }
            });
        }
        row("关于：BiliTV M1~M6 · minSdk 16", null);
        restoreFocus();
    }

    private void restoreFocus() {
        final int idx = pendingFocusIndex;
        pendingFocusIndex = -1;
        if (idx < 0 || rows.getChildCount() == 0) return;
        final View child = rows.getChildAt(Math.min(idx, rows.getChildCount() - 1));
        if (child == null || !child.isFocusable()) return;
        // 必须**同步**抢回焦点：rows.removeAllViews() 后焦点所在 View 被销毁，
        // 系统会把焦点默认分配给窗口里第一个可聚焦控件（左侧导航「推荐」），
        // 紧接着就被当成一次按键驱动的切页 → 直接跳回首页。
        child.requestFocus();
        rows.post(new Runnable() {
            @Override public void run() {
                if (child.isAttachedToWindow() && !child.hasFocus()) child.requestFocus();
            }
        });
    }

    private void row(String text, final Runnable action) {
        TextView tv = new TextView(requireContext());
        tv.setText(text);
        tv.setTextColor(0xFFEEEEEE);
        tv.setTextSize(20);
        tv.setGravity(Gravity.START);
        tv.setPadding(12, 18, 12, 18);
        tv.setBackgroundResource(R.drawable.card_focus_bg);
        if (action != null) {
            // 只有能操作的行才可聚焦，避免遥控器停在“关于”这类纯说明行上按 OK 没反应
            tv.setFocusable(true);
            tv.setFocusableInTouchMode(true);
            tv.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { action.run(); }
            });
        } else {
            tv.setTextColor(0xFF888888);
        }
        rows.addView(tv);
    }

    private void toast(String s) {
        if (getContext() != null) Toast.makeText(getContext(), s, Toast.LENGTH_SHORT).show();
    }
}

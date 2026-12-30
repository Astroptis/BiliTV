package com.astroptis.bilitv.ui.follow;

import android.os.Bundle;
import android.os.Handler;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.astroptis.bilitv.R;
import com.astroptis.bilitv.api.FollowingApi;
import com.astroptis.bilitv.store.Account;
import com.astroptis.bilitv.store.TokenStore;
import com.astroptis.bilitv.ui.MainActivity;
import com.astroptis.bilitv.ui.MenuRefreshable;
import com.astroptis.bilitv.ui.focus.ListFocus;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 关注列表：直播中的排在最前，点击直播进入直播间，否则进入 UP 主页。 */
public class FollowingFragment extends Fragment implements MenuRefreshable {
    private final Handler handler = new Handler();
    private ExecutorService io;
    private FollowingAdapter adapter;
    private TextView status;
    private int page = 1;
    private boolean loading;
    private boolean end;
    private RecyclerView listView;
    private int scrollPos;
    private int generation;

    public static FollowingFragment newInstance() { return new FollowingFragment(); }

    @Override public void onMenuRefresh() { refresh(); }

    @Override public View onCreateView(LayoutInflater inf, ViewGroup parent, Bundle b) {
        View v = inf.inflate(R.layout.fragment_follow, parent, false);
        loading = false;
        generation++;
        status = v.findViewById(R.id.follow_status);
        RecyclerView list = v.findViewById(R.id.follow_list);
        listView = list;
        list.setLayoutManager(new GridLayoutManager(getContext(), 4));
        ListFocus.prepare(list);
        if (adapter == null) adapter = new FollowingAdapter();
        list.setAdapter(adapter);
        adapter.setOnOpen(new FollowingAdapter.OnOpen() {
            @Override public void open(FollowingApi.User u) {
                if (u.live && u.roomId > 0) {
                    ((MainActivity) requireActivity()).openLivePlayer(u.roomId,
                            u.liveTitle == null || u.liveTitle.isEmpty() ? u.name : u.liveTitle);
                } else {
                    ((MainActivity) requireActivity()).openUserVideos(u.mid, u.name);
                }
            }
        });
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(RecyclerView rv, int dx, int dy) {
                GridLayoutManager lm = (GridLayoutManager) rv.getLayoutManager();
                scrollPos = ListFocus.firstVisible(rv);
                if (lm.findLastVisibleItemPosition() >= adapter.count() - 4) loadMore();
            }
        });
        // 菜单键由 MainActivity 统一分发（MenuRefreshable），
        // 这里不再让页面根布局可聚焦，否则按右键会停在整页而不是第一张卡片
        v.setOnKeyListener(new View.OnKeyListener() {
            @Override public boolean onKey(View view, int keyCode, KeyEvent event) {
                if (event.getAction() == KeyEvent.ACTION_DOWN
                        && keyCode == KeyEvent.KEYCODE_MENU) {
                    refresh();
                    return true;
                }
                return false;
            }
        });
        io = Executors.newSingleThreadExecutor();
        if (adapter.count() == 0) {
            loadMore();
        } else {
            // 从 UP 主页/直播间返回：保留列表，焦点回到原来那位 UP
            ListFocus.restore(list, scrollPos, adapter.count(),
                    ((MainActivity) requireActivity()).skipContentFocus());
        }
        return v;
    }

    private void refresh() {
        if (loading) return;
        adapter.clear();
        page = 1;
        end = false;
        scrollPos = 0;
        loadMore();
    }

    private void loadMore() {
        if (loading || end || io == null) return;
        Account a = TokenStore.get(requireContext());
        if (a == null) {
            status.setText("未登录");
            return;
        }
        loading = true;
        status.setFocusable(false);
        status.setOnClickListener(null);
        status.setText("加载关注列表…");
        final long mid = a.mid;
        final int requestPage = page;
        final int gen = generation;
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final List<FollowingApi.User> users = FollowingApi.page(mid, requestPage);
                    // 先把列表画出来（不再等直播状态探测），随后并发补齐「直播中」并重新排序
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (gen != generation) return;
                            loading = false;
                            if (getView() == null) return;
                            if (users.isEmpty()) {
                                end = true;
                                status.setText(adapter.count() == 0 ? "暂无关注" : "已加载全部");
                                return;
                            }
                            page = requestPage + 1;
                            adapter.append(users);
                            status.setText("共 " + adapter.count() + " 位关注（正在检查直播状态…）");
                            if (requestPage == 1) {
                                scrollPos = 0;
                                if (!((MainActivity) requireActivity()).skipContentFocus()) {
                                    ListFocus.focusItem(listView, 0);
                                }
                            }
                        }
                    });
                    FollowingApi.fillLive(users);
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (gen != generation || getView() == null) return;
                            // 每一页都重新做一次全局排序（之前只排了「这一页的临时列表」，
                            // 而列表里存的是追加前的顺序，所以只有第一页看起来是对的）
                            adapter.sortLiveFirst();
                            int liveCount = 0;
                            for (int i = 0; i < adapter.count(); i++) {
                                FollowingApi.User u = adapter.item(i);
                                if (u != null && u.live) liveCount++;
                            }
                            status.setText("共 " + adapter.count() + " 位关注"
                                    + (liveCount > 0 ? "（" + liveCount + " 位直播中）" : ""));
                        }
                    });
                } catch (final Exception e) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (gen != generation) return;
                            loading = false;
                            if (getView() == null) return;
                            String msg = e.getMessage() == null ? "网络错误" : e.getMessage();
                            if (msg.contains("-101")) {
                                msg = "登录已失效，请到设置里重新扫码登录";
                            }
                            status.setText("加载失败：" + msg + "（按 OK 重试）");
                            status.setFocusable(true);
                            status.setFocusableInTouchMode(true);
                            status.setOnClickListener(new View.OnClickListener() {
                                @Override public void onClick(View v) { loadMore(); }
                            });
                            if (adapter.count() == 0) status.requestFocus();
                        }
                    });
                }
            }
        });
    }

    @Override public void onDestroyView() {
        generation++;
        handler.removeCallbacksAndMessages(null);
        if (io != null) io.shutdown();
        super.onDestroyView();
    }
}

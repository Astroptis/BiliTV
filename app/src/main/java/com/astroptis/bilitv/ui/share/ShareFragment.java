package com.astroptis.bilitv.ui.share;

import android.os.Bundle;
import android.os.Handler;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.astroptis.bilitv.R;
import com.astroptis.bilitv.api.FeedCard;
import com.astroptis.bilitv.api.ImApi;
import com.astroptis.bilitv.api.TaskOutcome;
import com.astroptis.bilitv.api.TaskApi;
import com.astroptis.bilitv.api.TaskRepository;
import com.astroptis.bilitv.store.Account;
import com.astroptis.bilitv.store.TokenStore;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ShareFragment extends Fragment {
    private static final String ARG_AID = "aid";
    private static final String ARG_BVID = "bvid";
    private static final String ARG_TITLE = "title";
    private static final String ARG_PIC = "pic";
    private static final String ARG_OWNER = "owner";
    private static final String ARG_OWNER_MID = "owner_mid";

    private final Handler handler = new Handler();
    private ExecutorService io;
    private FriendAdapter adapter;
    private TextView status;
    private FeedCard card;
    private int page = 1;
    private boolean loading;
    private boolean sending;

    public static ShareFragment newInstance(FeedCard c) {
        ShareFragment f = new ShareFragment();
        Bundle b = new Bundle();
        b.putLong(ARG_AID, c.aid);
        b.putString(ARG_BVID, c.bvid);
        b.putString(ARG_TITLE, c.title);
        b.putString(ARG_PIC, c.pic);
        b.putString(ARG_OWNER, c.ownerName);
        b.putLong(ARG_OWNER_MID, c.ownerMid);
        f.setArguments(b);
        return f;
    }

    @Override public View onCreateView(LayoutInflater inf, ViewGroup parent, Bundle b) {
        View v = inf.inflate(R.layout.fragment_share, parent, false);
        Bundle a = getArguments();
        card = new FeedCard();
        card.aid = a == null ? 0 : a.getLong(ARG_AID, 0);
        card.bvid = a == null ? "" : a.getString(ARG_BVID, "");
        card.title = a == null ? "" : a.getString(ARG_TITLE, "");
        card.pic = a == null ? "" : a.getString(ARG_PIC, "");
        card.ownerName = a == null ? "" : a.getString(ARG_OWNER, "");
        card.ownerMid = a == null ? 0 : a.getLong(ARG_OWNER_MID, 0);

        ((TextView) v.findViewById(R.id.share_title)).setText("分享 · " + card.title);
        status = v.findViewById(R.id.share_status);
        RecyclerView list = v.findViewById(R.id.share_list);
        list.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new FriendAdapter();
        list.setAdapter(adapter);
        adapter.setOnPick(new FriendAdapter.OnPick() {
            @Override public void pick(ImApi.Friend friend) { send(friend); }
        });
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(RecyclerView rv, int dx, int dy) {
                LinearLayoutManager lm = (LinearLayoutManager) rv.getLayoutManager();
                if (lm.findLastVisibleItemPosition() >= adapter.count() - 3) loadMore();
            }
        });

        io = Executors.newSingleThreadExecutor();
        loadMore();
        return v;
    }

    private void loadMore() {
        if (loading || io == null) return;
        Account account = TokenStore.get(requireContext());
        if (account == null) {
            status.setText("未登录");
            return;
        }
        loading = true;
        final long mid = account.mid;
        final int requestPage = page;
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final List<ImApi.Friend> friends = ImApi.followings(mid, requestPage);
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (getView() == null) return;
                            loading = false;
                            java.util.List<ImApi.Friend> mutual = new java.util.ArrayList<>();
                            for (ImApi.Friend f : friends) {
                                if (f.isMutual()) mutual.add(f);
                            }
                            if (mutual.isEmpty()) {
                                if (!friends.isEmpty() && requestPage < 8) {
                                    // 该页没有互关，继续翻页
                                    page = requestPage + 1;
                                    loadMore();
                                    return;
                                }
                                status.setText(adapter.count() == 0
                                        ? "暂无互相关注好友（只展示互相关注）" : "已加载全部互关好友");
                                return;
                            }
                            page = requestPage + 1;
                            if (requestPage == 1) adapter.submit(mutual);
                            else adapter.append(mutual);
                            status.setText("互相关注好友 " + adapter.count() + " 位");
                        }
                    });
                } catch (final Exception e) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            loading = false;
                            if (getView() != null) status.setText("好友加载失败：" + e.getMessage());
                        }
                    });
                }
            }
        });
    }

    private void send(final ImApi.Friend friend) {
        if (sending) return;
        Account account = TokenStore.get(requireContext());
        if (account == null) {
            status.setText("未登录");
            return;
        }
        sending = true;
        status.setText("正在发送给 " + friend.uname + "…");
        final long selfMid = account.mid;
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    TaskOutcome o = ImApi.shareVideo(card, friend.mid, selfMid);
                    final String desc = TaskRepository.describe(o);
                    if (o.isSuccessLike()) {
                        // 分享经验入口已移除：这里只负责把消息发出去
                        handler.post(new Runnable() {
                            @Override public void run() {
                                sending = false;
                                if (getView() == null) return;
                                status.setText("已发送给 " + friend.uname + "（" + desc + "）");
                                toast("分享成功");
                            }
                        });
                    } else {
                        handler.post(new Runnable() {
                            @Override public void run() {
                                sending = false;
                                if (getView() != null) status.setText("发送失败：" + desc);
                            }
                        });
                    }
                } catch (final Exception e) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            sending = false;
                            if (getView() != null) status.setText("发送失败：" + e.getMessage());
                        }
                    });
                }
            }
        });
    }

    private void toast(final String s) {
        if (getContext() != null) Toast.makeText(getContext(), s, Toast.LENGTH_SHORT).show();
    }

    @Override public void onDestroyView() {
        handler.removeCallbacksAndMessages(null);
        if (io != null) io.shutdown();
        super.onDestroyView();
    }
}

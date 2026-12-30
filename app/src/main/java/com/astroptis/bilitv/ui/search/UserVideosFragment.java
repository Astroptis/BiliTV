package com.astroptis.bilitv.ui.search;

import android.os.Bundle;
import android.os.Handler;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.astroptis.bilitv.R;
import com.astroptis.bilitv.api.DynamicApi;
import com.astroptis.bilitv.api.FeedCard;
import com.astroptis.bilitv.api.FeedQueueHolder;
import com.astroptis.bilitv.api.FollowApi;
import com.astroptis.bilitv.api.LiveApi;
import com.astroptis.bilitv.api.RelationApi;
import com.astroptis.bilitv.api.SpaceApi;
import com.astroptis.bilitv.api.TaskOutcome;
import com.astroptis.bilitv.api.TaskRepository;
import com.astroptis.bilitv.store.TokenStore;
import com.astroptis.bilitv.ui.MainActivity;
import com.astroptis.bilitv.ui.dynamic.DynamicAdapter;
import com.astroptis.bilitv.ui.focus.ListFocus;
import com.astroptis.bilitv.ui.home.FeedAdapter;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** UP 主页：关注按钮 + 分类（视频 / 动态 / 直播）。 */
public class UserVideosFragment extends Fragment {
    private static final String ARG_MID = "mid";
    private static final String ARG_NAME = "name";

    private enum Category { VIDEO, DYNAMIC, LIVE }

    private final Handler handler = new Handler();
    private ExecutorService io;
    private RecyclerView list;
    private FeedAdapter videoAdapter;
    private DynamicAdapter dynAdapter;
    private TextView title;
    private TextView status;
    private TextView followBtn;
    private TextView[] catViews;
    private long mid;
    private Category category = Category.VIDEO;
    private int page = 1;
    private String dynOffset = "";
    private boolean loading;
    private boolean end;
    private int followAttribute = -1;
    private int generation;
    private int scrollPos;

    public static UserVideosFragment newInstance(long mid, String name) {
        UserVideosFragment f = new UserVideosFragment();
        Bundle b = new Bundle();
        b.putLong(ARG_MID, mid);
        b.putString(ARG_NAME, name);
        f.setArguments(b);
        return f;
    }

    @Override public View onCreateView(LayoutInflater inf, ViewGroup parent, Bundle b) {
        View v = inf.inflate(R.layout.fragment_user_videos, parent, false);
        mid = getArguments() == null ? 0 : getArguments().getLong(ARG_MID, 0);
        String name = getArguments() == null ? "UP 主" : getArguments().getString(ARG_NAME, "UP 主");
        title = v.findViewById(R.id.up_title);
        status = v.findViewById(R.id.up_status);
        followBtn = v.findViewById(R.id.up_follow);
        title.setText(name);
        catViews = new TextView[]{
                v.findViewById(R.id.up_cat_video),
                v.findViewById(R.id.up_cat_dynamic),
                v.findViewById(R.id.up_cat_live)
        };

        list = v.findViewById(R.id.up_list);
        list.setLayoutManager(new GridLayoutManager(getContext(), 3));
        ListFocus.prepare(list);
        loading = false;
        if (videoAdapter == null) {
            videoAdapter = new FeedAdapter();
            videoAdapter.setOnOpen(new FeedAdapter.OnOpen() {
                @Override public void open(FeedCard card) {
                    FeedQueueHolder.setSource("list");
                    FeedQueueHolder.get().seekTo(card.bvid);
                    ((MainActivity) requireActivity()).openPlayer(card, false);
                }
            });
        }
        if (dynAdapter == null) {
            dynAdapter = new DynamicAdapter();
            dynAdapter.setOnOpen(new DynamicAdapter.OnOpen() {
                @Override public void open(DynamicApi.Item item) {
                    openDynamic(item);
                }
            });
        }
        list.setAdapter(adapterFor(category));
        list.addOnScrollListener(new RecyclerView.OnScrollListener() {
            @Override public void onScrolled(RecyclerView rv, int dx, int dy) {
                GridLayoutManager lm = (GridLayoutManager) rv.getLayoutManager();
                scrollPos = ListFocus.firstVisible(rv);
                int count = currentCount();
                if (count > 0 && lm.findLastVisibleItemPosition() >= count - 3) loadMore();
            }
        });

        followBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { toggleFollow(); }
        });
        catViews[0].setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { switchCategory(Category.VIDEO); }
        });
        catViews[1].setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { switchCategory(Category.DYNAMIC); }
        });
        catViews[2].setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View x) { switchCategory(Category.LIVE); }
        });
        selectCat(category);

        io = Executors.newSingleThreadExecutor();
        loadFollowState();
        if (category == Category.LIVE) {
            checkLive();
        } else if (currentCount() == 0) {
            loadMore();
        } else {
            // 从播放页/动态详情返回：保留列表与位置，焦点回到原来那张卡片
            ListFocus.restore(list, scrollPos, currentCount(),
                    ((MainActivity) requireActivity()).skipContentFocus());
        }
        return v;
    }

    private RecyclerView.Adapter<?> adapterFor(Category c) {
        return c == Category.DYNAMIC ? dynAdapter : videoAdapter;
    }

    private int currentCount() {
        return category == Category.DYNAMIC ? dynAdapter.count() : videoAdapter.count();
    }

    private void selectCat(Category c) {
        Category[] order = {Category.VIDEO, Category.DYNAMIC, Category.LIVE};
        for (int i = 0; i < order.length; i++) {
            boolean on = order[i] == c;
            catViews[i].setSelected(on);
            catViews[i].setTextColor(on ? 0xFFFF85AD : 0xFFDDDDDD);
        }
    }

    private void switchCategory(Category c) {
        if (category == c) return;
        category = c;
        generation++;
        selectCat(c);
        status.setOnClickListener(null);
        status.setFocusable(false);
        status.setText("");
        scrollPos = 0;
        if (c == Category.LIVE) {
            // 直播分类只显示“是否在直播”的状态行，不再自动跳进直播间
            list.setAdapter(null);
            checkLive();
            return;
        }
        list.setAdapter(adapterFor(c));
        end = false;
        loading = false;
        if (c == Category.DYNAMIC) {
            if (dynAdapter.count() == 0) loadMore();
            else ListFocus.restore(list, 0, dynAdapter.count(), false);
        } else {
            if (videoAdapter.count() == 0) {
                page = 1;
                loadMore();
            } else {
                ListFocus.restore(list, 0, videoAdapter.count(), false);
            }
        }
    }

    /** 直播分类：显示状态行，按 OK 进入直播间（或重新检查）。 */
    private void checkLive() {
        status.setText("检查直播状态…");
        status.setFocusable(false);
        status.setOnClickListener(null);
        final int gen = generation;
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final LiveApi.RoomInfo info = LiveApi.roomByMid(mid);
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (getView() == null || category != Category.LIVE
                                    || gen != generation) return;
                            showLiveState(info);
                        }
                    });
                } catch (final Exception e) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (getView() == null || category != Category.LIVE
                                    || gen != generation) return;
                            status.setText("直播状态获取失败：" + e.getMessage() + "（按 OK 重试）");
                            makeStatusRetry(new Runnable() {
                                @Override public void run() { checkLive(); }
                            });
                        }
                    });
                }
            }
        });
    }

    private void showLiveState(final LiveApi.RoomInfo info) {
        if (info.live && info.roomId > 0) {
            status.setText("● 正在直播：" + (info.title == null ? "" : info.title)
                    + "   按 OK 进入直播间");
            makeStatusRetry(new Runnable() {
                @Override public void run() {
                    ((MainActivity) requireActivity()).openLivePlayer(info.roomId, info.title);
                }
            });
        } else {
            status.setText("该 UP 主当前未开播（按 OK 重新检查）");
            makeStatusRetry(new Runnable() {
                @Override public void run() { checkLive(); }
            });
        }
    }

    private void makeStatusRetry(final Runnable action) {
        status.setFocusable(true);
        status.setFocusableInTouchMode(true);
        status.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (action != null) action.run();
            }
        });
        boolean empty = list == null || list.getAdapter() == null
                || list.getAdapter().getItemCount() == 0;
        if (!empty) return;   // 列表里还有内容时不要把焦点从卡片上拉走
        status.post(new Runnable() {
            @Override public void run() {
                if (getView() != null) status.requestFocus();
            }
        });
    }

    private void openDynamic(DynamicApi.Item item) {
        if (item.isLive()) {
            ((MainActivity) requireActivity()).openLivePlayer(item.roomId, item.liveTitle);
        } else if (item.isVideo()) {
            FeedCard c = new FeedCard();
            c.bvid = item.bvid;
            c.title = item.title;
            c.pic = item.cover;
            c.ownerName = item.author;
            c.ownerMid = mid;
            FeedQueueHolder.setSource("list");
            FeedQueueHolder.get().reset();
            FeedQueueHolder.get().offerPage(java.util.Collections.singletonList(c));
            ((MainActivity) requireActivity()).openPlayer(c, false);
        } else {
            ((MainActivity) requireActivity()).openDynamicDetail(item);
        }
    }

    private void loadFollowState() {
        if (TokenStore.get(requireContext()) == null) {
            followBtn.setText("关注");
            return;
        }
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final int attr = RelationApi.attribute(mid);
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (getView() == null) return;
                            followAttribute = attr;
                            followBtn.setText(RelationApi.label(attr));
                        }
                    });
                } catch (Exception ignored) {
                }
            }
        });
    }

    private void toggleFollow() {
        if (TokenStore.get(requireContext()) == null) {
            Toast.makeText(requireContext(), "请先登录", Toast.LENGTH_SHORT).show();
            return;
        }
        final boolean target = !RelationApi.isFollowing(followAttribute);
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    final TaskOutcome o = FollowApi.modify(mid, target);
                    if (o.isSuccessLike()) {
                        followAttribute = target ? 2 : 0;
                        handler.post(new Runnable() {
                            @Override public void run() {
                                if (getView() != null) {
                                    followBtn.setText(RelationApi.label(followAttribute));
                                }
                            }
                        });
                    }
                    final String msg = "关注：" + TaskRepository.describe(o);
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (getContext() != null) {
                                Toast.makeText(getContext(), msg, Toast.LENGTH_SHORT).show();
                            }
                        }
                    });
                } catch (final Exception e) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (getContext() != null) {
                                Toast.makeText(getContext(), "关注失败：" + e.getMessage(),
                                        Toast.LENGTH_SHORT).show();
                            }
                        }
                    });
                }
            }
        });
    }

    private void loadMore() {
        if (loading || end || io == null || category == Category.LIVE) return;
        loading = true;
        status.setFocusable(false);
        status.setOnClickListener(null);
        status.setText("加载中…");
        final Category cat = category;
        final int requestPage = page;
        final String requestOffset = dynOffset;
        final int gen = generation;
        io.execute(new Runnable() {
            @Override public void run() {
                try {
                    if (cat == Category.DYNAMIC) {
                        final DynamicApi.SpacePage sp = DynamicApi.space(mid, requestOffset);
                        handler.post(new Runnable() {
                            @Override public void run() {
                                if (gen != generation || category != Category.DYNAMIC) return;
                                loading = false;
                                if (getView() == null) return;
                                if (sp.items.isEmpty()) {
                                    end = true;
                                    status.setText(dynAdapter.count() == 0 ? "没有动态" : "已加载全部");
                                    return;
                                }
                                boolean first = dynAdapter.count() == 0;
                                dynOffset = sp.offset;
                                dynAdapter.append(sp.items);
                                if (!sp.hasMore) end = true;
                                status.setText("");
                                if (first && !((MainActivity) requireActivity()).skipContentFocus()) {
                                    ListFocus.focusItem(list, 0);
                                }
                            }
                        });
                    } else {
                        final List<FeedCard> cards = SpaceApi.userVideos(mid, requestPage);
                        handler.post(new Runnable() {
                            @Override public void run() {
                                if (gen != generation || category != Category.VIDEO) return;
                                loading = false;
                                if (getView() == null) return;
                                if (cards.isEmpty()) {
                                    end = true;
                                    status.setText(videoAdapter.count() == 0 ? "没有投稿" : "已加载全部");
                                    return;
                                }
                                page = requestPage + 1;
                                if (requestPage == 1) {
                                    FeedQueueHolder.setSource("list");
                                    FeedQueueHolder.get().reset();
                                    videoAdapter.submit(cards);
                                } else {
                                    videoAdapter.append(cards);
                                }
                                FeedQueueHolder.get().offerPage(cards);
                                status.setText("");
                                if (requestPage == 1
                                        && !((MainActivity) requireActivity()).skipContentFocus()) {
                                    ListFocus.focusItem(list, 0);
                                }
                            }
                        });
                    }
                } catch (final Exception e) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            if (gen != generation || category != cat) return;
                            loading = false;
                            if (getView() == null) return;
                            status.setText("加载失败：" + e.getMessage() + "（按 OK 重试）");
                            makeStatusRetry(new Runnable() {
                                @Override public void run() { loadMore(); }
                            });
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

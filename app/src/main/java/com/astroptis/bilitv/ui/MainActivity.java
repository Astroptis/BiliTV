package com.astroptis.bilitv.ui;

import android.os.Bundle;
import android.os.Handler;
import android.view.KeyEvent;
import android.view.View;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.fragment.app.Fragment;
import com.astroptis.bilitv.R;
import com.astroptis.bilitv.api.FeedCard;
import com.astroptis.bilitv.api.TaskApi;
import com.astroptis.bilitv.store.GuestMode;
import com.astroptis.bilitv.store.TokenStore;
import com.astroptis.bilitv.ui.dynamic.DynamicDetailFragment;
import com.astroptis.bilitv.ui.dynamic.DynamicFragment;
import com.astroptis.bilitv.ui.follow.FollowingFragment;
import com.astroptis.bilitv.ui.home.HomeFragment;
import com.astroptis.bilitv.ui.list.VideoListFragment;
import com.astroptis.bilitv.ui.live.LiveListFragment;
import com.astroptis.bilitv.ui.live.LivePlayerFragment;
import com.astroptis.bilitv.ui.login.LoginFragment;
import com.astroptis.bilitv.ui.player.PlayerFragment;
import com.astroptis.bilitv.ui.search.SearchFragment;
import com.astroptis.bilitv.ui.search.UserVideosFragment;
import com.astroptis.bilitv.ui.settings.SettingsFragment;
import com.astroptis.bilitv.ui.tasks.TaskCenterFragment;

/**
 * 单 Activity：左侧常驻导航栏 + 右侧内容容器。
 * 侧边栏获得焦点即切换页面（无需按 OK）；播放/登录等沉浸页面隐藏导航栏。
 */
public class MainActivity extends AppCompatActivity {
    public enum Tab { RECOMMEND, DYNAMIC, FOLLOW, LIVE, SEARCH, HISTORY, FAV, TOVIEW, TASKS, SETTINGS }

    private static final Tab[] ORDER = {Tab.RECOMMEND, Tab.DYNAMIC, Tab.FOLLOW, Tab.LIVE,
            Tab.SEARCH, Tab.HISTORY, Tab.FAV, Tab.TOVIEW, Tab.TASKS, Tab.SETTINGS};

    private final Handler handler = new Handler();
    private View navRail;
    private View pageLoading;
    private TextView[] navItems;
    private Tab currentTab = Tab.RECOMMEND;
    private Tab lastTab = Tab.RECOMMEND;
    /** 侧栏焦点最近一次移动的时间：页面据此判断“用户是不是正在扫导航”。 */
    private long lastNavFocusMs;
    private long lastSwitchMs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        navRail = findViewById(R.id.nav_rail);
        pageLoading = findViewById(R.id.page_loading);
        navItems = new TextView[]{
                findViewById(R.id.nav_recommend),
                findViewById(R.id.nav_dynamic),
                findViewById(R.id.nav_follow),
                findViewById(R.id.nav_live),
                findViewById(R.id.nav_search),
                findViewById(R.id.nav_history),
                findViewById(R.id.nav_fav),
                findViewById(R.id.nav_toview),
                findViewById(R.id.nav_tasks),
                findViewById(R.id.nav_settings)
        };
        for (int i = 0; i < ORDER.length; i++) bindNav(i, ORDER[i]);
        findViewById(R.id.nav_refresh).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Fragment f = getSupportFragmentManager()
                        .findFragmentById(R.id.fragment_container);
                if (f instanceof HomeFragment) ((HomeFragment) f).refreshFromMenu();
            }
        });
        getSupportFragmentManager().addOnBackStackChangedListener(
                new androidx.fragment.app.FragmentManager.OnBackStackChangedListener() {
                    @Override public void onBackStackChanged() {
                        // 事务是异步执行的：必须等它落地后再读当前 fragment，
                        // 否则会按“正在被替换掉的旧页面”更新侧栏高亮（表现为高亮与内容不一致）
                        handler.removeCallbacks(syncNavRunnable);
                        handler.post(syncNavRunnable);
                    }
                });

        if (savedInstanceState == null) {
            if (TokenStore.get(this) != null || GuestMode.isGuest(this)) {
                openTab(Tab.RECOMMEND, false);
                checkSessionAsync();
            } else {
                openLogin();
            }
        } else {
            syncNavVisibility();
        }
    }

    /**
     * 启动后校验登录态：cookie 过期时服务端会按游客处理，
     * 表现为「画质只有 480P」「关注/历史加载失败」，这里明确提示一次。
     */
    private void checkSessionAsync() {
        final com.astroptis.bilitv.store.Account account = TokenStore.get(this);
        if (account == null) return;
        android.util.Log.i("BiliTV", "session creds sessdata="
                + com.astroptis.bilitv.net.Session.sessdata().length()
                + " csrf=" + com.astroptis.bilitv.net.Session.csrf().length()
                + " access=" + com.astroptis.bilitv.net.Session.accessToken().length()
                + " mid=" + account.mid);
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ok;
                try {
                    ok = TaskApi.checkLogin();
                } catch (Exception e) {
                    return;                 // 网络问题不提示，避免误报
                }
                if (!ok && account.accessToken != null && !account.accessToken.isEmpty()) {
                    // 失效的 access_key 会把有效的 cookie 顶掉（服务端优先认 access_key），
                    // 先丢掉它再验一次：cookie 还活着就继续用 cookie。
                    account.accessToken = "";
                    account.refreshToken = "";
                    TokenStore.save(MainActivity.this, account);
                    android.util.Log.i("BiliTV", "access_key dropped, retry cookie auth");
                    try {
                        ok = TaskApi.checkLogin();
                    } catch (Exception e) {
                        return;
                    }
                }
                if (ok) {
                    android.util.Log.i("BiliTV", "session ok");
                    return;
                }
                android.util.Log.i("BiliTV", "session invalid: nav says not logged in");
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        android.widget.Toast.makeText(MainActivity.this,
                                "登录已失效，请重新扫码登录（否则画质最高 480P）",
                                android.widget.Toast.LENGTH_LONG).show();
                    }
                });
            }
        }, "session-check").start();
    }

    /**
     * 侧栏导航：焦点移到某项即切换页面（不用按 OK），且焦点始终留在侧栏，
     * 方便连续上下扫过多个标签；按右键才进入内容区。
     */
    private void bindNav(final int index, final Tab tab) {
        navItems[index].setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean hasFocus) {
                if (!hasFocus) return;
                lastNavFocusMs = System.currentTimeMillis();
                // 只有“按键驱动”的焦点变化才切页：从沉浸页返回时系统会自动把焦点
                // 丢给侧栏第一项，那不是用户操作，不能当成切页（否则会跳到推荐）
                if (!focusCausedByKey()) return;
                if (tab == currentTab) return;
                long now = System.currentTimeMillis();
                if (now - lastSwitchMs < 250) return;
                lastSwitchMs = now;
                openTab(tab, true);
            }
        });
        navItems[index].setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (tab != currentTab) openTab(tab, true);
            }
        });
    }

    private long lastUserKeyMs;

    /** 焦点变化是否紧跟一次真实的方向键/确认键操作。 */
    private boolean focusCausedByKey() {
        return System.currentTimeMillis() - lastUserKeyMs < 400;
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            int code = event.getKeyCode();
            // 只有「在侧栏里上下移动」才算用户主动切页。OK/左右键不记录：
            // 否则页面重建导致焦点被系统重新分配时，会被误判成一次主动切页（例如设置页按 OK 跳回首页）。
            if (code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN) {
                lastUserKeyMs = System.currentTimeMillis();
            }
        }
        return super.dispatchKeyEvent(event);
    }

    /** 用户是否正在侧栏里上下移动（500ms 内有过焦点变化）。 */
    public boolean navRecentlyMoved() {
        return System.currentTimeMillis() - lastNavFocusMs < 500;
    }

    private long immersiveExitMs;

    /** 刚从一个沉浸页（播放/直播/详情/UP 主页）返回：此时应把焦点恢复到内容区卡片。 */
    public boolean returningFromImmersive() {
        return System.currentTimeMillis() - immersiveExitMs < 1500;
    }

    /**
     * 内容页是否应该“让出”焦点：
     * 用户在侧栏扫标签时不要抢焦点；刚返回自沉浸页时则应该抢回内容区。
     */
    public boolean skipContentFocus() {
        return isNavFocused() && !returningFromImmersive();
    }

    /** 把焦点放到内容区第一个可聚焦控件（通常是第一张卡片）。 */
    private void focusFirstInContent() {
        View content = findViewById(R.id.fragment_container);
        if (content == null) return;
        View target = findFirstFocusable(content);
        if (target != null) target.requestFocus();
    }

    private static View findFirstFocusable(View root) {
        if (root == null || root.getVisibility() != View.VISIBLE) return null;
        if (root.isFocusable() && root.isShown()) return root;
        if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = findFirstFocusable(g.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    private void selectNav(Tab tab) {
        currentTab = tab;
        for (int i = 0; i < ORDER.length; i++) {
            navItems[i].setSelected(ORDER[i] == tab);
        }
    }

    public void openTab(Tab tab) { openTab(tab, false); }

    /** 切换主导航页；keepNavFocus 时保持焦点在侧边栏（焦点切换场景）。 */
    public void openTab(Tab tab, final boolean keepNavFocus) {
        android.util.Log.i("BiliTV", "openTab " + tab + " keepNavFocus=" + keepNavFocus
                + " current=" + currentTab + " backstack="
                + getSupportFragmentManager().getBackStackEntryCount());
        if (tab == currentTab && isTabFragment(tab)) return;
        Fragment f;
        switch (tab) {
            case DYNAMIC:
                if (TokenStore.get(this) == null) { requireLogin("动态需要登录"); return; }
                f = DynamicFragment.newInstance();
                break;
            case FOLLOW:
                if (TokenStore.get(this) == null) { requireLogin("关注列表需要登录"); return; }
                f = FollowingFragment.newInstance();
                break;
            case LIVE:
                f = LiveListFragment.newInstance();
                break;
            case SEARCH:
                f = SearchFragment.newInstance();
                break;
            case HISTORY:
                if (TokenStore.get(this) == null) { requireLogin("历史需要登录"); return; }
                f = VideoListFragment.newInstance(VideoListFragment.Mode.HISTORY, "");
                break;
            case FAV:
                if (TokenStore.get(this) == null) { requireLogin("收藏需要登录"); return; }
                f = VideoListFragment.newInstance(VideoListFragment.Mode.FAV, "");
                break;
            case TOVIEW:
                if (TokenStore.get(this) == null) { requireLogin("稍后再看需要登录"); return; }
                f = VideoListFragment.newInstance(VideoListFragment.Mode.TOVIEW, "");
                break;
            case TASKS:
                if (TokenStore.get(this) == null) { requireLogin("任务中心需要登录"); return; }
                f = TaskCenterFragment.newInstance();
                break;
            case SETTINGS:
                f = SettingsFragment.newInstance();
                break;
            default:
                f = HomeFragment.newInstance();
                break;
        }
        if (tab != currentTab) lastTab = currentTab;
        selectNav(tab);
        showPageLoading();
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.fragment_container, f)
                .commit();
        showNav(true);
        handler.removeCallbacks(focusFallback);
        handler.postDelayed(focusFallback, 500);
        handler.removeCallbacks(hideLoadingPoller);
        handler.postDelayed(hideLoadingPoller, 80);
        if (keepNavFocus) {
            final int index = indexOf(tab);
            handler.post(new Runnable() {
                @Override public void run() {
                    navItems[index].requestFocus();
                }
            });
        }
    }

    private static int indexOf(Tab tab) {
        for (int i = 0; i < ORDER.length; i++) if (ORDER[i] == tab) return i;
        return 0;
    }

    private void showPageLoading() {
        if (pageLoading == null) return;
        loadingSinceMs = System.currentTimeMillis();
        pageLoading.setVisibility(View.VISIBLE);
    }

    private void hidePageLoading() {
        if (pageLoading == null) return;
        handler.removeCallbacks(hideLoadingPoller);
        pageLoading.setVisibility(View.GONE);
    }

    private long loadingSinceMs;

    /** 目标页面构建完成后撤掉占位遮罩（最多等 8 秒，避免遮罩卡死）。 */
    private final Runnable hideLoadingPoller = new Runnable() {
        @Override public void run() {
            if (pageLoading == null || pageLoading.getVisibility() != View.VISIBLE) return;
            if (isTabFragment(currentTab)) {
                hidePageLoading();
                return;
            }
            if (System.currentTimeMillis() - loadingSinceMs > 8000) {
                hidePageLoading();
                return;
            }
            handler.postDelayed(this, 120);
        }
    };

    private boolean isTabFragment(Tab tab) {
        Fragment f = getSupportFragmentManager().findFragmentById(R.id.fragment_container);
        if (f == null) return false;
        switch (tab) {
            case RECOMMEND: return f instanceof HomeFragment;
            case DYNAMIC: return f instanceof DynamicFragment;
            case FOLLOW: return f instanceof FollowingFragment;
            case LIVE: return f instanceof LiveListFragment;
            case SEARCH: return f instanceof SearchFragment;
            case HISTORY:
            case FAV:
            case TOVIEW:
                // 历史/收藏/稍后再看共用 VideoListFragment，必须比对模式，
                // 否则在这三个标签之间切换会被当成“已经在当前页”而不响应
                if (!(f instanceof VideoListFragment)) return false;
                VideoListFragment.Mode want = tab == Tab.HISTORY ? VideoListFragment.Mode.HISTORY
                        : tab == Tab.FAV ? VideoListFragment.Mode.FAV
                        : VideoListFragment.Mode.TOVIEW;
                return ((VideoListFragment) f).mode() == want;
            case TASKS: return f instanceof TaskCenterFragment;
            case SETTINGS: return f instanceof SettingsFragment;
            default: return false;
        }
    }

    /** 内容页用于判断当前焦点是否在侧边栏，避免自动抢焦点。 */
    public boolean isNavFocused() {
        return navRail != null && navRail.findFocus() != null;
    }

    public void openLogin() {
        showNav(false);
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.fragment_container, LoginFragment.newInstance())
                .addToBackStack("login")
                .commit();
    }

    public void enterGuest() {
        GuestMode.setGuest(this, true);
        clearStack();
        openTab(Tab.RECOMMEND, true);
    }

    public void onLoginSuccess() {
        GuestMode.clear(this);
        clearStack();
        openTab(Tab.RECOMMEND, false);
    }

    public void logout() {
        TokenStore.clear(this);
        GuestMode.clear(this);
        clearStack();
        openLogin();
    }

    public void requireLogin(String reason) {
        android.widget.Toast.makeText(this,
                reason + "，请先登录（登录页可选「下次一定」继续浏览）",
                android.widget.Toast.LENGTH_SHORT).show();
        openLogin();
    }

    /** 供沉浸页主动返回时标记，避免返回键连发再次触发切页。 */
    public void markBackHandled() { lastBackMs = System.currentTimeMillis(); }

    /** 沉浸页返回：优先回退栈，否则回到当前主标签。 */
    public void closeImmersive() {
        markBackHandled();
        immersiveExitMs = System.currentTimeMillis();
        androidx.fragment.app.FragmentManager fm = getSupportFragmentManager();
        android.util.Log.i("BiliTV", "closeImmersive backstack=" + fm.getBackStackEntryCount()
                + " current=" + currentTab);
        // pop 后系统会立刻把焦点丢给侧栏第一项（推荐）；切页只认按键驱动的焦点变化，
        // 所以这里不需要再压时间窗
        if (fm.getBackStackEntryCount() > 0) fm.popBackStack();
        else openTab(currentTab, false);
    }

    public void openPlayer(FeedCard card) { openPlayer(card, false); }

    public void openPlayer(FeedCard card, boolean swipe) {
        android.util.Log.i("BiliTV", "openPlayer bvid=" + card.bvid + " ep=" + card.epId
                + " season=" + card.seasonId + " aid=" + card.aid + " title=" + card.title);
        showNav(false);
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.fragment_container, PlayerFragment.newInstance(card, swipe))
                .addToBackStack("player")
                .commit();
    }

    public void openComments(FeedCard card) {
        showNav(false);
        long oid = card.epId > 0 ? card.epId : card.aid;
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.fragment_container,
                        com.astroptis.bilitv.ui.comment.CommentFragment
                                .newInstance(oid, card.title))
                .addToBackStack("comments")
                .commit();
    }

    /** 楼中楼：顶部显示这条评论，下面是它的回复（返回键回到评论列表）。 */
    public void openReplies(long oid, com.astroptis.bilitv.api.CommentApi.Comment root,
                            String title) {
        if (root == null) return;
        showNav(false);
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.fragment_container,
                        com.astroptis.bilitv.ui.comment.CommentFragment
                                .newRepliesInstance(oid, title, root))
                .addToBackStack("replies")
                .commit();
    }

    public void openShare(FeedCard card) {
        if (TokenStore.get(this) == null) { requireLogin("私信分享需要登录"); return; }
        showNav(false);
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.fragment_container,
                        com.astroptis.bilitv.ui.share.ShareFragment.newInstance(card))
                .addToBackStack("share")
                .commit();
    }

    public void openDynamicDetail(com.astroptis.bilitv.api.DynamicApi.Item item) {
        showNav(false);
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.fragment_container,
                        DynamicDetailFragment.newInstance(item.author, item.title,
                                item.fullText(), item.images))
                .addToBackStack("dynamic-detail")
                .commit();
    }

    public void openUserVideos(long mid, String name) {
        android.util.Log.i("BiliTV", "openUserVideos mid=" + mid + " name=" + name);
        showNav(false);
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.fragment_container, UserVideosFragment.newInstance(mid, name))
                .addToBackStack("user-videos")
                .commit();
    }

    public void openLivePlayer(long roomId, String title) {
        android.util.Log.i("BiliTV", "openLivePlayer room=" + roomId + " title=" + title);
        showNav(false);
        getSupportFragmentManager().beginTransaction()
                .replace(R.id.fragment_container, LivePlayerFragment.newInstance(roomId, title))
                .addToBackStack("live-player")
                .commit();
    }

    public void openSearch() { openTab(Tab.SEARCH, false); }
    public void openSettings() { openTab(Tab.SETTINGS, false); }
    public void openDynamic() { openTab(Tab.DYNAMIC, false); }
    public void openLive() { openTab(Tab.LIVE, false); }
    public void openTasks() { openTab(Tab.TASKS, false); }

    public void openList(VideoListFragment.Mode mode, String keyword) {
        switch (mode) {
            case HISTORY: openTab(Tab.HISTORY, false); break;
            case FAV: openTab(Tab.FAV, false); break;
            case TOVIEW: openTab(Tab.TOVIEW, false); break;
            default: openTab(Tab.SEARCH, false); break;
        }
    }

    private void showNav(boolean visible) {
        if (navRail != null) navRail.setVisibility(visible ? View.VISIBLE : View.GONE);
        // 进入沉浸页（播放/直播/详情/登录）时撤掉切页遮罩
        if (!visible) hidePageLoading();
    }

    private final Runnable syncNavRunnable = new Runnable() {
        @Override public void run() { syncNavVisibility(); }
    };

    private void syncNavVisibility() {
        Fragment f = getSupportFragmentManager().findFragmentById(R.id.fragment_container);
        android.util.Log.i("BiliTV", "syncNav f="
                + (f == null ? "null" : f.getClass().getSimpleName())
                + " backstack=" + getSupportFragmentManager().getBackStackEntryCount()
                + " current=" + currentTab);
        boolean tabPage = f instanceof HomeFragment || f instanceof DynamicFragment
                || f instanceof FollowingFragment
                || f instanceof LiveListFragment || f instanceof SearchFragment
                || f instanceof VideoListFragment || f instanceof TaskCenterFragment
                || f instanceof SettingsFragment;
        showNav(tabPage);
        if (f instanceof HomeFragment) selectNav(Tab.RECOMMEND);
        else if (f instanceof DynamicFragment) selectNav(Tab.DYNAMIC);
        else if (f instanceof FollowingFragment) selectNav(Tab.FOLLOW);
        else if (f instanceof LiveListFragment) selectNav(Tab.LIVE);
        else if (f instanceof SearchFragment) selectNav(Tab.SEARCH);
        else if (f instanceof TaskCenterFragment) selectNav(Tab.TASKS);
        else if (f instanceof SettingsFragment) selectNav(Tab.SETTINGS);
        else if (f instanceof VideoListFragment) {
            VideoListFragment.Mode m = ((VideoListFragment) f).mode();
            selectNav(m == VideoListFragment.Mode.HISTORY ? Tab.HISTORY
                    : m == VideoListFragment.Mode.FAV ? Tab.FAV
                    : m == VideoListFragment.Mode.TOVIEW ? Tab.TOVIEW : Tab.SEARCH);
        }
        if (tabPage) {
            // 回到标签页：先把遮罩撤掉（沉浸页返回时不会走 hideLoadingPoller 的判定，
            // 否则会一直卡在「加载中…」）
            hidePageLoading();
            handler.removeCallbacks(focusFallback);
            if (getSupportFragmentManager().getBackStackEntryCount() == 0) {
                // 从沉浸页返回：优先由页面自己把焦点恢复到原来的卡片
                handler.postDelayed(focusFallback, 600);
                handler.postDelayed(new Runnable() {
                    @Override public void run() {
                        if (isFinishing()) return;
                        if (getSupportFragmentManager().getBackStackEntryCount() > 0) return;
                        // 焦点还停在侧栏（系统自动聚焦的第一项）→ 送回内容区，
                        // 侧栏高亮由 selectNav 保证与内容一致
                        if (isNavFocused()) focusFirstInContent();
                    }
                }, 260);
            } else {
                handler.postDelayed(focusFallback, 500);
            }
        }
    }

    /**
     * 兜底：若页面没有把焦点落在任何视图上（空列表、加载失败、页面未实现 requestFocus），
     * 把焦点放到当前标签，保证遥控器不会“失灵”。
     */
    private final Runnable focusFallback = new Runnable() {
        @Override public void run() {
            if (isFinishing()) return;
            if (getSupportFragmentManager().getBackStackEntryCount() > 0) return;
            View focused = getCurrentFocus();
            if (focused != null && focused.isShown() && focused.getWindowToken() != null) return;
            // 先尝试把光标放进内容区，实在没有可聚焦控件才退到侧栏
            View content = findViewById(R.id.fragment_container);
            View target = findFirstFocusable(content);
            if (target != null) {
                target.requestFocus();
                return;
            }
            if (navRail == null || navRail.getVisibility() != View.VISIBLE) return;
            navItems[indexOf(currentTab)].requestFocus();
        }
    };

    private void clearStack() {
        getSupportFragmentManager().popBackStack(
                null, androidx.fragment.app.FragmentManager.POP_BACK_STACK_INCLUSIVE);
    }

    @Override public boolean onKeyDown(int keyCode, KeyEvent event) {
        // 直播页：它没有可聚焦控件（避免焦点框挡住画面），所以 OK / MENU 都在这里路由
        Fragment liveFrag = getSupportFragmentManager().findFragmentById(R.id.fragment_container);
        if (liveFrag instanceof com.astroptis.bilitv.ui.live.LivePlayerFragment) {
            if (keyCode == KeyEvent.KEYCODE_MENU) {
                ((com.astroptis.bilitv.ui.live.LivePlayerFragment) liveFrag).askSendDanmaku();
                return true;
            }
            if (keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER) {
                ((com.astroptis.bilitv.ui.live.LivePlayerFragment) liveFrag).togglePauseOrRetry();
                return true;
            }
        }
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            Fragment current = getSupportFragmentManager()
                    .findFragmentById(R.id.fragment_container);
            // 稍后再看：菜单键移除当前选中的条目
            if (current instanceof VideoListFragment
                    && ((VideoListFragment) current).removeFocusedFromToView()) {
                return true;
            }
            if (current instanceof MenuRefreshable) {
                ((MenuRefreshable) current).onMenuRefresh();
                return true;
            }
        }
        return super.onKeyDown(keyCode, event);
    }

    private long lastBackMs;

    @Override public void onBackPressed() {
        long now = System.currentTimeMillis();
        // 防抖：播放器 pop 后的按键连发不再触发“回到首页”
        if (now - lastBackMs < 500) return;
        lastBackMs = now;
        androidx.fragment.app.FragmentManager fm = getSupportFragmentManager();
        Fragment f = fm.findFragmentById(R.id.fragment_container);
        if (f instanceof LoginFragment) {
            // 首次启动停在登录页时按 BACK：退出应用，而不是留一个空白页
            if (fm.getBackStackEntryCount() <= 1) {
                finish();
            } else {
                fm.popBackStack();
            }
            return;
        }
        if (f instanceof LivePlayerFragment) {
            closeImmersive();
            return;
        }
        if (fm.getBackStackEntryCount() > 0) {
            immersiveExitMs = System.currentTimeMillis();
            fm.popBackStack();
            return;
        }
        if (currentTab != Tab.RECOMMEND) {
            // 各页（历史/收藏/稍后再看/动态/直播/搜索/设置…）按 BACK 一律回首页，
            // 不再回到「上一次待过的标签页」——那样行为不可预测。
            openTab(Tab.RECOMMEND, true);
            return;
        }
        super.onBackPressed();
    }
}

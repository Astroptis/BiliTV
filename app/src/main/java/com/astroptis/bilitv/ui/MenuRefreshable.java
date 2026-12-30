package com.astroptis.bilitv.ui;

/**
 * 主标签页可响应遥控器菜单键（刷新/换一批）。
 * 由 MainActivity 统一分发，避免每个页面自己挂收不到按键的 OnKeyListener。
 */
public interface MenuRefreshable {
    void onMenuRefresh();
}

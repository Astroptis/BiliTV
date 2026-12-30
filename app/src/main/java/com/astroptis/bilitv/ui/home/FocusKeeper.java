package com.astroptis.bilitv.ui.home;

/** 数据刷新后恢复列表焦点到原位置（越界收敛到末尾，空表归零）。 */
public final class FocusKeeper {
    private int size;
    private int position;

    public FocusKeeper(int size) { this.size = size; }

    public void remember(int position) { this.position = position; }

    public void setSize(int size) { this.size = size; }

    public void onAdapterDataChanged() { /* size 由 setSize 注入，此处保留语义钩子 */ }

    public int restore() {
        if (size <= 0) return 0;
        if (position >= size) return size - 1;
        if (position < 0) return 0;
        return position;
    }
}

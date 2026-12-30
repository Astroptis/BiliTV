package com.astroptis.bilitv.api;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

/** 搜索历史（最多 10 条，去重，最近在前）。 */
public final class SearchHistory {
    private static final String PREF = "search_history";
    private static final String KEY = "items";
    private static final int MAX = 10;

    public static List<String> get(Context ctx) {
        String raw = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .getString(KEY, "");
        List<String> out = new ArrayList<>();
        if (raw == null || raw.isEmpty()) return out;
        for (String s : raw.split("\n")) {
            if (!s.trim().isEmpty()) out.add(s);
        }
        return out;
    }

    public static void add(Context ctx, String keyword) {
        if (keyword == null) return;
        String kw = keyword.trim();
        if (kw.isEmpty()) return;
        List<String> list = get(ctx);
        list.remove(kw);
        list.add(0, kw);
        while (list.size() > MAX) list.remove(list.size() - 1);
        StringBuilder sb = new StringBuilder();
        for (String s : list) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(s);
        }
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putString(KEY, sb.toString()).apply();
    }

    public static void clear(Context ctx) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit().clear().apply();
    }

    private SearchHistory() {}
}

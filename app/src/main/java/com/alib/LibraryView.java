package com.alib;

import android.app.Activity;
import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Process;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.*;
import java.util.*;

class LibraryView extends LinearLayout {
    private static class App {
        String label, pkg;
        Drawable icon;
        long installed;
        LauncherActivityInfo info;
    }

    private final Activity act;
    private final LauncherApps launcher;
    private final SharedPreferences prefs;
    private final List<App> apps = new ArrayList<>();
    private final LinearLayout body;
    private final EditText search;

    LibraryView(Activity a) {
        super(a);
        act = a;
        launcher = a.getSystemService(LauncherApps.class);
        prefs = a.getSharedPreferences("alib", Context.MODE_PRIVATE);
        setOrientation(VERTICAL);
        setClickable(true);
        setBackgroundColor(0xF2303038);
        setOnApplyWindowInsetsListener((v, in) -> {
            android.graphics.Insets i = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
            setPadding(dp(14), i.top + dp(8), dp(14), i.bottom);
            return in;
        });

        search = new EditText(a);
        search.setHint("Библиотека приложений");
        search.setSingleLine(true);
        search.setGravity(Gravity.CENTER);
        search.setTextColor(-1);
        search.setHintTextColor(0x99FFFFFF);
        search.setBackground(round(0x33FFFFFF, 14));
        search.setPadding(dp(16), 0, dp(16), 0);
        addView(search, new LayoutParams(-1, dp(48)));

        TextView x = text("✕ Закрыть", 14);
        x.setPadding(0, dp(10), 0, 0);
        x.setOnClickListener(v -> Hook.close(act));
        addView(x, new LayoutParams(-1, -2));

        ScrollView scroll = new ScrollView(a);
        body = new LinearLayout(a);
        body.setOrientation(VERTICAL);
        scroll.addView(body);
        addView(scroll, new LayoutParams(-1, 0, 1));

        load();
        showFolders();
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int b, int c, int d) {}
            public void onTextChanged(CharSequence s, int b, int c, int d) {}
            public void afterTextChanged(Editable e) {
                String q = e.toString().trim().toLowerCase();
                if (q.isEmpty()) { showFolders(); return; }
                List<App> found = new ArrayList<>();
                for (App x : apps) if (x.label.toLowerCase().contains(q)) found.add(x);
                showGrid(null, found);
            }
        });
    }

    private void load() {
        for (LauncherActivityInfo i : launcher.getActivityList(null, Process.myUserHandle())) {
            App x = new App();
            x.info = i;
            x.label = i.getLabel().toString();
            x.pkg = i.getApplicationInfo().packageName;
            x.icon = i.getBadgedIcon(0);
            try {
                x.installed = act.getPackageManager().getPackageInfo(x.pkg, 0).firstInstallTime;
            } catch (PackageManager.NameNotFoundException ignored) {}
            apps.add(x);
        }
        apps.sort((l, r) -> l.label.compareToIgnoreCase(r.label));
    }

    private List<App> suggestions() {
        Map<String, Long> score = new HashMap<>();
        try {
            long now = System.currentTimeMillis();
            Map<String, UsageStats> s = act.getSystemService(UsageStatsManager.class)
                    .queryAndAggregateUsageStats(now - 7L * 86400000, now);
            for (Map.Entry<String, UsageStats> e : s.entrySet())
                score.put(e.getKey(), e.getValue().getTotalTimeInForeground());
        } catch (Throwable ignored) {}
        List<App> l = new ArrayList<>(apps);
        l.sort(Comparator.<App>comparingLong(x -> prefs.getInt(x.pkg, 0))
                .thenComparingLong(x -> score.getOrDefault(x.pkg, 0L)).reversed());
        return l.subList(0, Math.min(4, l.size()));
    }

    private String category(App x) {
        String p = x.pkg.toLowerCase();
        if (p.matches(".*(telegram|whatsapp|vkontakte|viber|discord|instagram|messag|tiktok|musically|dialer|contacts).*")) return "Общение";
        if (p.matches(".*(bank|wallet|pay|money|sber|tinkoff|idamob).*")) return "Финансы";
        if (p.matches(".*(music|youtube|spotify|video|gallery|camera|photo|viper).*")) return "Медиа";
        if (p.matches(".*(market|shop|ozon|wildberries|avito|vending).*")) return "Покупки";
        switch (x.info.getApplicationInfo().category) {
            case ApplicationInfo.CATEGORY_GAME: return "Игры";
            case ApplicationInfo.CATEGORY_SOCIAL: return "Общение";
            case ApplicationInfo.CATEGORY_AUDIO:
            case ApplicationInfo.CATEGORY_VIDEO:
            case ApplicationInfo.CATEGORY_IMAGE: return "Медиа";
            case ApplicationInfo.CATEGORY_PRODUCTIVITY: return "Продуктивность";
            case ApplicationInfo.CATEGORY_MAPS: return "Путешествия";
            case ApplicationInfo.CATEGORY_NEWS: return "Чтение";
            default: return "Утилиты";
        }
    }

    private void showFolders() {
        body.removeAllViews();
        Map<String, List<App>> folders = new LinkedHashMap<>();
        folders.put("Предложения", suggestions());
        List<App> recent = new ArrayList<>(apps);
        recent.sort((l, r) -> Long.compare(r.installed, l.installed));
        folders.put("Недавно добавленные", recent.subList(0, Math.min(7, recent.size())));
        Map<String, List<App>> cats = new TreeMap<>();
        for (App x : apps) cats.computeIfAbsent(category(x), k -> new ArrayList<>()).add(x);
        folders.putAll(cats);

        LinearLayout row = null;
        int n = 0;
        for (Map.Entry<String, List<App>> f : folders.entrySet()) {
            if (n % 2 == 0) { row = new LinearLayout(act); body.addView(row); }
            row.addView(folder(f.getKey(), f.getValue()), new LayoutParams(0, -2, 1));
            n++;
        }
        if (n % 2 == 1) row.addView(new View(act), new LayoutParams(0, 1, 1));
    }

    private View folder(String name, List<App> list) {
        int screen = getResources().getDisplayMetrics().widthPixels;
        int side = (screen - dp(28)) / 2 - dp(12);
        int cell = (side - dp(20)) / 2;

        LinearLayout box = new LinearLayout(act);
        box.setOrientation(VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setPadding(0, dp(14), 0, 0);
        GridLayout g = grid(2);
        g.setBackground(round(0x2EFFFFFF, 26));
        g.setPadding(dp(10), dp(10), dp(10), dp(10));
        boolean overflow = list.size() > 4;
        for (int i = 0; i < Math.min(overflow ? 3 : 4, list.size()); i++)
            g.addView(icon(list.get(i), cell, dp(6)), cell, cell);
        if (overflow) {
            GridLayout mini = grid(2);
            for (int i = 3; i < Math.min(7, list.size()); i++) {
                ImageView m = new ImageView(act);
                m.setImageDrawable(list.get(i).icon);
                m.setPadding(dp(3), dp(3), dp(3), dp(3));
                mini.addView(m, cell / 2, cell / 2);
            }
            mini.setOnClickListener(v -> showGrid(name, list));
            g.addView(mini, cell, cell);
        }
        box.addView(g, side, side);
        TextView t = text(name, 13);
        t.setOnClickListener(v -> showGrid(name, list));
        box.addView(t);
        return box;
    }

    private void showGrid(String title, List<App> list) {
        body.removeAllViews();
        if (title != null) {
            TextView t = text("‹  " + title, 20);
            t.setPadding(0, dp(18), 0, dp(8));
            t.setOnClickListener(v -> showFolders());
            body.addView(t);
        }
        int w = (getResources().getDisplayMetrics().widthPixels - dp(28)) / 4;
        GridLayout g = grid(4);
        for (App x : list) {
            LinearLayout c = new LinearLayout(act);
            c.setOrientation(VERTICAL);
            c.setGravity(Gravity.CENTER_HORIZONTAL);
            c.addView(icon(x, w - dp(16), dp(4)));
            TextView t = text(x.label, 12);
            t.setSingleLine(true);
            t.setEllipsize(android.text.TextUtils.TruncateAt.END);
            c.addView(t, w - dp(8), -2);
            c.setPadding(0, dp(10), 0, 0);
            g.addView(c, w, -2);
        }
        body.addView(g);
    }

    private ImageView icon(App x, int size, int pad) {
        ImageView v = new ImageView(act);
        v.setImageDrawable(x.icon.getConstantState() != null
                ? x.icon.getConstantState().newDrawable() : x.icon);
        v.setPadding(pad, pad, pad, pad);
        v.setLayoutParams(new LayoutParams(size, size));
        v.setOnClickListener(c -> {
            prefs.edit().putInt(x.pkg, prefs.getInt(x.pkg, 0) + 1).apply();
            launcher.startMainActivity(x.info.getComponentName(), x.info.getUser(), null, null);
            Hook.close(act);
        });
        return v;
    }

    private GridLayout grid(int columns) {
        GridLayout g = new GridLayout(act);
        g.setColumnCount(columns);
        return g;
    }

    private TextView text(String s, int sp) {
        TextView t = new TextView(act);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(-1);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(4), 0, 0);
        return t;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}

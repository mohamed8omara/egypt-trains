package com.instinct.egytrains;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.sqlite.SQLiteDatabase;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.DatePicker;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.FilterInputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.GZIPInputStream;

/** App shell: the four tabs, the header, and the one-time first-run import. */
public class MainActivity extends Activity implements Tabs.Nav {

    private Store store;
    private final ExecutorService exec = Executors.newFixedThreadPool(3);
    private final Handler ui = new Handler(Looper.getMainLooper());

    public static final String VERSION_NAME = "1.2";

    private FrameLayout contentBox;
    private LinearLayout navBar;
    private final Tabs.Screen[] screens = new Tabs.Screen[4];
    private final LinearLayout[] navItems = new LinearLayout[4];
    private int active = -1;

    private TextView progressLabel;
    private LinearLayout progressBox;
    private ProgressBar progressBar;

    private static final int ACCENT = 0xFF087E8B;
    private static final int NAVY = 0xFF102A43;
    private static final int INK = 0xFF243B53;
    private static final int MUTED = 0xFF627D98;
    private static final int CANVAS = 0xFFF3F7FA;
    private static final int BORDER = 0xFFE1EAF0;

    private static final String SNAPSHOT_TT_DATE = "2026-12-09";
    private static final String[] NAV_LABELS = {"المنزل", "المحطات", "القطارات", "القائمة"};
    private static final String[] NAV_GLYPHS = {"🏠", "🚉", "🚆", "☰"};

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        getWindow().setStatusBarColor(NAVY);
        getWindow().setNavigationBarColor(0xFFFFFFFF);
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
        if (store.countStations() == 0) {
            FrameLayout root = new FrameLayout(this);
            progressBox = buildProgress();
            root.addView(progressBox, new FrameLayout.LayoutParams(-1, -1));
            setContentView(root);
            startImport();
        } else {
            showShell();
            ensureUpgradeData();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (contentBox == null) return;
        // The timetable can have been refreshed while we were away, and opening a train changes
        // the recently-viewed list. Rebuild the index off the UI thread, then rebuild the open tab
        // in place so the chosen stations, the class filter and the search text survive.
        final int a = active < 0 ? 0 : active;
        exec.submit(() -> {
            TrainRepo.invalidate();
            try {
                TrainRepo.get(store);
            } catch (Throwable ignored) {
            }
            ui.post(() -> {
                if (screens[a] != null) screens[a].refresh();
                else setTab(a);
            });
        });
    }

    /** Builds the timetable index in the background so the first tab opens without waiting. */
    private void warmIndex() {
        exec.submit(() -> {
            try {
                TrainRepo.get(store);
            } catch (Throwable ignored) {
            }
        });
    }

    private void showShell() {
        FrameLayout root = new FrameLayout(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackgroundColor(CANVAS);
        col.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        col.addView(header());

        contentBox = new FrameLayout(this);
        col.addView(contentBox, new LinearLayout.LayoutParams(-1, 0, 1f));

        navBar = new LinearLayout(this);
        navBar.setOrientation(LinearLayout.HORIZONTAL);
        navBar.setBackgroundColor(Color.WHITE);
        navBar.setPadding(0, dp(4), 0, dp(6));
        col.addView(navBar, new LinearLayout.LayoutParams(-1, -2));

        root.addView(col, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
        buildNav();
        warmIndex();
        setTab(0);
    }

    private View header() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(rounded(NAVY, 0, 22));
        card.setPadding(dp(18), dp(14), dp(18), dp(14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(dp(16), dp(14), dp(16), dp(6));
        card.setLayoutParams(lp);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = new TextView(this);
        t.setText("قطارات مصر 🚆");
        t.setTextSize(20);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(Color.WHITE);
        TextView s = new TextView(this);
        s.setText("المواعيد اليومية");
        s.setTextSize(12);
        s.setTextColor(0xFFD7E6EF);
        s.setPadding(0, dp(3), 0, 0);
        texts.addView(t);
        texts.addView(s);
        card.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView gear = new TextView(this);
        gear.setText("⚙");
        gear.setTextSize(19);
        gear.setTextColor(0xFF9FE7E8);
        gear.setPadding(dp(12), dp(4), dp(4), dp(4));
        gear.setOnClickListener(v -> openSettings());
        card.addView(gear);
        return card;
    }

    private void buildNav() {
        navBar.removeAllViews();
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(0, dp(6), 0, dp(4));
            TextView glyph = new TextView(this);
            glyph.setText(NAV_GLYPHS[i]);
            glyph.setTextSize(17);
            glyph.setGravity(Gravity.CENTER);
            TextView label = new TextView(this);
            label.setText(NAV_LABELS[i]);
            label.setTextSize(11);
            label.setGravity(Gravity.CENTER);
            label.setPadding(0, dp(3), 0, 0);
            item.addView(glyph);
            item.addView(label);
            item.setOnClickListener(v -> setTab(idx));
            navBar.addView(item, new LinearLayout.LayoutParams(0, -2, 1f));
            navItems[i] = item;
        }
    }

    private void styleNav(int index, boolean on) {
        LinearLayout item = navItems[index];
        if (item == null) return;
        TextView glyph = (TextView) item.getChildAt(0);
        TextView label = (TextView) item.getChildAt(1);
        glyph.setTextColor(on ? ACCENT : MUTED);
        label.setTextColor(on ? ACCENT : MUTED);
        label.setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        item.setBackgroundColor(on ? 0xFFEAF5F7 : Color.TRANSPARENT);
    }

    private void setTab(int i) {
        if (i == active) return;
        active = i;
        if (screens[i] == null) screens[i] = buildScreen(i);
        else screens[i].refresh();
        contentBox.removeAllViews();
        contentBox.addView(screens[i].view(), new FrameLayout.LayoutParams(-1, -1));
        for (int k = 0; k < 4; k++) styleNav(k, k == i);
    }

    @Override public void openSearch() {
        startActivity(new Intent(this, SearchActivity.class));
    }

    @Override public void openSettings() {
        startActivity(new Intent(this, SettingsActivity.class));
    }

    private Tabs.Screen buildScreen(int i) {
        if (i == 0) return new Tabs.HomeTab(this, store, this);
        if (i == 1) return new Tabs.StationsTab(this, store);
        if (i == 2) return new Tabs.TrainsTab(this, store);
        return new Tabs.MenuTab(this, store, this);
    }

    @Override public void refreshTabs() {
        for (Tabs.Screen s : screens) {
            if (s != null) s.refresh();
        }
    }

    private void ensureUpgradeData() {
        boolean tt = true, pr = true, st = true;
        try {
            tt = store.countTimetable() == 0 || store.getMeta("tt_date") == null;
            pr = store.countPairs() == 0;
            // An older install can hold a short station list. Top it up from the bundled snapshot
            // without touching saved pairs, history or the timetable.
            st = store.countStations() < bundledStationCount();
        } catch (Throwable ignored) {
        }
        final boolean needTt = tt;
        final boolean needPairs = pr;
        final boolean needStations = st;
        if (!needTt && !needPairs && !needStations) {
            exec.submit(this::autoRefreshOnce);
            return;
        }
        exec.submit(() -> {
            if (needStations) {
                try {
                    importStations();
                } catch (Throwable ignored) {
                }
            }
            if (needPairs) {
                try {
                    importPairs();
                } catch (Throwable ignored) {
                }
            }
            if (needTt) {
                try {
                    importTimetable();
                } catch (Throwable t) {
                    try {
                        String today = dateStr();
                        List<String[]> rows = Net.fetchTimetable(today);
                        if (rows != null && !rows.isEmpty()) {
                            store.clearTimetable();
                            store.putTimetable(rows);
                            store.setMeta("tt_date", today);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            if (needStations) {
                try {
                    TrainRepo.invalidate();
                    TrainRepo.get(store);
                } catch (Throwable ignored) {
                }
                ui.post(this::refreshTabs);
            }
            autoRefreshOnce();
        });
    }

    /** How many stations the bundled snapshot holds, so an old install can be topped up. */
    private int bundledStationCount() {
        if (bundledStations > 0) return bundledStations;
        int n = 0;
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(
                    new GZIPInputStream(getAssets().open("stations.jsonl.gz")), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) {
                if (!line.trim().isEmpty()) n++;
            }
            r.close();
        } catch (Throwable ignored) {
        }
        bundledStations = n;
        return n;
    }

    private static int bundledStations = 0;

    private void autoRefreshOnce() {
        try {
            if ("1".equals(store.getMeta("auto_refresh"))) return;
            store.setMeta("auto_refresh", "1");
        } catch (Throwable t) {
            return;
        }
        try {
            Updater.refresh(this, store, dateStr(), true, null);
        } catch (Throwable ignored) {
        }
    }

    private void importStations() throws Exception {
        ui.post(() -> { if (progressLabel != null) progressLabel.setText("تجهيز المحطات…"); });
        InputStream raw = getAssets().open("stations.jsonl.gz");
        BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(raw), "UTF-8"));
        List<Store.Station> batch = new ArrayList<>();
        String line;
        while ((line = r.readLine()) != null) {
            if (line.trim().isEmpty()) continue;
            JSONObject o = new JSONObject(line);
            batch.add(new Store.Station(o.optString("id"), o.optString("en"), o.optString("ar"), o.optInt("st") == 1));
            if (batch.size() >= 500) {
                store.putStations(batch);
                batch.clear();
            }
        }
        if (!batch.isEmpty()) store.putStations(batch);
        r.close();
    }

    private void importPairs() throws Exception {
        ui.post(() -> { if (progressLabel != null) progressLabel.setText("نسخ جداول القطارات إلى الجهاز…"); });
        InputStream raw = getAssets().open("pairs.jsonl.gz");
        long total = 445165L;
        try {
            java.io.FileDescriptor fd = null;
            total = Math.max(1, raw.available());
        } catch (Throwable ignored) {
        }
        CountingStream cs = new CountingStream(raw);
        BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(cs), "UTF-8"), 1 << 16);
        SQLiteDatabase db = store.getWritableDatabase();
        db.beginTransaction();
        String line;
        int n = 0;
        int lastPct = -1;
        try {
            while ((line = r.readLine()) != null) {
                if (line.trim().isEmpty()) continue;
                JSONObject o = new JSONObject(line);
                ContentValues cv = new ContentValues();
                cv.put("f", o.optString("f"));
                cv.put("t", o.optString("t"));
                org.json.JSONArray trArr = o.optJSONArray("tr");
                cv.put("payload", trArr == null ? "[]" : trArr.toString());
                cv.put("src", "snapshot");
                cv.put("fetched", 0L);
                db.insertWithOnConflict("pairs", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
                n++;
                if (n % 1500 == 0) {
                    int pct = (int) Math.min(99, cs.count * 100 / total);
                    if (pct != lastPct) {
                        lastPct = pct;
                        final int fp = pct;
                        final int fn = n;
                        ui.post(() -> {
                            if (progressBar != null) progressBar.setProgress(fp);
                            if (progressLabel != null) progressLabel.setText("نسخ جداول القطارات إلى الجهاز… " + fn + " مسار");
                        });
                    }
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
            r.close();
        }
        final int fn = n;
        ui.post(() -> { if (progressLabel != null) progressLabel.setText("تم تجهيز " + fn + " مسار"); });
    }

    private void importTimetable() throws Exception {
        ui.post(() -> { if (progressLabel != null) progressLabel.setText("نسخ جدول القطارات الكامل…"); });
        InputStream raw = getAssets().open("timetable.jsonl.gz");
        BufferedReader r = new BufferedReader(new InputStreamReader(new GZIPInputStream(raw), "UTF-8"), 1 << 16);
        List<String[]> batch = new ArrayList<>();
        String line;
        int n = 0;
        while ((line = r.readLine()) != null) {
            if (line.trim().isEmpty()) continue;
            JSONObject o = new JSONObject(line);
            org.json.JSONArray p = o.optJSONArray("p");
            if (p == null || p.length() < 2) continue;
            batch.add(new String[]{o.optString("n"), o.optString("ty"), p.toString()});
            n++;
            if (batch.size() >= 200) {
                store.putTimetable(batch);
                batch.clear();
                final int fn = n;
                ui.post(() -> { if (progressLabel != null) progressLabel.setText("نسخ جدول القطارات الكامل… " + fn + " قطار"); });
            }
        }
        if (!batch.isEmpty()) store.putTimetable(batch);
        r.close();
        store.setMeta("tt_date", SNAPSHOT_TT_DATE);
    }

    private LinearLayout buildProgress() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(24), dp(24), dp(24), dp(24));
        box.setBackgroundColor(CANVAS);
        TextView t = new TextView(this);
        t.setText("قطارات مصر  🚆");
        t.setTextSize(28);
        t.setTextColor(NAVY);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        progressLabel = new TextView(this);
        progressLabel.setText("تجهيز البيانات لأول مرة…");
        progressLabel.setGravity(Gravity.CENTER);
        progressLabel.setTextColor(INK);
        progressLabel.setPadding(0, dp(16), 0, dp(16));
        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setProgress(0);
        box.addView(t);
        box.addView(progressLabel);
        box.addView(progressBar, new LinearLayout.LayoutParams(-1, dp(8)));
        return box;
    }

    static class CountingStream extends FilterInputStream {
        long count = 0;
        CountingStream(InputStream in) { super(in); }
        @Override public int read() throws java.io.IOException {
            int b = super.read();
            if (b >= 0) count++;
            return b;
        }
        @Override public int read(byte[] buf, int off, int len) throws java.io.IOException {
            int n = super.read(buf, off, len);
            if (n > 0) count += n;
            return n;
        }
    }
    private void startImport() {
        exec.submit(() -> {
            boolean ok = false;
            try {
                importStations();
                importPairs();
                importTimetable();
                store.setMeta("v", "1");
                store.setMeta("imported", "1");
                ok = true;
            } catch (Throwable t) {
                ok = false;
            }
            if (!ok) {
                try {
                    ui.post(() -> progressLabel.setText("تحميل قائمة المحطات من الإنترنت…"));
                    List<Store.Station> ss = Net.fsStations(MainActivity.this);
                    if (!ss.isEmpty()) {
                        store.putStations(ss);
                        store.setMeta("imported", "partial");
                        ok = true;
                    }
                } catch (Throwable ignored) {
                }
            }
            final boolean done = ok;
            ui.post(() -> {
                if (!done) {
                    progressLabel.setText("تعذر تجهيز البيانات. اضغط هنا لإعادة المحاولة بعد التأكد من الاتصال.");
                    progressLabel.setOnClickListener(v -> startImport());
                    return;
                }
                progressBar.setProgress(100);
                showShell();
                warmIndex();
                exec.submit(MainActivity.this::autoRefreshOnce);
            });
        });
    }

    private String dateStr() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().getTime());
    }

    private GradientDrawable rounded(int color, int stroke, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        if (stroke != 0) d.setStroke(dp(1), stroke);
        return d;
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }
}

package com.instinct.egytrains;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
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
import android.widget.CheckBox;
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

public class MainActivity extends Activity {

    private Store store;
    private final ExecutorService exec = Executors.newFixedThreadPool(3);
    private final Handler ui = new Handler(Looper.getMainLooper());

    private Store.Station from, to;
    private Router router;
    private Calendar date = Calendar.getInstance();

    private TextView status, progressLabel;
    private LinearLayout results, content, progressBox;
    private ProgressBar progressBar;
    private Button btnFrom, btnTo, btnDate, btnSearch;
    private CheckBox cbBg;
    private LinearLayout recentBox;

    private static final int ACCENT = 0xFF087E8B;
    private static final int NAVY = 0xFF102A43;
    private static final int INK = 0xFF243B53;
    private static final int MUTED = 0xFF627D98;
    private static final int CANVAS = 0xFFF3F7FA;
    private static final int BORDER = 0xFFE1EAF0;
    private static final String SNAPSHOT_TT_DATE = "2026-12-09";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        getWindow().setStatusBarColor(NAVY);
        getWindow().setNavigationBarColor(0xFFFFFFFF);
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }

        FrameLayout root = new FrameLayout(this);
        content = buildContent();
        progressBox = buildProgress();
        root.addView(content, new FrameLayout.LayoutParams(-1, -1));
        root.addView(progressBox, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

        SharedPreferences p = getSharedPreferences("app", MODE_PRIVATE);
        cbBg.setChecked(p.getBoolean("bg", true));
        cbBg.setOnCheckedChangeListener((v, checked) -> {
            getSharedPreferences("app", MODE_PRIVATE).edit().putBoolean("bg", checked).apply();
            SyncService.schedule(this, checked);
        });

        if (store.countStations() == 0) {
            content.setVisibility(View.GONE);
            progressBox.setVisibility(View.VISIBLE);
            startImport();
        } else {
            progressBox.setVisibility(View.GONE);
            content.setVisibility(View.VISIBLE);
            SyncService.schedule(this, p.getBoolean("bg", true));
            ensureUpgradeData();
        }
    }

    // ---------------- first run ----------------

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
                progressBox.setVisibility(View.GONE);
                content.setVisibility(View.VISIBLE);
                SyncService.schedule(MainActivity.this, cbBg.isChecked());
            });
        });
    }

    /**
     * Runs on every launch for an install that already has stations. Pulls in anything a
     * previous version did not have (the timetable, the pairs snapshot) without touching
     * data that is already there.
     */
    private void ensureUpgradeData() {
        boolean tt = true, pr = true;
        try {
            tt = store.countTimetable() == 0 || store.getMeta("tt_date") == null;
            pr = store.countPairs() == 0;
        } catch (Throwable ignored) {
        }
        final boolean needTt = tt;
        final boolean needPairs = pr;
        if (!needTt && !needPairs) return;
        exec.submit(() -> {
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
        });
    }

    private void importStations() throws Exception {
        ui.post(() -> progressLabel.setText("تجهيز المحطات…"));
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
        ui.post(() -> progressLabel.setText("نسخ جداول القطارات إلى الجهاز…"));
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
                            progressBar.setProgress(fp);
                            progressLabel.setText("نسخ جداول القطارات إلى الجهاز… " + fn + " مسار");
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
        ui.post(() -> progressLabel.setText("تم تجهيز " + fn + " مسار"));
    }

    private void importTimetable() throws Exception {
        ui.post(() -> progressLabel.setText("نسخ جدول القطارات الكامل…"));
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
                ui.post(() -> progressLabel.setText("نسخ جدول القطارات الكامل… " + fn + " قطار"));
            }
        }
        if (!batch.isEmpty()) store.putTimetable(batch);
        r.close();
        store.setMeta("tt_date", SNAPSHOT_TT_DATE);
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

    // ---------------- ui ----------------

    private LinearLayout buildProgress() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(24), dp(24), dp(24), dp(24));
        box.setBackgroundColor(CANVAS);
        TextView t = new TextView(this);
        t.setText("قطر مصر  🚆");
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

    private LinearLayout buildContent() {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(CANVAS);
        outer.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        ScrollView scroll = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(20), dp(16), dp(24));
        scroll.addView(col);

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(20), dp(20), dp(20), dp(20));
        hero.setBackground(rounded(NAVY, 0, 22));
        TextView eyebrow = new TextView(this);
        eyebrow.setText("دليلك الذكي للسفر بالقطار");
        eyebrow.setTextSize(12);
        eyebrow.setTextColor(0xFF9FE7E8);
        TextView title = new TextView(this);
        title.setText("قطر مصر  🚆");
        title.setTextSize(27);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        title.setPadding(0, dp(5), 0, dp(3));
        TextView sub = new TextView(this);
        sub.setText("ابحث عن رحلتك، وقارن المواعيد والأسعار بسهولة");
        sub.setTextSize(13);
        sub.setTextColor(0xFFD7E6EF);
        hero.addView(eyebrow);
        hero.addView(title);
        hero.addView(sub);
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(-1, -2);
        heroLp.bottomMargin = dp(18);
        col.addView(hero, heroLp);

        TextView searchHeading = sectionTitle("احجز خط سير رحلتك");
        col.addView(searchHeading);
        btnFrom = picker("من أين هتبدأ؟ اختر محطة القيام");
        btnTo = picker("رايح فين؟ اختر محطة الوصول");
        btnFrom.setOnClickListener(v -> chooseStation(true));
        btnTo.setOnClickListener(v -> chooseStation(false));
        col.addView(btnFrom);
        col.addView(btnTo);

        Button btnSwap = new Button(this);
        btnSwap.setText("⇅  تبديل المحطتين");
        btnSwap.setAllCaps(false);
        btnSwap.setTextSize(12);
        btnSwap.setTextColor(ACCENT);
        btnSwap.setBackgroundColor(Color.TRANSPARENT);
        btnSwap.setOnClickListener(v -> {
            Store.Station tmp = from;
            from = to;
            to = tmp;
            btnFrom.setText(from == null ? "من: اختر محطة القيام" : "من: " + from.label());
            btnTo.setText(to == null ? "إلى: اختر محطة الوصول" : "إلى: " + to.label());
        });
        col.addView(btnSwap);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        btnDate = picker("📅  " + new SimpleDateFormat("dd/MM/yyyy", Locale.US).format(date.getTime()));
        btnDate.setOnClickListener(v -> pickDate());
        btnSearch = new Button(this);
        btnSearch.setText("ابحث عن القطارات  ↗");
        btnSearch.setTextColor(Color.WHITE);
        btnSearch.setTypeface(Typeface.DEFAULT_BOLD);
        btnSearch.setBackground(rounded(ACCENT, 0, 14));
        btnSearch.setOnClickListener(v -> search());
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, -2, 1f);
        lp1.setMargins(0, dp(8), dp(6), 0);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, -2, 1f);
        lp2.setMargins(dp(6), dp(8), 0, 0);
        row.addView(btnDate, lp1);
        row.addView(btnSearch, lp2);
        col.addView(row);

        TextView recentTitle = sectionTitle("عمليات البحث الأخيرة");
        recentTitle.setPadding(0, dp(16), 0, dp(4));
        col.addView(recentTitle);
        recentBox = new LinearLayout(this);
        recentBox.setOrientation(LinearLayout.VERTICAL);
        col.addView(recentBox);
        loadRecentRoutes();

        status = new TextView(this);
        status.setTextSize(13);
        status.setTextColor(INK);
        status.setPadding(0, dp(14), 0, dp(6));
        col.addView(status);

        results = new LinearLayout(this);
        results.setOrientation(LinearLayout.VERTICAL);
        col.addView(results);

        cbBg = new CheckBox(this);
        cbBg.setText("تحديث بيانات الرحلات تلقائياً عبر Wi-Fi");
        cbBg.setTextSize(13);
        LinearLayout.LayoutParams lp3 = new LinearLayout.LayoutParams(-1, -2);
        lp3.setMargins(0, dp(24), 0, 0);
        col.addView(cbBg, lp3);

        TextView note = new TextView(this);
        note.setText("الإصدار 0.5  ·  المواعيد والأسعار المعروضة تعتمد على البيانات المتاحة من نظام حجز سكك حديد مصر. قد تتغير الإتاحة والأسعار قبل تأكيد الحجز. تتوفر بيانات محفوظة لبعض المسارات للاستخدام دون إنترنت.");
        note.setTextSize(11);
        note.setTextColor(0xFF888888);
        note.setPadding(0, dp(12), 0, 0);
        col.addView(note);

        outer.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
        return outer;
    }

    private Button picker(String text) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setTextColor(INK);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
        b.setPadding(dp(16), dp(8), dp(16), dp(8));
        b.setBackground(rounded(Color.WHITE, BORDER, 14));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(10), 0, 0);
        b.setLayoutParams(lp);
        return b;
    }

    private void chooseStation(final boolean isFrom) {
        if (store.countStations() == 0) {
            Toast.makeText(this, "لم تُجهَّز المحطات بعد", Toast.LENGTH_SHORT).show();
            return;
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(12), dp(12), dp(12), 0);
        final EditText q = new EditText(this);
        q.setHint("اكتب اسم المحطة بالعربي أو الإنجليزي");
        q.setSingleLine(true);
        box.addView(q);
        final ListView lv = new ListView(this);
        final List<Store.Station> data = new ArrayList<>(store.stations(""));
        final StationAdapter ad = new StationAdapter(data);
        lv.setAdapter(ad);
        box.addView(lv, new LinearLayout.LayoutParams(-1, dp(380)));

        final AlertDialog dlg = new AlertDialog.Builder(this).setTitle("اختر المحطة").setView(box).setNegativeButton("إلغاء", null).create();
        q.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) {
                data.clear();
                data.addAll(store.stations(s.toString()));
                ad.notifyDataSetChanged();
            }
        });
        lv.setOnItemClickListener((parent, view, pos, id) -> {
            Store.Station s = data.get(pos);
            if (isFrom) { from = s; btnFrom.setText("من: " + s.label()); }
            else { to = s; btnTo.setText("إلى: " + s.label()); }
            dlg.dismiss();
        });
        dlg.show();
    }

    private class StationAdapter extends BaseAdapter {
        private final List<Store.Station> items;
        StationAdapter(List<Store.Station> items) { this.items = items; }
        public int getCount() { return items.size(); }
        public Object getItem(int i) { return items.get(i); }
        public long getItemId(int i) { return i; }
        public View getView(int i, View v, ViewGroup parent) {
            TextView t = new TextView(MainActivity.this);
            t.setPadding(dp(8), dp(12), dp(8), dp(12));
            t.setTextSize(15);
            Store.Station s = items.get(i);
            t.setText(s.ar + "  ·  " + s.en);
            return t;
        }
    }

    private void pickDate() {
        DatePickerDialog dialog = new DatePickerDialog(this, (DatePicker v, int y, int m, int d) -> {
            date.set(y, m, d, 0, 0, 0);
            btnDate.setText("📅  " + new SimpleDateFormat("dd/MM/yyyy", Locale.US).format(date.getTime()));
            btnDate.setTag("picked");
        }, date.get(Calendar.YEAR), date.get(Calendar.MONTH), date.get(Calendar.DAY_OF_MONTH));
        Calendar min = Calendar.getInstance();
        min.set(Calendar.HOUR_OF_DAY, 0);
        min.set(Calendar.MINUTE, 0);
        min.set(Calendar.SECOND, 0);
        min.set(Calendar.MILLISECOND, 0);
        dialog.getDatePicker().setMinDate(min.getTimeInMillis());
        dialog.show();
    }

    private String dateStr() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(date.getTime());
    }

    // ---------------- search ----------------

    private void search() {
        if (from == null || to == null) {
            Toast.makeText(this, "اختر محطة القيام والوصول", Toast.LENGTH_SHORT).show();
            return;
        }
        if (from.id.equals(to.id)) {
            Toast.makeText(this, "المحطتان متطابقتان", Toast.LENGTH_SHORT).show();
            return;
        }
        final String f = from.id, t = to.id, ds = dateStr();
        store.touchRecent(f, t);
        loadRecentRoutes();
        status.setText("جارٍ البحث عن أفضل الرحلات…");
        results.removeAllViews();
        btnSearch.setEnabled(false);
        btnSearch.setAlpha(0.7f);

        exec.submit(() -> {
          try {
            Store.Pair cached = store.getPair(f, t);
            List<Model.Train> local = cached == null ? null : Model.parsePayload(cached.payload);
            if (local != null) {
                final List<Model.Train> cl = local;
                final Store.Pair cp = cached;
                ui.post(() -> render(cl, cp.fetched == 0 ? "جدول محفوظ دون تحديث مباشر" : "بيانات محفوظة · آخر تحديث " + ago(cp.fetched)));
            }
            if (local == null) {
                String remote = Net.fsGetPair(MainActivity.this, f, t);
                if (remote != null) {
                    store.putPair(f, t, remote, "firestore");
                    final List<Model.Train> rl = Model.parsePayload(remote);
                    ui.post(() -> render(rl, "من قاعدة البيانات المشتركة"));
                    local = rl;
                }
            }
            List<Model.Train> live = Net.enrFetch(f, t, ds);
            if (live != null && live.isEmpty()) {
                List<Router.Journey> js = findJourneys(f, t);
                if (!js.isEmpty()) {
                    final List<Router.Journey> jl = js;
                    final Map<String, String> labels = journeyLabels(js);
                    ui.post(() -> renderJourneys(jl, labels, "من جدول القطارات · السعر غير متاح من النظام"));
                    return;
                }
                List<Model.Train> same = sameLine(f, t, ds);
                if (!same.isEmpty()) {
                    final List<Model.Train> sl = same;
                    ui.post(() -> render(sl, "على نفس الخط من جدول القطارات · السعر غير متاح من النظام"));
                    return;
                }
            }
            if (live != null) {
                String payload = Model.toPayload(live);
                Store.Pair before = store.getPair(f, t);
                boolean changed = before == null || !before.payload.equals(payload);
                store.putPair(f, t, payload, "live");
                store.touchRecent(f, t);
                if (changed) Net.fsPutPair(MainActivity.this, f, t, payload, ds);
                final List<Model.Train> ll = live;
                ui.post(() -> render(ll, "مباشر من نظام حجز سكك حديد مصر"));
            } else if (local == null) {
                List<Router.Journey> js = findJourneys(f, t);
                if (!js.isEmpty()) {
                    final List<Router.Journey> jl = js;
                    final Map<String, String> labels = journeyLabels(js);
                    ui.post(() -> renderJourneys(jl, labels, "بدون اتصال · من جدول القطارات المحفوظ"));
                } else {
                    ui.post(() -> status.setText("لا يوجد اتصال ولا بيانات محفوظة لهذا المسار"));
                }
            }
          } catch (Throwable error) {
            ui.post(() -> status.setText("حصلت مشكلة أثناء البحث. حاول مرة أخرى."));
          } finally {
            ui.post(() -> { btnSearch.setEnabled(true); btnSearch.setAlpha(1f); });
          }
        });
    }


    // ---------------- routing over the daily timetable ----------------

    private Router router() {
        Router r = router;
        if (r != null && r.trainCount() > 0) return r;
        try {
            r = new Router(store.timetable());
            if (r.trainCount() > 0) router = r;
        } catch (Throwable ignored) {
        }
        return r;
    }

    private int departAfter() {
        Calendar now = Calendar.getInstance();
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(now.getTime());
        if (!dateStr().equals(today)) return 0;
        return now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
    }

    private List<Router.Journey> findJourneys(String f, String t) {
        List<Router.Journey> out = new ArrayList<>();
        try {
            Router r = router();
            if (r != null) out = r.search(f, t, Router.MAX_LEGS, departAfter(), 3);
        } catch (Throwable ignored) {
        }
        return out;
    }

    private Map<String, String> journeyLabels(List<Router.Journey> journeys) {
        List<String> ids = new ArrayList<>();
        for (Router.Journey j : journeys) {
            for (Router.Leg leg : j.legs) {
                ids.add(leg.from);
                ids.add(leg.to);
            }
        }
        return store.stationLabels(ids);
    }

    private static String hm(int minute) {
        int day = minute / 1440;
        int m = minute % 1440;
        String s = String.format(Locale.US, "%02d:%02d", m / 60, m % 60);
        return day > 0 ? s + " (اليوم التالي)" : s;
    }

    private String stationName(Map<String, String> labels, String id) {
        String n = labels.get(id);
        return n == null ? id : n;
    }

    private void renderJourneys(List<Router.Journey> journeys, Map<String, String> labels, String src) {
        results.removeAllViews();
        status.setText("✦  " + src + "  ·  " + journeys.size() + " رحلة");
        TextView note = new TextView(this);
        note.setText("مفيش قطار واحد مباشر على نظام الحجز للمسار ده، والجدول فيه رحلة بتحويلة. الأوقات من جدول القطارات.");
        note.setTextSize(13);
        note.setTextColor(MUTED);
        note.setPadding(dp(4), dp(4), dp(4), dp(2));
        results.addView(note);
        for (Router.Journey j : journeys) results.addView(journeyCard(j, labels));
    }

    private View journeyCard(final Router.Journey j, final Map<String, String> labels) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(17), dp(15), dp(17), dp(15));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), BORDER);
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(10), 0, 0);
        card.setLayoutParams(lp);

        String title;
        if (j.legs.size() == 1) title = "قطار مباشر";
        else if (j.legs.size() == 2) title = "رحلة بتحويلة واحدة";
        else title = "رحلة بتحويلتين";
        TextView head = new TextView(this);
        head.setText(title);
        head.setTypeface(Typeface.DEFAULT_BOLD);
        head.setTextSize(16);
        head.setTextColor(NAVY);
        card.addView(head);

        TextView total = new TextView(this);
        String first = hm(j.legs.get(0).dep);
        String last = hm(j.legs.get(j.legs.size() - 1).arr);
        total.setText("◷  " + first + "   ←   " + last + "\n" + Model.dur(j.totalMin) + "   ·   " + j.legs.size() + " قطار");
        total.setTextSize(15);
        total.setTextColor(ACCENT);
        total.setPadding(0, dp(8), 0, dp(10));
        card.addView(total);

        for (int i = 0; i < j.legs.size(); i++) {
            Router.Leg leg = j.legs.get(i);
            if (i > 0) {
                Router.Leg prev = j.legs.get(i - 1);
                int wait = leg.dep - prev.arr;
                TextView ch = new TextView(this);
                ch.setText("↳  تحويلة في " + stationName(labels, leg.from) + " · انتظار " + wait + " دقيقة");
                ch.setTextSize(13);
                ch.setTextColor(0xFFB26A00);
                ch.setPadding(0, dp(6), 0, dp(6));
                card.addView(ch);
            }
            LinearLayout legBox = new LinearLayout(this);
            legBox.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable lb = new GradientDrawable();
            lb.setColor(CANVAS);
            lb.setCornerRadius(dp(12));
            legBox.setBackground(lb);
            legBox.setPadding(dp(12), dp(10), dp(12), dp(10));

            TextView t1 = new TextView(this);
            String type = leg.type == null || leg.type.isEmpty() ? "" : " · " + leg.type;
            t1.setText("قطار " + leg.train + type);
            t1.setTypeface(Typeface.DEFAULT_BOLD);
            t1.setTextSize(15);
            t1.setTextColor(NAVY);
            legBox.addView(t1);

            TextView t2 = new TextView(this);
            t2.setText("من " + stationName(labels, leg.from) + "  " + hm(leg.dep)
                    + "\nإلى " + stationName(labels, leg.to) + "  " + hm(leg.arr));
            t2.setTextSize(14);
            t2.setTextColor(INK);
            t2.setPadding(0, dp(5), 0, 0);
            legBox.addView(t2);

            TextView t3 = new TextView(this);
            t3.setText(Model.dur(leg.arr - leg.dep) + "   ·   " + leg.stops() + " محطة على الطريق");
            t3.setTextSize(12);
            t3.setTextColor(MUTED);
            t3.setPadding(0, dp(4), 0, 0);
            legBox.addView(t3);

            card.addView(legBox);
        }

        TextView price = new TextView(this);
        price.setText("السعر غير متاح من النظام — يُشترى من المحطة");
        price.setTextSize(13);
        price.setTextColor(0xFF777777);
        price.setPadding(0, dp(9), 0, 0);
        card.addView(price);

        TextView hint = new TextView(this);
        hint.setText("اضغط لعرض محطات التوقف وأوقات الوصول والقيام");
        hint.setTextSize(11);
        hint.setTextColor(MUTED);
        hint.setPadding(0, dp(8), 0, 0);
        card.addView(hint);
        card.setOnClickListener(v -> showJourneyStops(j, labels));
        return card;
    }

    private void showJourneyStops(final Router.Journey j, final Map<String, String> labels) {
        exec.submit(() -> {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < j.legs.size(); i++) {
                Router.Leg leg = j.legs.get(i);
                if (i > 0) sb.append("\n— تحويلة في ").append(stationName(labels, leg.from)).append(" —\n\n");
                sb.append("قطار ").append(leg.train).append("\n");
                String ptsJson = null;
                try {
                    ptsJson = store.timetablePoints(leg.train);
                } catch (Throwable ignored) {
                }
                if (ptsJson != null) {
                    try {
                        org.json.JSONArray pts = new org.json.JSONArray(ptsJson);
                        List<String> ids = new ArrayList<>();
                        for (int k = leg.fromStop; k <= leg.toStop && k < pts.length(); k++) {
                            ids.add(pts.getJSONArray(k).optString(0, ""));
                        }
                        Map<String, String> names = store.stationLabels(ids);
                        for (int k = leg.fromStop; k <= leg.toStop && k < pts.length(); k++) {
                            org.json.JSONArray p = pts.getJSONArray(k);
                            String id = p.optString(0, "");
                            String nm = names.get(id);
                            sb.append(p.optString(1)).append("  وصول   ").append(p.optString(2)).append("  قيام   ")
                              .append(nm == null ? id : nm).append("\n");
                        }
                    } catch (Exception ignored) {
                    }
                }
                sb.append("\n");
            }
            final String body = sb.toString().trim();
            ui.post(() -> new AlertDialog.Builder(MainActivity.this)
                    .setTitle(j.legs.size() == 1 ? "محطات الرحلة" : "محطات الرحلة · " + j.legs.size() + " قطار")
                    .setMessage(body.isEmpty() ? "تفاصيل المحطات غير متاحة" : body)
                    .setPositiveButton("تم", null)
                    .show());
        });
    }

    private void loadRecentRoutes() {
        if (recentBox == null) return;
        recentBox.removeAllViews();
        List<String[]> routes = store.recent(5);
        if (routes.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("عمليات البحث السابقة هتظهر هنا");
            empty.setTextSize(12);
            empty.setTextColor(0xFF888888);
            recentBox.addView(empty);
            return;
        }
        for (String[] route : routes) {
            Store.Station a = store.station(route[0]);
            Store.Station b = store.station(route[1]);
            if (a == null || b == null) continue;
            Button item = new Button(this);
            item.setAllCaps(false);
            item.setTextSize(13);
            item.setTextColor(INK);
            item.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
            item.setPadding(dp(14), dp(8), dp(14), dp(8));
            item.setBackground(rounded(Color.WHITE, BORDER, 12));
            item.setText(a.ar + "   ←   " + b.ar);
            item.setOnClickListener(v -> {
                from = a;
                to = b;
                btnFrom.setText("من: " + a.label());
                btnTo.setText("إلى: " + b.label());
                search();
            });
            recentBox.addView(item, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    private static String ago(long ts) {
        long m = (System.currentTimeMillis() - ts) / 60000L;
        if (m < 1) return "الآن";
        if (m < 60) return "قبل " + m + " دقيقة";
        long h = m / 60;
        if (h < 24) return "قبل " + h + " ساعة";
        return "قبل " + (h / 24) + " يوم";
    }

    /** Trains whose route passes through both stations in order, from the daily timetable. */
    private List<Model.Train> sameLine(String f, String t, String ds) {
        List<Model.Train> out = new ArrayList<>();
        try {
            if (store.countTimetable() == 0) {
                importTimetable();
            }
        } catch (Throwable ignored) {
        }
        try {
            if (!ds.equals(store.getMeta("tt_date"))) {
                List<String[]> rows = Net.fetchTimetable(ds);
                if (rows != null && !rows.isEmpty()) {
                    store.clearTimetable();
                    store.putTimetable(rows);
                    store.setMeta("tt_date", ds);
                }
            }
            for (String[] row : store.timetable()) {
                try {
                    org.json.JSONArray pts = new org.json.JSONArray(row[2]);
                    int i = -1, k = -1;
                    for (int x = 0; x < pts.length(); x++) {
                        String id = pts.getJSONArray(x).optString(0, "");
                        if (i < 0 && id.equals(f)) i = x;
                        else if (i >= 0 && id.equals(t)) { k = x; break; }
                    }
                    if (i >= 0 && k > i) {
                        Model.Train tr = Model.segment(row[0], row[1], pts, i, k);
                        if (tr != null) out.add(tr);
                    }
                } catch (Exception ignored) {
                }
            }
            java.util.Collections.sort(out, (a, b) -> Model.mins(a.dep) - Model.mins(b.dep));
        } catch (Throwable ignored) {
        }
        return out;
    }

    private void render(List<Model.Train> trains, String src) {
        results.removeAllViews();
        status.setText("✦  " + src + "  ·  " + trains.size() + " قطار متاح");
        if (trains.isEmpty()) {
            TextView t = new TextView(this);
            t.setText("مش لاقيين قطارات مباشرة بين المحطتين في التاريخ ده. جرّب تاريخاً آخر أو راجع المحطات.");
            t.setPadding(dp(4), dp(20), dp(4), 0);
            t.setTextSize(15);
            results.addView(t);
            return;
        }
        for (Model.Train tr : trains) results.addView(card(tr));
    }

    private View card(final Model.Train tr) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(17), dp(15), dp(17), dp(15));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), BORDER);
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(10), 0, 0);
        card.setLayoutParams(lp);

        TextView head = new TextView(this);
        String type = tr.type == null || tr.type.isEmpty() ? "" : " · " + tr.type;
        head.setText("قطار " + tr.name + type);
        head.setTypeface(Typeface.DEFAULT_BOLD);
        head.setTextSize(16);
        head.setTextColor(NAVY);
        card.addView(head);

        TextView times = new TextView(this);
        times.setText("◷  " + tr.dep + "   ←   " + tr.arr + (tr.nextDay ? "  (اليوم التالي)" : "") + "\n" + Model.dur(tr.durMin) + "   ·   " + tr.km + " كم");
        times.setTextSize(15);
        times.setTextColor(ACCENT);
        times.setPadding(0, dp(8), 0, dp(9));
        card.addView(times);

        if (tr.classes.isEmpty()) {
            TextView t = new TextView(this);
            t.setText("السعر غير متاح من النظام — يُشترى من المحطة");
            t.setTextSize(13);
            t.setTextColor(0xFF777777);
            card.addView(t);
        }
        if (tr.minPrice() > 0) {
            TextView starting = new TextView(this);
            starting.setText("أقل سعر ظاهر يبدأ من " + Model.money(tr.minPrice()) + " ج.م");
            starting.setTextSize(13);
            starting.setTypeface(Typeface.DEFAULT_BOLD);
            starting.setTextColor(0xFF087E63);
            starting.setPadding(0, dp(3), 0, dp(5));
            card.addView(starting);
        }
        for (Model.Cls c : tr.classes) {
            TextView t = new TextView(this);
            t.setText("•  " + c.ar + " (" + c.name + ")   —   " + Model.money(c.price) + " ج.م");
            t.setTextSize(14);
            t.setTextColor(INK);
            t.setPadding(0, dp(2), 0, dp(2));
            card.addView(t);
        }

        TextView hint = new TextView(this);
        hint.setText("اضغط لعرض محطات التوقف  ·  تفاصيل الرحلة");
        hint.setTextSize(11);
        hint.setTextColor(MUTED);
        hint.setPadding(0, dp(8), 0, 0);
        card.addView(hint);
        card.setOnClickListener(v -> showStops(tr));
        return card;
    }

    private void showStops(final Model.Train tr) {
        if (tr.stops.size() < 2) {
            new AlertDialog.Builder(MainActivity.this)
                    .setTitle("محطات التوقف غير متاحة")
                    .setMessage("بيانات محطات هذا القطار غير موجودة في النسخة المحفوظة. اتصل بالإنترنت وابحث عن الرحلة مرة أخرى لتحديث تفاصيل المسار.")
                    .setPositiveButton("حسناً", null)
                    .show();
            return;
        }
        exec.submit(() -> {
            final StringBuilder sb = new StringBuilder();
            String ptsJson = null;
            try {
                ptsJson = store.timetablePoints(tr.name);
            } catch (Throwable ignored) {
            }
            boolean timed = false;
            if (ptsJson != null) {
                try {
                    org.json.JSONArray pts = new org.json.JSONArray(ptsJson);
                    List<String> ids = new ArrayList<>();
                    for (int i = 0; i < pts.length(); i++) ids.add(pts.getJSONArray(i).optString(0, ""));
                    Map<String, String> names = store.stationLabels(ids);
                    for (int i = 0; i < pts.length(); i++) {
                        org.json.JSONArray p = pts.getJSONArray(i);
                        String id = p.optString(0, "");
                        String nm = names.get(id);
                        sb.append(p.optString(1)).append("  ").append(p.optString(2)).append("   ")
                          .append(nm == null ? id : nm).append("\n");
                    }
                    timed = sb.length() > 0;
                } catch (Exception ignored) {
                }
            }
            if (!timed) {
                Map<String, String> names = store.stationLabels(tr.stops);
                for (String id : tr.stops) {
                    String nm = names.get(id);
                    sb.append(nm == null ? id : nm).append("\n");
                }
            }
            final String body = sb.toString();
            final boolean withTimes = timed;
            ui.post(() -> new AlertDialog.Builder(MainActivity.this)
                    .setTitle("قطار " + tr.name + (withTimes ? " · وصول / قيام / المحطة" : " · " + tr.stops.size() + " محطة"))
                    .setMessage(body)
                    .setPositiveButton("تم", null)
                    .show());
        });
    }

    private TextView sectionTitle(String value) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(16);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(NAVY);
        t.setPadding(0, dp(8), 0, dp(5));
        return t;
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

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

/** Search screen: the station pickers, the date, and the direct trains the booking system returns. */
public class SearchActivity extends Activity {

    private Store store;
    private final ExecutorService exec = Executors.newFixedThreadPool(2);
    private final Handler ui = new Handler(Looper.getMainLooper());

    private Store.Station from, to;
    private Calendar date = Calendar.getInstance();

    private TextView status;
    private LinearLayout results;
    private Button btnFrom, btnTo, btnDate, btnSearch;
    private LinearLayout recentBox;

    private static final int ACCENT = 0xFF087E8B;
    private static final int NAVY = 0xFF102A43;
    private static final int INK = 0xFF243B53;
    private static final int MUTED = 0xFF627D98;
    private static final int CANVAS = 0xFFF3F7FA;
    private static final int BORDER = 0xFFE1EAF0;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        getWindow().setStatusBarColor(NAVY);
        getWindow().setNavigationBarColor(0xFFFFFFFF);
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }
        setContentView(buildContent());
    }

    private LinearLayout buildContent() {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(CANVAS);
        outer.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        ScrollView scroll = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(14), dp(16), dp(24));
        scroll.addView(col);

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setPadding(dp(18), dp(16), dp(18), dp(16));
        hero.setBackground(rounded(NAVY, 0, 22));
        TextView back = new TextView(this);
        back.setText("→  رجوع");
        back.setTextSize(13);
        back.setTextColor(0xFF9FE7E8);
        back.setTypeface(Typeface.DEFAULT_BOLD);
        back.setPadding(0, 0, 0, dp(6));
        back.setOnClickListener(v -> finish());
        hero.addView(back);
        TextView title = new TextView(this);
        title.setText("ابحث عن رحلة");
        title.setTextSize(24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        hero.addView(title);
        TextView sub = new TextView(this);
        sub.setText("اختار المحطات والتاريخ وشوف القطارات المتاحة");
        sub.setTextSize(12);
        sub.setTextColor(0xFFD7E6EF);
        sub.setPadding(0, dp(4), 0, 0);
        hero.addView(sub);
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(-1, -2);
        heroLp.bottomMargin = dp(10);
        col.addView(hero, heroLp);

        col.addView(sectionTitle("احجز خط سير رحلتك"));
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

        TextView note = new TextView(this);
        note.setText("الإصدار " + MainActivity.VERSION_NAME + "  ·  المواعيد والأسعار المعروضة تعتمد على البيانات المتاحة من نظام حجز سكك حديد مصر. قد تتغير الإتاحة والأسعار قبل تأكيد الحجز.");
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
        TextView legend = new TextView(this);
        legend.setText("● محطة رئيسية   ·   ○ محطة فرعية");
        legend.setTextSize(11);
        legend.setTextColor(MUTED);
        legend.setPadding(dp(4), dp(2), dp(4), dp(6));
        box.addView(legend);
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
            TextView t = new TextView(SearchActivity.this);
            t.setPadding(dp(8), dp(12), dp(8), dp(12));
            t.setTextSize(15);
            Store.Station s = items.get(i);
            t.setText((s.starter ? "● " : "○ ") + s.ar + "  ·  " + s.en);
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
                String remote = Net.fsGetPair(SearchActivity.this, f, t);
                if (remote != null) {
                    store.putPair(f, t, remote, "firestore");
                    final List<Model.Train> rl = Model.parsePayload(remote);
                    ui.post(() -> render(rl, "من قاعدة البيانات المشتركة"));
                    local = rl;
                }
            }
            List<Model.Train> live = Net.enrFetch(f, t, ds);
            if (live != null && live.isEmpty()) {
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
                if (changed) Net.fsPutPair(SearchActivity.this, f, t, payload, ds);
                final List<Model.Train> ll = live;
                ui.post(() -> render(ll, "مباشر من نظام حجز سكك حديد مصر"));
            } else if (local == null) {
                ui.post(() -> status.setText("لا يوجد اتصال ولا بيانات محفوظة لهذا المسار"));
            }
          } catch (Throwable error) {
            ui.post(() -> status.setText("حصلت مشكلة أثناء البحث. حاول مرة أخرى."));
          } finally {
            ui.post(() -> { btnSearch.setEnabled(true); btnSearch.setAlpha(1f); });
          }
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

    private List<Model.Train> sameLine(String f, String t, String ds) {
        List<Model.Train> out = new ArrayList<>();
        try {
            if (store.countTimetable() == 0) {
                try {
                    List<String[]> rows = Net.fetchTimetable(ds);
                    if (rows != null && !rows.isEmpty()) {
                        store.clearTimetable();
                        store.putTimetable(rows);
                        store.setMeta("tt_date", ds);
                    }
                } catch (Throwable ignored) {
                }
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
                    TrainRepo.invalidate();
                }
            }
            // The station index answers "which trains call at both" without walking the table.
            TrainRepo repo = TrainRepo.get(store);
            for (TrainRepo.TrainInfo ti : repo.between(f, t)) {
                try {
                    org.json.JSONArray pts = new org.json.JSONArray(ti.pts);
                    Model.Train tr = Model.segment(ti.name, ti.type, pts, ti.pos(f), ti.pos(t));
                    if (tr != null) out.add(tr);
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
        String type = tr.type == null || tr.type.isEmpty() ? "" : " · " + TrainRepo.key(tr.type);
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
        try {
            store.touchViewed(tr.name);
        } catch (Throwable ignored) {
        }
        // When the full timetable has this train, open the real stop-by-stop screen. Trains that
        // only came back from the booking API fall through to the stop list we can build here.
        if (TrainRepo.get(store).byName(tr.name) != null) {
            TrainActivity.open(this, tr.name);
            return;
        }
        if (tr.stops.size() < 2) {
            new AlertDialog.Builder(SearchActivity.this)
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
            ui.post(() -> new AlertDialog.Builder(SearchActivity.this)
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

package com.instinct.egytrains;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.content.Context;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * One train, every stop on its route, with the arrival and departure at each stop.
 *
 * This is the screen behind every train row in the app, so a person can always see what a train
 * actually does between its first and last station instead of only the two ends.
 */
public class TrainActivity extends Activity {

    public static final String EXTRA_NAME = "train_name";

    private Store store;

    public static void open(Activity a, String trainName) {
        android.content.Intent i = new android.content.Intent(a, TrainActivity.class);
        i.putExtra(EXTRA_NAME, trainName);
        a.startActivity(i);
    }

    private String appliedTheme = "";

    @Override
    protected void onResume() {
        super.onResume();
        if (!appliedTheme.isEmpty() && !Ui.key(this).equals(appliedTheme)) recreate();
    }

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Ui.scaled(base));
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        appliedTheme = Ui.chrome(this);
        Ui.installFont(this);
        store = new Store(this);
        String name = getIntent() == null ? null : getIntent().getStringExtra(EXTRA_NAME);
        TrainRepo repo = TrainRepo.get(store);
        TrainRepo.TrainInfo t = repo.byName(name);
        if (t == null) {
            setContentView(missing(name));
            return;
        }
        try {
            store.touchViewed(t.name);
        } catch (Throwable ignored) {
        }
        setContentView(build(repo, t));
    }

    private View missing(String name) {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(Ui.CANVAS);
        outer.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        outer.setPadding(dp(16), dp(20), dp(16), dp(20));

        TextView back = new TextView(this);
        back.setText("→  رجوع");
        back.setTextSize(13);
        back.setTextColor(Ui.ACCENT);
        back.setTypeface(Typeface.DEFAULT_BOLD);
        back.setPadding(0, 0, 0, dp(14));
        back.setOnClickListener(v -> finish());
        outer.addView(back);

        TextView msg = Ui.text(this, "مش لاقيين القطار " + (name == null ? "" : name)
                + " في الجدول المحفوظ على الجهاز. حدّث البيانات من الإعدادات وجرّب تاني.", 14, Ui.INK, false);
        outer.addView(msg);
        return outer;
    }

    private View build(TrainRepo repo, TrainRepo.TrainInfo t) {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(Ui.CANVAS);
        outer.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

        outer.addView(header(repo, t));

        ScrollView scroll = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(16), 0, dp(16), dp(24));
        scroll.addView(body);

        LinearLayout table = new LinearLayout(this);
        table.setOrientation(LinearLayout.VERTICAL);
        table.setBackground(Ui.rounded(this, Ui.CARD, Ui.BORDER, 18));
        table.setPadding(dp(4), dp(4), dp(4), dp(6));
        table.addView(headerRow());

        int last = t.stops - 1;
        for (int i = 0; i < t.stops; i++) {
            table.addView(stopRow(repo, t, i, last));
            if (i < last) table.addView(divider());
        }
        body.addView(table);

        TextView note = Ui.text(this, "المواعيد من جدول قطارات سكك حديد مصر المحفوظ داخل التطبيق. "
                + "القطار اللي بيعدّي نص الليل مواعيده بتظهر بعد منتصف الليل ومكتوب جنبها (اليوم التالي).", 11, Ui.MUTED, false);
        note.setPadding(dp(4), dp(14), dp(4), 0);
        body.addView(note);

        outer.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        return outer;
    }

    private View header(TrainRepo repo, TrainRepo.TrainInfo t) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundColor(Ui.HEADER);
        card.setPadding(dp(20), dp(14), dp(20), dp(16));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, 0, 0, dp(10));
        card.setLayoutParams(lp);

        TextView back = new TextView(this);
        back.setText("→  رجوع");
        back.setTextSize(13);
        back.setTextColor(0xFF9FE7E8);
        back.setTypeface(Typeface.DEFAULT_BOLD);
        back.setPadding(0, 0, 0, dp(8));
        back.setOnClickListener(v -> finish());
        card.addView(back);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = Ui.text(this, "قطار " + t.name, 23, Color.WHITE, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, -2, 1f);
        titleLp.setMarginEnd(dp(12));
        titleRow.addView(title, titleLp);

        TextView type = Ui.text(this, TrainRepo.key(t.type), 11, 0xFF102A43, true);
        type.setBackground(rounded(0xFF9FE7E8, 0, 10));
        type.setPadding(dp(9), dp(4), dp(9), dp(4));
        titleRow.addView(type);
        card.addView(titleRow);

        TextView route = Ui.text(this, repo.label(t.fromId) + "  ←  " + repo.label(t.toId), 13, 0xFFD7E6EF, false);
        route.setPadding(0, dp(6), 0, 0);
        card.addView(route);

        String summary = "قيام " + TrainRepo.hm(t.dep) + "  ·  وصول " + TrainRepo.hm(t.arr)
                + "  ·  " + t.stops + " محطة";
        String d = TrainRepo.dur(t.arr - t.dep);
        if (!d.isEmpty()) summary = summary + "  ·  " + d;
        int totalKm = t.stopKm.get(t.stopKm.size() - 1);
        if (totalKm > 0) summary = summary + "  ·  " + totalKm + " كم";
        TextView times = Ui.text(this, summary, 12, 0xFF9FE7E8, true);
        times.setPadding(0, dp(8), 0, 0);
        card.addView(times);
        return card;
    }

    private View headerRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(8), dp(10), dp(8), dp(4));
        row.addView(col("المحطة", 2.6f, Ui.MUTED, 11, false));
        row.addView(col("وصول", 1.2f, Ui.MUTED, 11, false));
        row.addView(col("قيام", 1.2f, Ui.MUTED, 11, false));
        row.addView(col("وقوف", 0.9f, Ui.MUTED, 11, false));
        row.addView(col("كم من السابقة", 1.0f, Ui.MUTED, 11, false));
        return row;
    }

    private View stopRow(TrainRepo repo, TrainRepo.TrainInfo t, int i, int last) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(8), dp(9), dp(8), dp(9));
        boolean end = i == 0 || i == last;

        TextView name = Ui.text(this, repo.label(t.stopIds.get(i)), end ? 13 : 12, end ? Ui.NAVY : Ui.INK, end);
        int kmHere = t.stopKm.get(i);
        TextView fromStart = Ui.text(this, kmHere < 0 ? "" : kmHere + " كم من البداية", 10, Ui.MUTED, false);
        LinearLayout nameBox = new LinearLayout(this);
        nameBox.setOrientation(LinearLayout.VERTICAL);
        nameBox.addView(name);
        if (kmHere >= 0) nameBox.addView(fromStart);
        nameBox.setLayoutParams(new LinearLayout.LayoutParams(0, -2, 2.6f));

        String arr = t.hasArr.get(i) ? TrainRepo.hm(t.stopArr.get(i)).replace(" (اليوم التالي)", "\n(اليوم التالي)") : "—";
        String dep = t.hasDep.get(i) ? TrainRepo.hm(t.stopDep.get(i)).replace(" (اليوم التالي)", "\n(اليوم التالي)") : "—";
        // Real stay at the stop: departure minus arrival, as the timetable gives them. Not shown at the two ends.
        int stay = t.stopDep.get(i) - t.stopArr.get(i);
        String stayText = (i == 0 || i == last || !t.hasArr.get(i) || !t.hasDep.get(i)) ? "—"
                : (stay <= 0 ? "أقل من د" : stay + " د");
        // Distance from the previous stop: the difference of the cumulative km the timetable gives.
        int segKm = -1;
        if (i > 0 && t.stopKm.get(i) >= 0 && t.stopKm.get(i - 1) >= 0 && t.stopKm.get(i) >= t.stopKm.get(i - 1)) {
            segKm = t.stopKm.get(i) - t.stopKm.get(i - 1);
        }
        if (i == 0 && t.stopKm.get(0) >= 0) segKm = 0; // first stop: nothing before it
        String kmText = segKm < 0 ? "—" : String.valueOf(segKm);

        row.addView(nameBox);
        row.addView(col(arr, 1.2f, end ? Ui.INK : Ui.MUTED, 11, end));
        row.addView(col(dep, 1.2f, end ? Ui.INK : Ui.MUTED, 11, end));
        row.addView(col(stayText, 0.9f, Ui.MUTED, 11, false));
        row.addView(col(kmText, 1.0f, Ui.MUTED, 11, false));
        return row;
    }

    private View divider() {
        View v = new View(this);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, Math.max(1, dp(1)));
        lp.setMargins(dp(8), 0, dp(8), 0);
        v.setLayoutParams(lp);
        v.setBackgroundColor(Ui.BORDER);
        return v;
    }

    private TextView col(String value, float weight, int color, int size, boolean bold) {
        TextView t = Ui.text(this, value, size, color, bold);
        t.setGravity(Gravity.CENTER);
        t.setLayoutParams(new LinearLayout.LayoutParams(0, -2, weight));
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

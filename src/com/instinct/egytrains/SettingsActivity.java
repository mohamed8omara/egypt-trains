package com.instinct.egytrains;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Settings surface. For now it holds the database update. */
public class SettingsActivity extends Activity {

    private static final int ACCENT = 0xFF087E8B;
    private static final int NAVY = 0xFF102A43;
    private static final int INK = 0xFF243B53;
    private static final int MUTED = 0xFF627D98;
    private static final int CANVAS = 0xFFF3F7FA;
    private static final int BORDER = 0xFFE1EAF0;

    private final ExecutorService exec = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());

    private Store store;
    private Button btnUpdate;
    private TextView status;
    private boolean running;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        getWindow().setStatusBarColor(NAVY);
        getWindow().setNavigationBarColor(0xFFFFFFFF);
        setContentView(build());
    }

    private LinearLayout build() {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(CANVAS);
        outer.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        outer.setPadding(dp(16), dp(20), dp(16), dp(20));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(20), dp(18), dp(20), dp(18));
        header.setBackground(rounded(NAVY, 0, 22));

        LinearLayout backRow = new LinearLayout(this);
        backRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView back = new TextView(this);
        back.setText("→  رجوع");
        back.setTextSize(13);
        back.setTextColor(0xFF9FE7E8);
        back.setTypeface(Typeface.DEFAULT_BOLD);
        back.setPadding(0, 0, 0, dp(8));
        back.setOnClickListener(v -> finish());
        backRow.addView(back);
        header.addView(backRow);

        TextView title = new TextView(this);
        title.setText("الإعدادات");
        title.setTextSize(25);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setTextColor(Color.WHITE);
        header.addView(title);

        TextView sub = new TextView(this);
        sub.setText("تحديث بيانات التطبيق متى ما حبيت");
        sub.setTextSize(13);
        sub.setTextColor(0xFFD7E6EF);
        sub.setPadding(0, dp(4), 0, 0);
        header.addView(sub);

        LinearLayout.LayoutParams headerLp = new LinearLayout.LayoutParams(-1, -2);
        headerLp.bottomMargin = dp(18);
        outer.addView(header, headerLp);

        ScrollView scroll = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(col);

        btnUpdate = new Button(this);
        btnUpdate.setText("⟳  تحديث قاعدة البيانات");
        btnUpdate.setAllCaps(false);
        btnUpdate.setTextSize(15);
        btnUpdate.setTextColor(ACCENT);
        btnUpdate.setTypeface(Typeface.DEFAULT_BOLD);
        btnUpdate.setBackground(rounded(Color.WHITE, BORDER, 14));
        btnUpdate.setOnClickListener(v -> update());
        col.addView(btnUpdate, new LinearLayout.LayoutParams(-1, -2));

        status = new TextView(this);
        status.setTextSize(12);
        status.setTextColor(INK);
        status.setPadding(dp(4), dp(10), dp(4), 0);
        status.setText(Updater.freshnessText(store));
        col.addView(status);

        TextView note = new TextView(this);
        note.setText("التحديث بينزّل جدول القطارات والمسارات المحفوظة من جديد. لو النت قطع أثناء التحديث، البيانات القديمة تفضل موجودة.");
        note.setTextSize(11);
        note.setTextColor(MUTED);
        note.setPadding(dp(4), dp(18), dp(4), 0);
        col.addView(note);

        TextView version = new TextView(this);
        version.setText("الإصدار " + MainActivity.VERSION_NAME);
        version.setTextSize(11);
        version.setTextColor(0xFF888888);
        version.setPadding(dp(4), dp(14), dp(4), 0);
        col.addView(version);

        outer.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        return outer;
    }

    private void update() {
        if (running) return;
        running = true;
        btnUpdate.setEnabled(false);
        btnUpdate.setAlpha(0.6f);
        status.setText("جارٍ تحديث قاعدة البيانات…");
        String date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Calendar.getInstance().getTime());
        Updater.start(this, store, date, exec, ui, false, new Updater.Callback() {
            @Override
            public void progress(String text) {
                status.setText(text);
            }

            @Override
            public void finished(String line) {
                running = false;
                btnUpdate.setEnabled(true);
                btnUpdate.setAlpha(1f);
                status.setText(line + "\n" + Updater.freshnessText(store));
            }
        });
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

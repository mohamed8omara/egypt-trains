package com.instinct.egytrains;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.content.Context;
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


    private final ExecutorService exec = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());

    private Store store;
    private Button btnUpdate;
    private TextView status;
    private TextView updStatus;
    private boolean running;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(Ui.scaled(base));
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.chrome(this);
        Ui.installFont(this);
        store = new Store(this);
        setContentView(build());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (updStatus != null) updStatus.setText(AppUpdate.statusLine(this));
    }

    private LinearLayout build() {
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setBackgroundColor(Ui.CANVAS);
        outer.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        outer.setPadding(0, 0, 0, dp(20));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(dp(20), dp(18), dp(20), dp(18));
        header.setBackgroundColor(Ui.HEADER);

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
        col.setPadding(dp(16), 0, dp(16), 0);
        scroll.addView(col);

        btnUpdate = new Button(this);
        btnUpdate.setText("⟳  تحديث قاعدة البيانات");
        btnUpdate.setAllCaps(false);
        btnUpdate.setTextSize(15);
        btnUpdate.setTextColor(Ui.ACCENT);
        btnUpdate.setTypeface(Typeface.DEFAULT_BOLD);
        btnUpdate.setBackground(rounded(Ui.CARD, Ui.BORDER, 14));
        btnUpdate.setOnClickListener(v -> update());
        col.addView(btnUpdate, new LinearLayout.LayoutParams(-1, -2));

        status = new TextView(this);
        status.setTextSize(12);
        status.setTextColor(Ui.INK);
        status.setPadding(dp(4), dp(10), dp(4), 0);
        status.setText(Updater.freshnessText(store));
        col.addView(status);

        // 2.3: in-app updates straight from the GitHub releases, the same shape as صَلِّ.
        TextView updLbl = new TextView(this);
        updLbl.setText("التحديثات");
        updLbl.setTextSize(14);
        updLbl.setTypeface(Typeface.DEFAULT_BOLD);
        updLbl.setTextColor(Ui.NAVY);
        updLbl.setPadding(dp(4), dp(22), dp(4), dp(8));
        col.addView(updLbl);

        Button btnCheck = new Button(this);
        btnCheck.setText("⬆  تحقق من التحديثات");
        btnCheck.setAllCaps(false);
        btnCheck.setTextSize(15);
        btnCheck.setTextColor(Ui.ACCENT);
        btnCheck.setTypeface(Typeface.DEFAULT_BOLD);
        btnCheck.setBackground(rounded(Ui.CARD, Ui.BORDER, 14));
        btnCheck.setOnClickListener(v -> AppUpdate.check(this, true));
        col.addView(btnCheck, new LinearLayout.LayoutParams(-1, -2));

        updStatus = new TextView(this);
        updStatus.setTextSize(12);
        updStatus.setTextColor(Ui.MUTED);
        updStatus.setPadding(dp(4), dp(8), dp(4), dp(4));
        updStatus.setText(AppUpdate.statusLine(this));
        col.addView(updStatus);

        android.widget.Switch autoUpd = new android.widget.Switch(this);
        autoUpd.setText("تحقق تلقائي كل يوم");
        autoUpd.setTextSize(14);
        autoUpd.setTextColor(Ui.INK);
        autoUpd.setChecked(AppUpdate.autoEnabled(this));
        autoUpd.setPadding(dp(4), dp(8), dp(4), dp(4));
        autoUpd.setOnCheckedChangeListener((btn, checked) -> AppUpdate.setAutoEnabled(this, checked));
        col.addView(autoUpd, new LinearLayout.LayoutParams(-1, -2));

        TextView themeLbl = new TextView(this);
        themeLbl.setText("المظهر");
        themeLbl.setTextSize(14);
        themeLbl.setTypeface(Typeface.DEFAULT_BOLD);
        themeLbl.setTextColor(Ui.NAVY);
        themeLbl.setPadding(dp(4), dp(22), dp(4), dp(8));
        col.addView(themeLbl);
        LinearLayout themeRow = new LinearLayout(this);
        themeRow.setOrientation(LinearLayout.HORIZONTAL);
        String cur = Ui.mode(this);
        String[][] opts = {{"auto", "تلقائي"}, {"light", "فاتح"}, {"dark", "غامق"}};
        for (String[] o : opts) {
            boolean on = o[0].equals(cur);
            Button bt = new Button(this);
            bt.setText(o[1]);
            bt.setAllCaps(false);
            bt.setTextSize(14);
            bt.setTypeface(Typeface.DEFAULT_BOLD);
            bt.setTextColor(on ? Color.WHITE : Ui.INK);
            bt.setBackground(rounded(on ? Ui.ACCENT : Ui.CARD, on ? 0 : Ui.BORDER, 14));
            bt.setOnClickListener(v -> {
                Ui.setMode(this, o[0]);
                recreate();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            themeRow.addView(bt, lp);
        }
        col.addView(themeRow, new LinearLayout.LayoutParams(-1, -2));

        TextView fontLbl = new TextView(this);
        fontLbl.setText("حجم الخط");
        fontLbl.setTextSize(14);
        fontLbl.setTypeface(Typeface.DEFAULT_BOLD);
        fontLbl.setTextColor(Ui.NAVY);
        fontLbl.setPadding(dp(4), dp(18), dp(4), dp(8));
        col.addView(fontLbl);
        LinearLayout fontRow = new LinearLayout(this);
        fontRow.setOrientation(LinearLayout.HORIZONTAL);
        String curF = String.valueOf(Ui.fontMult(this));
        String[][] fopts = {{"1.0", "عادي"}, {"1.15", "كبير"}, {"1.3", "أكبر"}};
        for (String[] o : fopts) {
            boolean on = o[0].equals(curF);
            Button fb = new Button(this);
            fb.setText(o[1]);
            fb.setAllCaps(false);
            fb.setTextSize(14);
            fb.setTypeface(Typeface.DEFAULT_BOLD);
            fb.setTextColor(on ? Color.WHITE : Ui.INK);
            fb.setBackground(rounded(on ? Ui.ACCENT : Ui.CARD, on ? 0 : Ui.BORDER, 14));
            fb.setOnClickListener(v -> {
                Ui.setFontMult(this, o[0]);
                recreate();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1f);
            lp.setMargins(dp(3), 0, dp(3), 0);
            fontRow.addView(fb, lp);
        }
        col.addView(fontRow, new LinearLayout.LayoutParams(-1, -2));

        TextView note = new TextView(this);
        note.setText("التحديث بينزّل جدول القطارات والمسارات المحفوظة من جديد. لو النت قطع أثناء التحديث، البيانات القديمة تفضل موجودة.");
        note.setTextSize(11);
        note.setTextColor(Ui.MUTED);
        note.setPadding(dp(4), dp(18), dp(4), 0);
        col.addView(note);

        TextView version = new TextView(this);
        version.setText("الإصدار " + MainActivity.VERSION_NAME);
        version.setTextSize(11);
        version.setTextColor(Ui.MUTED);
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

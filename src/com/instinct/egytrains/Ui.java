package com.instinct.egytrains;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Shared look for the tab screens, in the same navy and teal as the search screen. */
public class Ui {

    public static final int ACCENT = 0xFF087E8B;
    public static final int NAVY = 0xFF102A43;
    public static final int INK = 0xFF243B53;
    public static final int MUTED = 0xFF627D98;
    public static final int CANVAS = 0xFFF3F7FA;
    public static final int BORDER = 0xFFE1EAF0;

    public static int dp(Context c, int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, c.getResources().getDisplayMetrics());
    }

    public static GradientDrawable rounded(Context c, int color, int stroke, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radius));
        if (stroke != 0) d.setStroke(dp(c, 1), stroke);
        return d;
    }

    public static TextView text(Context c, String value, int size, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    public static TextView sectionTitle(Context c, String value) {
        TextView t = text(c, value, 15, NAVY, true);
        t.setPadding(0, dp(c, 16), 0, dp(c, 6));
        return t;
    }

    public static LinearLayout tableHeader(Context c) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(c, 8), dp(c, 10), dp(c, 8), dp(c, 4));
        row.addView(column(c, "بيانات القطار", 3f, MUTED, 11, false));
        row.addView(column(c, "قيام", 1.3f, MUTED, 11, false));
        row.addView(column(c, "وصول", 1.3f, MUTED, 11, false));
        row.addView(column(c, "محطات", 0.9f, MUTED, 11, false));
        return row;
    }

    public static TextView column(Context c, String value, float weight, int color, int size, boolean bold) {
        TextView t = text(c, value, size, color, bold);
        t.setGravity(Gravity.CENTER);
        t.setLayoutParams(new LinearLayout.LayoutParams(0, -2, weight));
        return t;
    }

    public static View chip(Context c, String label, int count, boolean active, View.OnClickListener click) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER);
        box.setBackground(rounded(c, active ? ACCENT : Color.WHITE, active ? 0 : BORDER, 12));
        box.setPadding(dp(c, 10), dp(c, 6), dp(c, 10), dp(c, 6));
        TextView l = text(c, label, 12, active ? Color.WHITE : INK, true);
        TextView n = text(c, String.valueOf(count), 12, active ? Color.WHITE : ACCENT, true);
        n.setPadding(dp(c, 6), 0, 0, 0);
        box.addView(l);
        box.addView(n);
        box.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(0, dp(c, 6), dp(c, 8), dp(c, 6));
        box.setLayoutParams(lp);
        return box;
    }

    /** One row of a train table: route, departure, arrival, number of stops. */
    public static View trainRow(Context c, final TrainRepo.TrainInfo t, String fromName, String toName,
                                int dep, int arr, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(rounded(c, Color.WHITE, BORDER, 16));
        row.setPadding(dp(c, 10), dp(c, 10), dp(c, 10), dp(c, 10));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.setMargins(0, dp(c, 7), 0, 0);
        row.setLayoutParams(rlp);

        LinearLayout mid = new LinearLayout(c);
        mid.setOrientation(LinearLayout.VERTICAL);
        TextView name = text(c, t.name + (t.type.isEmpty() ? "" : " · " + TrainRepo.key(t.type)), 14, NAVY, true);
        TextView route = text(c, fromName + " ← " + toName, 11, MUTED, false);
        route.setPadding(0, dp(c, 3), 0, 0);
        mid.addView(name);
        mid.addView(route);
        row.addView(mid, new LinearLayout.LayoutParams(0, -2, 3f));

        row.addView(column(c, TrainRepo.hm(dep), 1.3f, INK, 12, true));
        row.addView(column(c, TrainRepo.hm(arr), 1.3f, INK, 12, true));
        row.addView(column(c, String.valueOf(t.stops), 0.9f, MUTED, 12, false));

        row.setOnClickListener(click);
        return row;
    }
}

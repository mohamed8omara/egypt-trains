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

    public static int ACCENT = 0xFF087E8B;
    public static int NAVY = 0xFF102A43;      // primary text colour (light: deep navy, dark: near white)
    public static int INK = 0xFF243B53;
    public static int MUTED = 0xFF627D98;
    public static int CANVAS = 0xFFF3F7FA;
    public static int BORDER = 0xFFE1EAF0;
    public static int CARD = 0xFFFFFFFF;      // card and bar surface
    public static int HEADER = 0xFF102A43;    // the navy header blocks and status bar
    public static int NAVSEL = 0xFFEAF5F7;    // selected bottom-nav item
    public static int GREEN = 0xFF087E63;
    public static boolean DARK = false;

    private static android.graphics.Typeface FONT_REG, FONT_BOLD;

    private static void loadFonts(Context c) {
        if (FONT_REG != null) return;
        try {
            FONT_REG = android.graphics.Typeface.createFromAsset(c.getAssets(), "fonts/khebrat-regular.ttf");
            FONT_BOLD = android.graphics.Typeface.createFromAsset(c.getAssets(), "fonts/khebrat-bold.ttf");
        } catch (Throwable t) {
            FONT_REG = null;
            FONT_BOLD = null;
        }
    }

    /** Sets the bundled font on every text view under root (bold stays bold). Safe to call repeatedly. */
    public static void fontify(View root) {
        if (root == null) return;
        loadFonts(root.getContext());
        if (FONT_REG == null) return;
        if (root instanceof TextView) {
            TextView tv = (TextView) root;
            android.graphics.Typeface cur = tv.getTypeface();
            if (cur != FONT_REG && cur != FONT_BOLD) {
                boolean bold = cur != null && cur.isBold();
                tv.setTypeface(bold ? FONT_BOLD : FONT_REG);
            }
        }
        if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) fontify(g.getChildAt(i));
        }
    }

    /** Keeps the font applied as screens rebuild their content. */
    public static void installFont(final android.app.Activity a) {
        final View decor = a.getWindow().getDecorView();
        fontify(decor);
        decor.getViewTreeObserver().addOnGlobalLayoutListener(() -> fontify(decor));
    }

    /** AlertDialog builder whose dialogs use the app font. */
    public static class FB extends android.app.AlertDialog.Builder {
        public FB(Context c, int theme) { super(c, theme); }

        @Override
        public android.app.AlertDialog create() {
            final android.app.AlertDialog d = super.create();
            d.setOnShowListener(x -> {
                final View v = d.getWindow().getDecorView();
                fontify(v);
                v.getViewTreeObserver().addOnGlobalLayoutListener(() -> fontify(v));
            });
            return d;
        }
    }

    /** "1.0", "1.15" or "1.3": multiplier on the phone's font size. */
    public static float fontMult(Context c) {
        String m = c.getSharedPreferences("ui", Context.MODE_PRIVATE).getString("fontsize", "1.0");
        try { return Float.parseFloat(m); } catch (Exception e) { return 1.0f; }
    }

    public static void setFontMult(Context c, String m) {
        c.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putString("fontsize", m).apply();
    }

    /** Use from attachBaseContext so every sp size in the app scales. */
    public static Context scaled(Context base) {
        float mult = fontMult(base);
        android.content.res.Configuration cfg = new android.content.res.Configuration(base.getResources().getConfiguration());
        cfg.fontScale = cfg.fontScale * mult;
        return base.createConfigurationContext(cfg);
    }

    /** Identity of what this screen was built with: theme plus font size. */
    public static String key(Context c) {
        return (isDark(c) ? "dark" : "light") + "|" + fontMult(c);
    }

    /** "auto" (follow the phone), "light" or "dark". */
    public static String mode(Context c) {
        String m = c.getSharedPreferences("ui", Context.MODE_PRIVATE).getString("theme", "auto");
        return m == null ? "auto" : m;
    }

    public static void setMode(Context c, String m) {
        c.getSharedPreferences("ui", Context.MODE_PRIVATE).edit().putString("theme", m).apply();
    }

    public static boolean isDark(Context c) {
        String m = mode(c);
        if (m.equals("dark")) return true;
        if (m.equals("light")) return false;
        int night = c.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        return night == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    /** Picks the palette for this context. Call before building any view. Returns the screen key. */
    public static String apply(Context c) {
        DARK = isDark(c);
        if (DARK) {
            ACCENT = 0xFF3CC4D0; NAVY = 0xFFE6EEF5; INK = 0xFFC9D6E2; MUTED = 0xFF8FA6BC;
            CANVAS = 0xFF0D1823; BORDER = 0xFF2A4059; CARD = 0xFF162636; HEADER = 0xFF123049;
            NAVSEL = 0xFF1F3B54; GREEN = 0xFF4CD6A8;
        } else {
            ACCENT = 0xFF087E8B; NAVY = 0xFF102A43; INK = 0xFF243B53; MUTED = 0xFF627D98;
            CANVAS = 0xFFF3F7FA; BORDER = 0xFFE1EAF0; CARD = 0xFFFFFFFF; HEADER = 0xFF102A43;
            NAVSEL = 0xFFEAF5F7; GREEN = 0xFF087E63;
        }
        return key(c);
    }

    /** Palette plus status bar and navigation bar for an activity. Returns the screen key. */
    public static String chrome(android.app.Activity a) {
        String k = apply(a);
        a.getWindow().setStatusBarColor(HEADER);
        a.getWindow().setNavigationBarColor(CARD);
        // The app theme is a Light one, so its action bar stays near-white in dark mode unless recoloured.
        android.app.ActionBar bar = a.getActionBar();
        if (bar != null && DARK) {
            bar.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(CARD));
            android.text.SpannableString t = new android.text.SpannableString(String.valueOf(a.getTitle()));
            t.setSpan(new android.text.style.ForegroundColorSpan(NAVY), 0, t.length(), 0);
            bar.setTitle(t);
        }
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            int f = a.getWindow().getDecorView().getSystemUiVisibility();
            if (DARK) f &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            else f |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            a.getWindow().getDecorView().setSystemUiVisibility(f);
        }
        return k;
    }

    public static int dialogTheme() {
        return DARK ? android.R.style.Theme_DeviceDefault_Dialog_Alert
                    : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert;
    }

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
        loadFonts(c);
        if (FONT_REG != null) t.setTypeface(bold ? FONT_BOLD : FONT_REG);
        else if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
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
        box.setBackground(rounded(c, active ? ACCENT : CARD, active ? 0 : BORDER, 12));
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
        row.setBackground(rounded(c, CARD, BORDER, 16));
        row.setPadding(dp(c, 10), dp(c, 10), dp(c, 10), dp(c, 10));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(-1, -2);
        rlp.setMargins(0, dp(c, 7), 0, 0);
        row.setLayoutParams(rlp);

        LinearLayout mid = new LinearLayout(c);
        mid.setOrientation(LinearLayout.VERTICAL);
        TextView name = text(c, t.name + (t.type.isEmpty() ? "" : " · " + TrainRepo.key(t.type)), 14, NAVY, true);
        TextView route = text(c, fromName + " ← " + toName, 11, MUTED, false);
        route.setPadding(0, dp(c, 3), 0, 0);
        mid.setPaddingRelative(0, 0, dp(c, 8), 0);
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

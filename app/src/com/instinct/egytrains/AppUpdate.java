package com.instinct.egytrains;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.ColorDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * In-app update from GitHub releases, the same shape as صَلِّ: read the newest release, compare the
 * versionCode carried in the APK asset name, show the release notes, download the APK once into the
 * phone's Downloads folder and hand it to the system installer. Nothing installs silently: the phone
 * always shows its own install prompt.
 */
public final class AppUpdate {
    static final String API = "https://api.github.com/repos/mohamed8omara/egypt-trains/releases/latest";
    static final String UA = "EgyptTrains";

    static final String K_CODE = "upd_code", K_PATH = "upd_path", K_ASSET = "upd_asset",
            K_SAVED = "upd_saved", K_TRY = "upd_try", K_AUTO = "upd_auto";

    private AppUpdate() {
    }

    /** A release worth offering: its versionCode, tag, name, notes and the APK to fetch. */
    static final class Rel {
        int code;
        String tag = "", name = "", notes = "", url = "", asset = "";
    }

    static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences("update", 0);
    }

    /** Arabic by default, English when the phone is set to English. */
    static String t(String ar, String en) {
        String lang = Locale.getDefault().getLanguage();
        return lang != null && lang.toLowerCase(Locale.US).startsWith("en") ? en : ar;
    }

    static int curCode(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    static String curName(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "";
        }
    }

    /** The newest APK attached to a GitHub release JSON, or null when there is none. */
    static Rel parse(String js) {
        try {
            JSONObject o = new JSONObject(js);
            Rel r = new Rel();
            r.tag = o.optString("tag_name", "");
            String name = o.optString("name", r.tag);
            r.name = name == null || name.isEmpty() ? r.tag : name;
            String notes = o.optString("body", "");
            r.notes = notes == null ? "" : notes.trim();
            JSONArray a = o.optJSONArray("assets");
            if (a != null) {
                for (int i = 0; i < a.length(); i++) {
                    JSONObject x = a.optJSONObject(i);
                    if (x == null) continue;
                    String n = x.optString("name", "");
                    int code = codeOf(n);
                    if (code > r.code) {
                        r.code = code;
                        r.url = x.optString("browser_download_url", "");
                        r.asset = n;
                    }
                }
            }
            if (r.code <= 0 || r.url.isEmpty()) return null;
            return r;
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * The versionCode carried in an APK asset name: the last all-digit dash-separated token.
     * egypt-trains-2.4-24.apk → 24 · 2a-dl-0.3.2.apk → 0 (no code).
     */
    static int codeOf(String name) {
        if (name == null) return 0;
        String lower = name.toLowerCase(Locale.US);
        if (!lower.endsWith(".apk")) return 0;
        String[] parts = lower.substring(0, lower.length() - 4).split("[-_]");
        for (int i = parts.length - 1; i >= 0; i--) {
            String part = parts[i];
            if (part.isEmpty() || part.length() > 6) continue;
            boolean digits = true;
            for (int j = 0; j < part.length(); j++) {
                if (!Character.isDigit(part.charAt(j))) { digits = false; break; }
            }
            if (digits) return Integer.parseInt(part);
        }
        return 0;
    }

    // ---- one download per version: remembered by versionCode, checked on disk, cleared once installed
    static boolean recorded(Context c, int code) {
        if (code <= 0 || prefs(c).getInt(K_CODE, 0) != code) return false;
        try {
            File f = new File(prefs(c).getString(K_PATH, ""));
            return f.isFile() && f.length() > 1000000;
        } catch (Exception e) {
            return false;
        }
    }

    static boolean haveFile(Context c, int code) {
        if (!recorded(c, code)) return false;
        return verified(c, new File(prefs(c).getString(K_PATH, "")), code);
    }

    /** A cached APK is only trusted when it is really this app, this version, signed like the installed one. */
    static boolean verified(Context c, File f, int code) {
        try {
            if (f == null || !f.isFile() || f.length() < 1000000) return false;
            android.content.pm.PackageManager pm = c.getPackageManager();
            int flags = Build.VERSION.SDK_INT >= 28
                    ? android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES
                    : android.content.pm.PackageManager.GET_SIGNATURES;
            android.content.pm.PackageInfo pi = pm.getPackageArchiveInfo(f.getPath(), flags);
            if (pi == null || pi.packageName == null) return false;
            if (!pi.packageName.equals(c.getPackageName())) return false;
            int vc = Build.VERSION.SDK_INT >= 28 ? (int) pi.getLongVersionCode() : pi.versionCode;
            if (code > 0 && vc != code) return false;
            byte[] mine = signerOf(pm.getPackageInfo(c.getPackageName(), flags));
            byte[] theirs = signerOf(pi);
            return mine != null && theirs != null && java.util.Arrays.equals(mine, theirs);
        } catch (Exception e) {
            return false;
        }
    }

    static byte[] signerOf(android.content.pm.PackageInfo pi) {
        try {
            android.content.pm.Signature[] ss;
            if (Build.VERSION.SDK_INT >= 28) {
                android.content.pm.SigningInfo si = pi.signingInfo;
                if (si == null) return null;
                ss = si.hasMultipleSigners() ? si.getApkContentsSigners() : si.getSigningCertificateHistory();
            } else {
                ss = pi.signatures;
            }
            if (ss == null || ss.length == 0) return null;
            return java.security.MessageDigest.getInstance("SHA-256").digest(ss[0].toByteArray());
        } catch (Exception e) {
            return null;
        }
    }

    static void clearDownload(Context c) {
        try {
            File f = new File(prefs(c).getString(K_PATH, ""));
            if (f.isFile()) f.delete();
        } catch (Exception ignored) {
        }
        prefs(c).edit().remove(K_CODE).remove(K_PATH).remove(K_ASSET).remove(K_SAVED).apply();
    }

    static void remember(Context c, int code, File f, String asset, boolean inDownloads) {
        prefs(c).edit().putInt(K_CODE, code).putString(K_PATH, f.getPath()).putString(K_ASSET, asset)
                .putBoolean(K_SAVED, inDownloads).apply();
    }

    static int readyCode(Context c) {
        int code = prefs(c).getInt(K_CODE, 0);
        return haveFile(c, code) ? code : 0;
    }

    static boolean autoEnabled(Context c) {
        return prefs(c).getBoolean(K_AUTO, true);
    }

    static void setAutoEnabled(Context c, boolean v) {
        prefs(c).edit().putBoolean(K_AUTO, v).apply();
    }

    /** A copy of the APK in the phone's Downloads folder, where he can see it and install it later. */
    static boolean publishToDownloads(Context c, File apk, String name) {
        if (name == null || name.isEmpty()) name = "egypt-trains-update.apk";
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                try {
                    c.getContentResolver().delete(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                            MediaStore.MediaColumns.DISPLAY_NAME + "=?", new String[]{name});
                } catch (Exception ignored) {
                }
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                v.put(MediaStore.MediaColumns.MIME_TYPE, "application/vnd.android.package-archive");
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS);
                v.put(MediaStore.MediaColumns.IS_PENDING, 1);
                Uri u = c.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                if (u == null) return false;
                InputStream in = new FileInputStream(apk);
                OutputStream o = c.getContentResolver().openOutputStream(u);
                byte[] b = new byte[16384];
                int n;
                while ((n = in.read(b)) > 0) o.write(b, 0, n);
                o.close();
                in.close();
                ContentValues done = new ContentValues();
                done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                c.getContentResolver().update(u, done, null, null);
                return savedSize(c, u) == apk.length();
            }
            File d = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS);
            if (d == null) return false;
            if (!d.isDirectory() && !d.mkdirs()) return false;
            File out = new File(d, name);
            InputStream in = new FileInputStream(apk);
            OutputStream o = new FileOutputStream(out);
            byte[] b = new byte[16384];
            int n;
            while ((n = in.read(b)) > 0) o.write(b, 0, n);
            o.close();
            in.close();
            return out.isFile() && out.length() == apk.length();
        } catch (Exception e) {
            return false;
        }
    }

    static long savedSize(Context c, Uri u) {
        try (android.database.Cursor q = c.getContentResolver().query(u,
                new String[]{MediaStore.MediaColumns.SIZE}, null, null, null)) {
            if (q != null && q.moveToFirst()) return q.getLong(0);
        } catch (Exception ignored) {
        }
        return -1;
    }

    /** Value beside «تحقق من التحديثات»: the installed version, plus a ready-to-install note. */
    static String statusLine(Context c) {
        int rdy = readyCode(c);
        return curName(c) + (rdy > 0 ? " · " + t("التحديث نزّل وجاهز للتثبيت", "update downloaded, ready to install") : "");
    }

    /** Once a day, when the app opens, and only if he left the switch on. */
    static void autoCheck(Activity a) {
        if (!autoEnabled(a)) return;
        long last = prefs(a).getLong(K_TRY, 0);
        if (System.currentTimeMillis() - last < 24 * 3600000L) return;
        check(a, false);
    }

    static void check(final Activity act, final boolean manual) {
        final Context c = act.getApplicationContext();
        prefs(c).edit().putLong(K_TRY, System.currentTimeMillis()).apply();
        final AlertDialog wait = manual
                ? new AlertDialog.Builder(act).setMessage(t("بتحقق من التحديثات…", "Checking for updates…"))
                .setCancelable(true).show()
                : null;
        new Thread(() -> {
            Rel r = null;
            HttpURLConnection h = null;
            try {
                h = (HttpURLConnection) new URL(API).openConnection();
                h.setConnectTimeout(8000);
                h.setReadTimeout(8000);
                h.setRequestProperty("User-Agent", UA);
                h.setRequestProperty("Accept", "application/vnd.github+json");
                if (h.getResponseCode() == 200) {
                    BufferedReader br = new BufferedReader(new InputStreamReader(h.getInputStream(), "UTF-8"));
                    StringBuilder sb = new StringBuilder();
                    String l;
                    while ((l = br.readLine()) != null) sb.append(l);
                    br.close();
                    r = parse(sb.toString());
                }
            } catch (Exception ignored) {
            } finally {
                if (h != null) h.disconnect();
            }
            final Rel fr = r;
            act.runOnUiThread(() -> {
                if (wait != null) try {
                    wait.dismiss();
                } catch (Exception ignored) {
                }
                if (fr == null) {
                    if (manual) msg(act, t("تعذّر الوصول لجيتهوب. جرّب تاني بعد شوية.",
                            "Could not reach GitHub. Try again later."));
                    return;
                }
                if (fr.code <= curCode(c)) {
                    clearDownload(c); // the install took: the copy is no longer needed
                    if (manual) msg(act, t("أنت على أحدث إصدار.", "You are on the latest version."));
                    return;
                }
                offer(act, fr);
            });
        }).start();
    }

    static void offer(final Activity act, final Rel r) {
        final Context c = act.getApplicationContext();
        final boolean have = haveFile(c, r.code);
        boolean saved = prefs(c).getBoolean(K_SAVED, false);
        String head = have
                ? (saved
                ? t("عندك الإصدار " + curName(c) + " والملف " + r.asset + " نزّل خلاص وهو في مجلد التنزيلات. اضغط تثبيت.",
                "You have " + curName(c) + " and " + r.asset + " is already downloaded, in your Downloads folder. Tap install.")
                : t("عندك الإصدار " + curName(c) + " والملف نزّل خلاص على التليفون. اضغط تثبيت.",
                "You have " + curName(c) + " and the file is already downloaded on your phone. Tap install."))
                : t("عندك الإصدار " + curName(c) + " ومتاح " + r.tag + ".\n\nينزل من جيتهوب مرة واحدة، وتلاقي الملف في مجلد التنزيلات، وبعدها يطلب منك تثبيته.",
                "You have " + curName(c) + " and " + r.tag + " is available.\n\nIt downloads once from GitHub into your Downloads folder, then asks you to install it.");
        String body = r.notes.isEmpty() ? head
                : t("الجديد في " + r.tag + ":\n", "What's new in " + r.tag + ":\n") + r.notes + "\n\n" + head;
        new AlertDialog.Builder(act)
                .setTitle(t("تحديث متوفر: ", "Update available: ") + r.name)
                .setMessage(body)
                .setPositiveButton(have ? t("تثبيت", "Install") : t("تنزيل وتثبيت", "Download and install"),
                        (d, w) -> {
                            if (have) install(act);
                            else download(act, r);
                        })
                .setNegativeButton(t("لاحقًا", "Later"), null)
                .show();
    }

    static void download(final Activity act, final Rel r) {
        final Context c = act.getApplicationContext();
        if (haveFile(c, r.code)) {
            install(act);
            return;
        }
        final DownloadCard card = new DownloadCard(act, r);
        card.show();
        new Thread(() -> {
            HttpURLConnection h = null;
            boolean ok = false;
            try {
                h = (HttpURLConnection) new URL(r.url).openConnection();
                h.setConnectTimeout(10000);
                h.setReadTimeout(20000);
                h.setRequestProperty("User-Agent", UA);
                h.setInstanceFollowRedirects(true);
                int total = h.getContentLength();
                if (h.getResponseCode() == 200) {
                    File out = ApkProvider.file(c);
                    File tmp = new File(out.getPath() + ".part");
                    InputStream in = h.getInputStream();
                    FileOutputStream fo = new FileOutputStream(tmp);
                    byte[] buf = new byte[16384];
                    long got = 0;
                    int n, lastPct = -1;
                    while ((n = in.read(buf)) > 0) {
                        fo.write(buf, 0, n);
                        got += n;
                        if (total > 0) {
                            int pct = (int) (got * 100 / total);
                            if (pct > lastPct) {
                                lastPct = pct;
                                final int fp = pct;
                                act.runOnUiThread(() -> card.progress(fp));
                            }
                        }
                    }
                    fo.close();
                    in.close();
                    if (tmp.length() > 1000000 && tmp.renameTo(out)) {
                        ok = true;
                        boolean saved = false;
                        if (verified(c, out, r.code)) saved = publishToDownloads(c, out, r.asset);
                        remember(c, r.code, out, r.asset, saved);
                    } else {
                        tmp.delete();
                    }
                }
            } catch (Exception ignored) {
            } finally {
                if (h != null) h.disconnect();
            }
            final boolean fok = ok;
            act.runOnUiThread(() -> {
                if (!fok) {
                    card.failed();
                    return;
                }
                card.complete(() -> {
                    try { card.dialog.dismiss(); } catch (Exception ignored) { }
                    install(act);
                });
            });
        }).start();
    }

    /** Centered, dimmed download card with a live circular progress ring. */
    static final class DownloadCard {
        final Activity activity;
        final AlertDialog dialog;
        final ProgressRing ring;
        final TextView percent;
        final TextView status;
        final TextView doneButton;
        final int accent;
        final int ink;
        final int muted;

        DownloadCard(Activity a, Rel r) {
            activity = a;
            Ui.apply(a);
            accent = Ui.ACCENT;
            ink = Ui.NAVY;
            muted = Ui.MUTED;

            LinearLayout card = new LinearLayout(a);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            int pad = dp(a, 22);
            card.setPadding(pad, pad, pad, pad);
            card.setBackground(Ui.rounded(a, Ui.CARD, Ui.BORDER, 26));
            card.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);

            LinearLayout header = new LinearLayout(a);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            TextView icon = new TextView(a);
            icon.setText("↓");
            icon.setTextSize(30);
            icon.setGravity(Gravity.CENTER);
            icon.setTextColor(Color.WHITE);
            icon.setBackground(Ui.rounded(a, accent, 0, 100));
            header.addView(icon, new LinearLayout.LayoutParams(dp(a, 54), dp(a, 54)));

            LinearLayout titles = new LinearLayout(a);
            titles.setOrientation(LinearLayout.VERTICAL);
            titles.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
            TextView title = Ui.text(a, t("تحديث قطارات مصر", "Egypt Trains update"), 19, ink, true);
            title.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
            TextView version = Ui.text(a, r.tag, 14, muted, true);
            version.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, -2, 1f);
            titleLp.setMargins(dp(a, 12), 0, 0, 0);
            header.addView(titles, titleLp);
            titles.addView(title);
            titles.addView(version);
            card.addView(header, new LinearLayout.LayoutParams(-1, -2));

            FrameLayout ringFrame = new FrameLayout(a);
            ring = new ProgressRing(a, accent, Ui.BORDER);
            ringFrame.addView(ring, new FrameLayout.LayoutParams(-1, -1));
            percent = Ui.text(a, "0%", 34, ink, true);
            percent.setGravity(Gravity.CENTER);
            ringFrame.addView(percent, new FrameLayout.LayoutParams(-1, -1));
            LinearLayout.LayoutParams ringLp = new LinearLayout.LayoutParams(dp(a, 204), dp(a, 204));
            ringLp.setMargins(0, dp(a, 24), 0, dp(a, 20));
            card.addView(ringFrame, ringLp);

            status = Ui.text(a, t("بيتنزّل التحديث…", "Downloading update…"), 17, muted, true);
            status.setGravity(Gravity.CENTER);
            card.addView(status, new LinearLayout.LayoutParams(-1, -2));

            doneButton = Ui.text(a, t("حسنًا", "OK"), 15, Color.WHITE, true);
            doneButton.setGravity(Gravity.CENTER);
            doneButton.setBackground(Ui.rounded(a, accent, 0, 12));
            doneButton.setPadding(dp(a, 28), dp(a, 10), dp(a, 28), dp(a, 10));
            LinearLayout.LayoutParams buttonLp = new LinearLayout.LayoutParams(-2, -2);
            buttonLp.setMargins(0, dp(a, 16), 0, 0);
            card.addView(doneButton, buttonLp);
            doneButton.setVisibility(View.GONE);

            dialog = new AlertDialog.Builder(a, Ui.dialogTheme()).setView(card)
                    .setCancelable(false).create();
            doneButton.setOnClickListener(v -> { try { dialog.dismiss(); } catch (Exception ignored) { } });
        }

        void show() {
            dialog.show();
            Window w = dialog.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                WindowManager.LayoutParams lp = w.getAttributes();
                lp.dimAmount = 0.72f;
                w.setAttributes(lp);
                int screen = activity.getResources().getDisplayMetrics().widthPixels;
                w.setLayout(Math.min(screen - dp(activity, 32), dp(activity, 480)),
                        WindowManager.LayoutParams.WRAP_CONTENT);
            }
            Ui.fontify(dialog.getWindow().getDecorView());
        }

        void progress(int value) {
            int p = Math.max(0, Math.min(100, value));
            ring.setProgress(p);
            percent.setText(p + "%");
        }

        void complete(Runnable after) {
            progress(100);
            percent.setTextColor(accent);
            status.setText(t("خلص التحميل، جاهز للتثبيت", "Download complete, ready to install"));
            status.setTextColor(accent);
            new Handler(Looper.getMainLooper()).postDelayed(after, 900);
        }

        void failed() {
            status.setText(t("التنزيل ما كملش", "Download did not finish"));
            status.setTextColor(0xFFB43D3D);
            doneButton.setVisibility(View.VISIBLE);
        }
    }

    /** Draws only the track and progress arc; the percentage stays crisp as a TextView above it. */
    static final class ProgressRing extends View {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        final int color;
        final int track;
        int value;

        ProgressRing(Context c, int color, int track) {
            super(c);
            this.color = color;
            this.track = track;
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        }

        void setProgress(int p) {
            value = Math.max(0, Math.min(100, p));
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float stroke = dp(getContext(), 12);
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float radius = Math.min(getWidth(), getHeight()) / 2f - stroke - dp(getContext(), 3);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(track);
            canvas.drawCircle(cx, cy, radius, paint);
            if (value > 0) {
                paint.setColor(color);
                canvas.drawArc(cx - radius, cy - radius, cx + radius, cy + radius,
                        -90, value * 3.6f, false, paint);
            }
        }
    }

    static int dp(Context c, int n) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, n,
                c.getResources().getDisplayMetrics());
    }

    static void install(final Activity act) {
        final Context c = act.getApplicationContext();
        if (Build.VERSION.SDK_INT >= 26 && !c.getPackageManager().canRequestPackageInstalls()) {
            msg(act, t("محتاج تسمح لـقطارات مصر إنه يثبّت التحديثات: فعّل «السماح من هذا المصدر» في الإعدادات اللي هتفتح، وبعدها اضغط «تحقق من التحديثات» تاني. الملف نزّل خلاص ومش هينزل تاني.",
                    "Allow قطارات مصر to install updates: turn on \"Allow from this source\" in the settings that open, then check for updates again. The file is already downloaded and will not be fetched again."));
            try {
                act.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + c.getPackageName())));
            } catch (Exception ignored) {
            }
            return;
        }
        Intent i = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(ApkProvider.uri(), "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            act.startActivity(i);
        } catch (Exception e) {
            msg(act, t("مش لاقي مثبّت التطبيقات على الجهاز.", "No installer app found on this phone."));
        }
    }

    static void msg(Activity act, String s) {
        try {
            new AlertDialog.Builder(act).setMessage(s)
                    .setPositiveButton(t("حسنًا", "OK"), null).show();
        } catch (Exception ignored) {
        }
    }
}

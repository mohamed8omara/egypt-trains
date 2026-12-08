package com.instinct.egytrains;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.os.Handler;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The one place that refreshes the local database: stations when missing or changed upstream,
 * the timetable for a date, and the recent pairs. Shared by the first-run automatic refresh and
 * the Settings screen button so both behave and report the same way.
 */
public class Updater {

    public interface Callback {
        void progress(String text);
        void finished(String line);
    }

    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);

    public static boolean online(Context c) {
        try {
            ConnectivityManager cm = (ConnectivityManager) c.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            NetworkInfo ni = cm.getActiveNetworkInfo();
            return ni != null && ni.isConnected();
        } catch (Throwable t) {
            return true;
        }
    }

    public static String freshnessText(Store store) {
        String v = null;
        try {
            v = store.getMeta("last_refresh");
        } catch (Throwable ignored) {
        }
        if (v == null || v.isEmpty()) return "لسه ما اتعملش تحديث كامل من التطبيق.";
        long ts;
        try {
            ts = Long.parseLong(v);
        } catch (Exception e) {
            return "لسه ما اتعملش تحديث كامل من التطبيق.";
        }
        return "آخر تحديث: " + whenText(ts);
    }

    public static String whenText(long ts) {
        Calendar then = Calendar.getInstance();
        then.setTimeInMillis(ts);
        Calendar now = Calendar.getInstance();
        if (sameDay(now, then)) return "اليوم " + clockText(then);
        Calendar yesterday = (Calendar) now.clone();
        yesterday.add(Calendar.DAY_OF_YEAR, -1);
        if (sameDay(yesterday, then)) return "أمس " + clockText(then);
        return new SimpleDateFormat("d/M/yyyy", Locale.US).format(then.getTime()) + " · " + clockText(then);
    }

    private static boolean sameDay(Calendar a, Calendar b) {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR)
                && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    private static String clockText(Calendar c) {
        int h = c.get(Calendar.HOUR_OF_DAY);
        int m = c.get(Calendar.MINUTE);
        int h12 = h % 12;
        if (h12 == 0) h12 = 12;
        return h12 + ":" + (m < 10 ? "0" + m : String.valueOf(m)) + (h < 12 ? " ص" : " م");
    }

    /**
     * Runs the refresh on the calling background thread. Returns the line to show to the user.
     * Nothing is shown when silent, but the data-age marker still only moves on full success.
     */
    public static String refresh(Context ctx, Store store, String date, boolean silent, Callback cb) {
        boolean ok = true;
        int trains = 0;
        int pairs = 0;
        try {
            if (store.countStations() == 0) {
                step(silent, cb, "تجهيز المحطات…");
                importStations(ctx, store);
            } else {
                syncStations(ctx, store);
            }
            step(silent, cb, "تحديث جدول القطارات…");
            List<String[]> rows = Net.fetchTimetable(date);
            if (rows != null && !rows.isEmpty()) {
                store.clearTimetable();
                store.putTimetable(rows);
                store.setMeta("tt_date", date);
                store.setMeta("tt_attempt", date);
                trains = rows.size();
            } else {
                ok = false;
            }
            step(silent, cb, "تحديث المسارات المحفوظة…");
            for (String[] pr : store.recent(25)) {
                try {
                    List<Model.Train> live = Net.enrFetch(pr[0], pr[1], date, false);
                    if (live == null) {
                        ok = false;
                        continue;
                    }
                    String payload = Model.toPayload(live);
                    Store.Pair old = store.getPair(pr[0], pr[1]);
                    store.putPair(pr[0], pr[1], payload, "live");
                    if (old == null || !old.payload.equals(payload)) {
                        Net.fsPutPair(ctx, pr[0], pr[1], payload, date);
                    }
                    pairs++;
                } catch (Throwable ignored) {
                    ok = false;
                }
            }
            if (ok) store.setMeta("last_refresh", String.valueOf(System.currentTimeMillis()));
        } catch (Throwable t) {
            ok = false;
        }
        if (ok) {
            StringBuilder sb = new StringBuilder("تم تحديث قاعدة البيانات");
            if (trains > 0) sb.append(" · ").append(trains).append(" قطار");
            if (pairs > 0) sb.append(" · ").append(pairs).append(" مسار محفوظ");
            return sb.toString();
        }
        if (trains > 0 || pairs > 0) return "تم تحديث جزء من البيانات وتعذر الباقي. جرّب تاني لما الشبكة تبقى أحسن.";
        return "تعذر تحديث قاعدة البيانات. اتأكد من الاتصال وجرّب تاني.";
    }

    /** Runs the refresh in the background, guarding against a second run starting at the same time. */
    public static void start(final Context ctx, final Store store, final String date,
                             final ExecutorService exec, final Handler ui,
                             final boolean silent, final Callback cb) {
        if (!RUNNING.compareAndSet(false, true)) return;
        if (!silent && cb != null && !online(ctx)) {
            RUNNING.set(false);
            ui.post(() -> cb.finished("لا يوجد اتصال بالإنترنت. وصّل الشبكة وجرّب تاني."));
            return;
        }
        exec.submit(() -> {
            String line;
            try {
                line = refresh(ctx, store, date, silent, cb == null ? null : new Callback() {
                    @Override public void progress(String text) { ui.post(() -> cb.progress(text)); }
                    @Override public void finished(String text) { }
                });
            } catch (Throwable t) {
                line = "تعذر تحديث قاعدة البيانات. اتأكد من الاتصال وجرّب تاني.";
            } finally {
                RUNNING.set(false);
            }
            final String out = line;
            if (cb != null) ui.post(() -> cb.finished(out));
        });
    }

    private static void step(boolean silent, Callback cb, String text) {
        if (!silent && cb != null) cb.progress(text);
    }

    private static void importStations(Context ctx, Store store) {
        try {
            java.io.InputStream raw = ctx.getAssets().open("stations.jsonl.gz");
            java.io.BufferedReader r = new java.io.BufferedReader(
                    new java.io.InputStreamReader(new java.util.zip.GZIPInputStream(raw), "UTF-8"));
            java.util.List<Store.Station> batch = new java.util.ArrayList<>();
            String line;
            while ((line = r.readLine()) != null) {
                if (line.trim().isEmpty()) continue;
                org.json.JSONObject o = new org.json.JSONObject(line);
                batch.add(new Store.Station(o.optString("id"), o.optString("en"), o.optString("ar"),
                        o.optInt("st") == 1));
                if (batch.size() >= 500) {
                    store.putStations(batch);
                    batch.clear();
                }
            }
            if (!batch.isEmpty()) store.putStations(batch);
            r.close();
        } catch (Throwable ignored) {
        }
    }

    private static void syncStations(Context ctx, Store store) {
        try {
            String v = Net.fsMetaVersion(ctx);
            if (v == null || v.equals(store.getMeta("v"))) return;
            List<Store.Station> ss = Net.fsStations(ctx);
            if (!ss.isEmpty()) {
                store.putStations(ss);
                store.setMeta("v", v);
            }
        } catch (Throwable ignored) {
        }
    }
}

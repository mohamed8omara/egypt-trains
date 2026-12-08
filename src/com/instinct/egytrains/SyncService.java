package com.instinct.egytrains;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Background refresh. Runs on any connection, cellular included, once a day, and never shows
 * anything to the user. It fetches only what is stale: the station version when Firestore reports
 * a new one, the timetable at most once a day, and a capped number of recently searched pairs whose
 * cached copy is more than half a day old.
 */
public class SyncService extends JobService {

    private static final int JOB = 1001;
    private static final long DAY_MS = 24L * 60L * 60L * 1000L;
    private static final long PAIR_TTL_MS = 12L * 60L * 60L * 1000L;
    private static final int MAX_PAIRS = 8;

    public static void schedule(Context c) {
        try {
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) return;
            js.cancel(JOB);
            JobInfo ji = new JobInfo.Builder(JOB, new ComponentName(c, SyncService.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(DAY_MS)
                    .setPersisted(false)
                    .build();
            js.schedule(ji);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public boolean onStartJob(final JobParameters params) {
        new Thread(() -> {
            try {
                run();
            } catch (Throwable ignored) {
            } finally {
                jobFinished(params, false);
            }
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return false;
    }

    private boolean online() {
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(Context.CONNECTIVITY_SERVICE);
            if (cm == null) return true;
            NetworkInfo ni = cm.getActiveNetworkInfo();
            return ni != null && ni.isConnected();
        } catch (Throwable t) {
            return true;
        }
    }

    private void run() {
        if (!online()) return;
        Store s = new Store(this);
        try {
            if (s.countStations() == 0) return;
            String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
            syncStations(s);
            syncTimetable(s, today);
            syncPairs(s, today);
        } catch (Throwable ignored) {
        }
    }

    private void syncStations(Store s) {
        try {
            String v = Net.fsMetaVersion(this);
            if (v == null || v.equals(s.getMeta("v"))) return;
            List<Store.Station> ss = Net.fsStations(this);
            if (!ss.isEmpty()) {
                s.putStations(ss);
                s.setMeta("v", v);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * The timetable is the same all day and only changes when ENR publishes a new one, so it is
     * fetched at most once a day. A failed attempt is recorded too, so a flaky connection cannot
     * turn into repeated multi-megabyte downloads.
     */
    private void syncTimetable(Store s, String today) {
        try {
            if (today.equals(s.getMeta("tt_date"))) return;
            if (today.equals(s.getMeta("tt_attempt"))) return;
            s.setMeta("tt_attempt", today);
            List<String[]> rows = Net.fetchTimetable(today);
            if (rows != null && !rows.isEmpty()) {
                s.clearTimetable();
                s.putTimetable(rows);
                s.setMeta("tt_date", today);
            }
        } catch (Throwable ignored) {
        }
    }

    private void syncPairs(Store s, String today) {
        long now = System.currentTimeMillis();
        int done = 0;
        for (String[] pr : s.recent(25)) {
            if (done >= MAX_PAIRS) break;
            try {
                Store.Pair old = s.getPair(pr[0], pr[1]);
                if (old != null && now - old.fetched < PAIR_TTL_MS) continue;
                List<Model.Train> live = Net.enrFetch(pr[0], pr[1], today, false);
                if (live == null) continue;
                String payload = Model.toPayload(live);
                boolean changed = old == null || !old.payload.equals(payload);
                s.putPair(pr[0], pr[1], payload, "live");
                if (changed) Net.fsPutPair(this, pr[0], pr[1], payload, today);
                done++;
            } catch (Throwable ignored) {
            }
        }
    }
}

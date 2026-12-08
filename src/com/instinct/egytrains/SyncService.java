package com.instinct.egytrains;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** Refreshes the pairs the user has actually searched. Runs on unmetered networks only. */
public class SyncService extends JobService {

    private static final int JOB = 1001;

    public static void schedule(Context c, boolean on) {
        try {
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) return;
            js.cancel(JOB);
            if (!on) return;
            JobInfo ji = new JobInfo.Builder(JOB, new ComponentName(c, SyncService.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                    .setPeriodic(6L * 60L * 60L * 1000L)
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

    private void run() {
        Store s = new Store(this);
        if (s.countStations() == 0) return;

        String v = Net.fsMetaVersion(this);
        if (v != null && !v.equals(s.getMeta("v"))) {
            try {
                List<Store.Station> ss = Net.fsStations(this);
                if (!ss.isEmpty()) {
                    s.putStations(ss);
                    s.setMeta("v", v);
                }
            } catch (Throwable ignored) {
            }
        }

        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        if (!today.equals(s.getMeta("tt_date"))) {
            List<String[]> rows = Net.fetchTimetable(today);
            if (rows != null && !rows.isEmpty()) {
                s.clearTimetable();
                s.putTimetable(rows);
                s.setMeta("tt_date", today);
            }
        }
        for (String[] pr : s.recent(25)) {
            List<Model.Train> live = Net.enrFetch(pr[0], pr[1], today);
            if (live == null) continue;
            String payload = Model.toPayload(live);
            Store.Pair old = s.getPair(pr[0], pr[1]);
            if (old == null || !old.payload.equals(payload)) {
                s.putPair(pr[0], pr[1], payload, "live");
                Net.fsPutPair(this, pr[0], pr[1], payload, today);
            }
        }
    }
}

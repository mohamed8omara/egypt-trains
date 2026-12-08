package com.instinct.egytrains;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Journey search over the daily timetable. Pure Java with no Android dependencies so the
 * same code runs in the app and in the offline measurement harness.
 */
public class Router {

    public static final int MIN_CONNECT = 10;   // minutes needed to change trains
    public static final int MAX_WAIT = 360;     // longest acceptable wait between legs
    public static final int MAX_LEGS = 3;       // two transfers at most

    /** Overridable so the offline harness can measure sensitivity. */
    public int minConnect = MIN_CONNECT;
    public int maxWait = MAX_WAIT;

    public static class Leg {
        public String train = "";
        public String type = "";
        public String from = "";
        public String to = "";
        public int dep, arr;          // minutes from midnight, may exceed 1440
        public int fromStop, toStop;
        public int stops() { return toStop - fromStop + 1; }
    }

    public static class Journey {
        public List<Leg> legs = new ArrayList<>();
        public int totalMin;
        public int transfers() { return legs.size() - 1; }
    }

    private static class Train {
        String name, type;
        String[] stopId;
        int[] arr, dep;
    }

    private final List<Train> trains = new ArrayList<>();
    private final Map<String, Integer> stationIndex = new HashMap<>();
    private final List<String> stationIds = new ArrayList<>();
    // station -> flat arrays of (trainIdx, stopIdx) sorted by departure time
    private int[][] depTrain, depStop, depTime;

    public Router(List<String[]> rows) {
        for (String[] row : rows) {
            try {
                JSONArray pts = new JSONArray(row[2]);
                int n = pts.length();
                if (n < 2) continue;
                Train t = new Train();
                t.name = row[0];
                t.type = row[1] == null ? "" : row[1];
                t.stopId = new String[n];
                t.arr = new int[n];
                t.dep = new int[n];
                int offset = 0, prev = -1;
                for (int i = 0; i < n; i++) {
                    JSONArray p = pts.getJSONArray(i);
                    t.stopId[i] = p.optString(0, "");
                    int a = mins(p.optString(1, ""));
                    int d = mins(p.optString(2, ""));
                    if (a < 0) a = prev < 0 ? 0 : prev;
                    if (d < 0) d = a;
                    if (prev >= 0 && a + offset < prev - 720) offset += 1440;
                    t.arr[i] = a + offset;
                    t.dep[i] = d + offset;
                    prev = t.arr[i];
                }
                trains.add(t);
            } catch (Exception ignored) {
            }
        }
        buildIndex();
    }

    private static int mins(String hhmm) {
        if (hhmm == null || hhmm.length() < 5) return -1;
        try {
            return Integer.parseInt(hhmm.substring(0, 2)) * 60 + Integer.parseInt(hhmm.substring(3, 5));
        } catch (Exception e) {
            return -1;
        }
    }

    private int station(String id) {
        Integer i = stationIndex.get(id);
        if (i != null) return i;
        int n = stationIds.size();
        stationIds.add(id);
        stationIndex.put(id, n);
        return n;
    }

    private void buildIndex() {
        for (Train t : trains) for (String s : t.stopId) station(s);
        int n = stationIds.size();
        List<List<int[]>> tmp = new ArrayList<>(n);
        for (int i = 0; i < n; i++) tmp.add(new ArrayList<int[]>());
        for (int ti = 0; ti < trains.size(); ti++) {
            Train t = trains.get(ti);
            for (int si = 0; si < t.stopId.length; si++) {
                tmp.get(stationIndex.get(t.stopId[si])).add(new int[]{ti, si});
            }
        }
        depTrain = new int[n][];
        depStop = new int[n][];
        depTime = new int[n][];
        for (int i = 0; i < n; i++) {
            List<int[]> list = tmp.get(i);
            final int ci = i;
            list.sort((a, b) -> trains.get(a[0]).dep[a[1]] - trains.get(b[0]).dep[b[1]]);
            int[] tr = new int[list.size()], sp = new int[list.size()], tm = new int[list.size()];
            for (int k = 0; k < list.size(); k++) {
                tr[k] = list.get(k)[0];
                sp[k] = list.get(k)[1];
                tm[k] = trains.get(tr[k]).dep[sp[k]];
            }
            depTrain[ci] = tr;
            depStop[ci] = sp;
            depTime[ci] = tm;
        }
    }

    public int stationCount() { return stationIds.size(); }

    public String stationIdAt(int i) { return stationIds.get(i); }
    public int trainCount() { return trains.size(); }

    /**
     * Earliest arrival at every station reachable from origin, per number of legs.
     * result[legs][station] = arrival minute or -1.
     */
    public int[][] earliestArrivals(String origin, int maxLegs, int departAfter) {
        int n = stationIds.size();
        Integer oi = stationIndex.get(origin);
        int[][] best = new int[maxLegs + 1][n];
        for (int[] row : best) Arrays.fill(row, -1);
        if (oi == null) return best;
        best[0][oi] = departAfter;
        for (int legs = 0; legs < maxLegs; legs++) {
            for (int s = 0; s < n; s++) {
                int t = best[legs][s];
                if (t < 0) continue;
                int earliest = legs == 0 ? t : t + minConnect;
                int[] tr = depTrain[s], sp = depStop[s], tm = depTime[s];
                if (tr == null) continue;
                int lo = lowerBound(tm, earliest);
                for (int k = lo; k < tr.length; k++) {
                    int dep = tm[k];
                    if (legs > 0 && dep - t > maxWait) break;
                    Train trn = trains.get(tr[k]);
                    int from = sp[k];
                    for (int j = from + 1; j < trn.stopId.length; j++) {
                        int st = stationIndex.get(trn.stopId[j]);
                        int a = trn.arr[j];
                        if (best[legs + 1][st] < 0 || a < best[legs + 1][st]) best[legs + 1][st] = a;
                    }
                }
            }
        }
        return best;
    }

    private static int lowerBound(int[] a, int v) {
        int lo = 0, hi = a.length;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (a[mid] < v) lo = mid + 1;
            else hi = mid;
        }
        return lo;
    }

    /**
     * Best journeys from origin to destination, fewest legs first, then earliest arrival.
     * At most one journey per feasible leg count (direct, one transfer, two transfers).
     */
    public List<Journey> search(String from, String to, int maxLegs, int departAfter, int limit) {
        List<Journey> out = new ArrayList<>();
        Integer fi = stationIndex.get(from), ti = stationIndex.get(to);
        if (fi == null || ti == null || from.equals(to)) return out;
        int n = stationIds.size();
        int[][] prevStation = new int[maxLegs + 1][n];
        int[][] prevTrain = new int[maxLegs + 1][n];
        int[][] prevBoard = new int[maxLegs + 1][n];   // stop index where the leg boarded
        int[][] prevAlight = new int[maxLegs + 1][n];  // stop index where the leg got off
        for (int[] r : prevStation) Arrays.fill(r, -2);
        int[][] best = new int[maxLegs + 1][n];
        for (int[] r : best) Arrays.fill(r, -1);
        best[0][fi] = departAfter;
        prevStation[0][fi] = -1;

        for (int legs = 0; legs < maxLegs; legs++) {
            for (int s = 0; s < n; s++) {
                int t = best[legs][s];
                if (t < 0) continue;
                int earliest = legs == 0 ? t : t + minConnect;
                int[] tr = depTrain[s], sp = depStop[s], tm = depTime[s];
                if (tr == null) continue;
                int lo = lowerBound(tm, earliest);
                for (int k = lo; k < tr.length; k++) {
                    int dep = tm[k];
                    if (legs > 0 && dep - t > maxWait) break;
                    Train trn = trains.get(tr[k]);
                    int board = sp[k];
                    for (int j = board + 1; j < trn.stopId.length; j++) {
                        int st = stationIndex.get(trn.stopId[j]);
                        int a = trn.arr[j];
                        if (best[legs + 1][st] < 0 || a < best[legs + 1][st]) {
                            best[legs + 1][st] = a;
                            prevStation[legs + 1][st] = s;
                            prevTrain[legs + 1][st] = tr[k];
                            prevBoard[legs + 1][st] = board;
                            prevAlight[legs + 1][st] = j;
                        }
                    }
                }
            }
            if (best[legs + 1][ti] >= 0) {
                Journey j = build(ti, legs + 1, prevStation, prevTrain, prevBoard, prevAlight);
                if (j != null) {
                    j.totalMin = best[legs + 1][ti] - departAfter;
                    out.add(j);
                    if (out.size() >= limit) break;
                }
            }
        }
        return out;
    }

    private Journey build(int dest, int legs, int[][] prevStation, int[][] prevTrain,
                          int[][] prevBoard, int[][] prevAlight) {
        Journey j = new Journey();
        int cur = dest;
        for (int l = legs; l > 0; l--) {
            int trIdx = prevTrain[l][cur];
            int board = prevBoard[l][cur];
            int alight = prevAlight[l][cur];
            if (trIdx < 0 || board < 0 || alight < 0) return null;
            Train trn = trains.get(trIdx);
            Leg leg = new Leg();
            leg.train = trn.name;
            leg.type = trn.type;
            leg.from = trn.stopId[board];
            leg.to = trn.stopId[alight];
            leg.fromStop = board;
            leg.toStop = alight;
            leg.dep = trn.dep[board];
            leg.arr = trn.arr[alight];
            j.legs.add(0, leg);
            cur = prevStation[l][cur];
            if (cur < 0 && l > 1) return null;
        }
        return j;
    }
}

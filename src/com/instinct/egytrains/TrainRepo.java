package com.instinct.egytrains;

import org.json.JSONArray;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * In-memory view of the timetable we ship. Everything the tabs show is computed from here, so
 * every count in the UI is true for our own data rather than copied from anywhere else.
 */
public class TrainRepo {

    public static class TrainInfo {
        public String name = "";
        public String type = "";
        public String fromId = "";
        public String toId = "";
        public int dep;              // minutes from midnight, first stop departure
        public int arr;              // minutes from midnight, last stop arrival
        public int stops;            // number of stops on the route
        public String pts = "[]";    // raw points, for the stop list
        public List<String> stopIds = new ArrayList<>();
        public List<Integer> stopArr = new ArrayList<>();
        public List<Integer> stopDep = new ArrayList<>();
    }

    private static TrainRepo instance;
    private final List<TrainInfo> trains = new ArrayList<>();

    public static synchronized TrainRepo get(Store store) {
        if (instance == null || instance.trains.isEmpty()) instance = new TrainRepo(store);
        return instance;
    }

    public static synchronized void invalidate() {
        instance = null;
    }

    private TrainRepo(Store store) {
        List<String[]> rows;
        try {
            rows = store.timetable();
        } catch (Throwable t) {
            rows = new ArrayList<>();
        }
        for (String[] row : rows) {
            try {
                JSONArray pts = new JSONArray(row[2]);
                if (pts.length() < 2) continue;
                TrainInfo t = new TrainInfo();
                t.name = row[0] == null ? "" : row[0];
                t.type = row[1] == null ? "" : row[1];
                t.pts = row[2];
                int offset = 0;
                int prev = -1;
                for (int i = 0; i < pts.length(); i++) {
                    JSONArray p = pts.getJSONArray(i);
                    String id = p.optString(0, "");
                    int a = mins(p.optString(1, ""));
                    int d = mins(p.optString(2, ""));
                    if (a < 0) a = prev < 0 ? 0 : prev;
                    if (d < 0) d = a;
                    if (prev >= 0 && a + offset < prev - 720) offset += 1440;
                    int ai = a + offset;
                    int di = d + offset;
                    t.stopIds.add(id);
                    t.stopArr.add(ai);
                    t.stopDep.add(di);
                    prev = ai;
                }
                t.fromId = t.stopIds.get(0);
                t.toId = t.stopIds.get(t.stopIds.size() - 1);
                t.dep = t.stopDep.get(0);
                t.arr = t.stopArr.get(t.stopArr.size() - 1);
                t.stops = t.stopIds.size();
                trains.add(t);
            } catch (Throwable ignored) {
            }
        }
        Collections.sort(trains, new Comparator<TrainInfo>() {
            @Override public int compare(TrainInfo a, TrainInfo b) {
                return a.dep - b.dep;
            }
        });
    }

    private static int mins(String hhmm) {
        if (hhmm == null || hhmm.length() < 5) return -1;
        try {
            return Integer.parseInt(hhmm.substring(0, 2)) * 60 + Integer.parseInt(hhmm.substring(3, 5));
        } catch (Exception e) {
            return -1;
        }
    }

    public List<TrainInfo> all() { return trains; }

    public int count() { return trains.size(); }

    public TrainInfo byName(String name) {
        for (TrainInfo t : trains) if (t.name.equals(name)) return t;
        return null;
    }

    /** Trains that stop at this station and continue past it. */
    public List<TrainInfo> departing(String stationId) {
        List<TrainInfo> out = new ArrayList<>();
        if (stationId == null) return out;
        for (TrainInfo t : trains) {
            int i = t.stopIds.indexOf(stationId);
            if (i >= 0 && i < t.stopIds.size() - 1) out.add(t);
        }
        return out;
    }

    /** Trains that call at both stations, in that order. */
    public List<TrainInfo> between(String fromId, String toId) {
        List<TrainInfo> out = new ArrayList<>();
        if (fromId == null || toId == null) return out;
        for (TrainInfo t : trains) {
            int i = t.stopIds.indexOf(fromId);
            int j = t.stopIds.indexOf(toId);
            if (i >= 0 && j > i) out.add(t);
        }
        return out;
    }

    /** Arrival at the destination and departure from the origin for a train serving both. */
    public int depAt(TrainInfo t, String stationId) {
        int i = t.stopIds.indexOf(stationId);
        return i < 0 ? -1 : t.stopDep.get(i);
    }

    public int arrAt(TrainInfo t, String stationId) {
        int i = t.stopIds.indexOf(stationId);
        return i < 0 ? -1 : t.stopArr.get(i);
    }

    public Map<String, Integer> typeCounts(List<TrainInfo> list) {
        Map<String, Integer> m = new LinkedHashMap<>();
        for (TrainInfo t : list) {
            String k = key(t.type);
            Integer c = m.get(k);
            m.put(k, c == null ? 1 : c + 1);
        }
        return m;
    }

    public List<TrainInfo> filter(List<TrainInfo> list, String query, String typeKey) {
        List<TrainInfo> out = new ArrayList<>();
        String q = query == null ? "" : query.trim();
        for (TrainInfo t : list) {
            if (typeKey != null && !key(t.type).equals(typeKey)) continue;
            if (!q.isEmpty()) {
                String hay = t.name + " " + t.fromId + " " + t.toId;
                if (!hay.toLowerCase().contains(q.toLowerCase()) && !t.name.contains(q)) continue;
            }
            out.add(t);
        }
        return out;
    }

    /** Arabic label for the ENR service type we ship. Unknown types keep their own text. */
    public static String key(String type) {
        if (type == null) return "";
        String t = type.trim();
        if (t.equals("Improver") || t.equals("Improver Norm3")) return "محسن";
        if (t.equals("Special")) return "خاص";
        if (t.equals("Suburban")) return "ضواحي";
        if (t.equals("Speed")) return "سريع";
        if (t.equals("Renovated")) return "مجدد";
        if (t.equals("AC 3")) return "مكيف ثالثة";
        if (t.equals("AC3 Bahri")) return "مكيف ثالثة بحري";
        if (t.equals("Third Good Air")) return "ثالثة مكيفة";
        if (t.isEmpty()) return "غير محدد";
        return t;
    }

    public static String hm(int minute) {
        int day = minute / 1440;
        int m = minute % 1440;
        int h = m / 60;
        int mm = m % 60;
        int h12 = h % 12;
        if (h12 == 0) h12 = 12;
        String s = h12 + ":" + (mm < 10 ? "0" + mm : String.valueOf(mm)) + (h < 12 ? " ص" : " م");
        return day > 0 ? s + " (اليوم التالي)" : s;
    }
}

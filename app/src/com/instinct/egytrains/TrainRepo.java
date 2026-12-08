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
 * In-memory view of the timetable we ship, with the indexes the screens read from.
 *
 * Everything is built once when the table is loaded: a map from train number to train, a map from
 * station to the trains that call there (in departure order) and, per train, a map from station to
 * its position on the route. So opening the stations tab or a train detail is a lookup, not a scan
 * of all 798 routes.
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
        public String pts = "[]";    // raw points, kept for segment extraction
        public List<String> stopIds = new ArrayList<>();
        public List<Integer> stopArr = new ArrayList<>();
        public List<Integer> stopDep = new ArrayList<>();
        public List<Integer> stopKm = new ArrayList<>();
        public List<Boolean> hasArr = new ArrayList<>();
        public List<Boolean> hasDep = new ArrayList<>();
        private final Map<String, Integer> idx = new HashMap<>();
        /** Normalised number and every stop name, so the train search can match any station. */
        public String hay = "";
        /** The same string with spaces removed, so "بورسعيد" and "بور سعيد" both match. */
        public String hayFlat = "";

        /** Position of this station on the route, or -1 when the train does not call there. */
        public int pos(String stationId) {
            Integer i = idx.get(stationId);
            return i == null ? -1 : i;
        }
    }

    private static TrainRepo instance;

    private final List<TrainInfo> trains = new ArrayList<>();
    private final Map<String, TrainInfo> byName = new HashMap<>();
    private final Map<String, List<TrainInfo>> byStation = new HashMap<>();
    private final Map<String, List<TrainInfo>> departByStation = new HashMap<>();
    private final Map<String, String> labels = new HashMap<>();

    public static synchronized TrainRepo get(Store store) {
        if (instance == null || instance.trains.isEmpty()) {
            List<String[]> rows;
            Map<String, String> names;
            try {
                rows = store.timetable();
            } catch (Throwable t) {
                rows = new ArrayList<>();
            }
            try {
                names = store.allLabels();
            } catch (Throwable t) {
                names = new HashMap<>();
            }
            instance = new TrainRepo(rows, names);
        }
        return instance;
    }

    public static synchronized void invalidate() {
        instance = null;
    }

    public TrainRepo(List<String[]> rows, Map<String, String> labelMap) {
        if (labelMap != null) labels.putAll(labelMap);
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
                    String rawArr = p.optString(1, "");
                    String rawDep = p.optString(2, "");
                    int a = mins(rawArr);
                    int d = mins(rawDep);
                    if (a < 0) a = prev < 0 ? 0 : prev;
                    if (prev >= 0 && a + offset < prev - 720) offset += 1440;
                    int ai = a + offset;
                    // A departure of 00:05 after an arrival of 23:58 is the next day, not a time
                    // travel back. Keep the day on the departure instead of showing it earlier.
                    int di;
                    if (d < 0) {
                        di = ai;
                    } else {
                        di = d + offset;
                        if (di < ai) di += 1440;
                    }
                    t.stopIds.add(id);
                    t.stopArr.add(ai);
                    t.stopDep.add(di);
                    t.stopKm.add(km(p.optString(3, "")));
                    t.hasArr.add(!rawArr.isEmpty());
                    t.hasDep.add(!rawDep.isEmpty());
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
        index();
    }

    /** Builds the station and train indexes once, after the routes are parsed. */
    private void index() {
        for (TrainInfo t : trains) {
            if (!t.name.isEmpty() && !byName.containsKey(t.name)) byName.put(t.name, t);
            for (int i = 0; i < t.stopIds.size(); i++) {
                String id = t.stopIds.get(i);
                if (id.isEmpty() || t.idx.containsKey(id)) continue;
                t.idx.put(id, i);
                list(byStation, id).add(t);
                if (i < t.stopIds.size() - 1) list(departByStation, id).add(t);
            }
        }
        for (Map.Entry<String, List<TrainInfo>> e : byStation.entrySet()) sortAt(e.getValue(), e.getKey());
        for (Map.Entry<String, List<TrainInfo>> e : departByStation.entrySet()) sortAt(e.getValue(), e.getKey());
        // One searchable string per train: its number plus every station it calls at, so typing a
        // station name finds the trains that stop there, not only the ones that start or end there.
        Map<String, String> normLabels = new HashMap<>();
        for (TrainInfo t : trains) {
            StringBuilder sb = new StringBuilder(t.name).append(' ');
            for (String id : t.stopIds) {
                String n = normLabels.get(id);
                if (n == null) {
                    n = Store.normalizeStationQuery(label(id));
                    normLabels.put(id, n);
                }
                sb.append(n).append(' ');
            }
            // The pieces are already normalised (station labels) or digits (the train number),
            // so the joined string needs no second pass over the normaliser.
            t.hay = sb.toString().trim().replaceAll("\\s+", " ");
            t.hayFlat = t.hay.replace(" ", "");
        }
    }

    /** Orders one station's trains by the minute they leave that station. */
    private void sortAt(List<TrainInfo> list, final String stationId) {
        Collections.sort(list, new Comparator<TrainInfo>() {
            @Override public int compare(TrainInfo a, TrainInfo b) {
                int da = a.stopDep.get(a.pos(stationId));
                int db = b.stopDep.get(b.pos(stationId));
                if (da != db) return da - db;
                return a.name.compareTo(b.name);
            }
        });
    }

    private static List<TrainInfo> list(Map<String, List<TrainInfo>> map, String key) {
        List<TrainInfo> l = map.get(key);
        if (l == null) {
            l = new ArrayList<>();
            map.put(key, l);
        }
        return l;
    }

    private static int mins(String hhmm) {
        if (hhmm == null || hhmm.length() < 5) return -1;
        try {
            return Integer.parseInt(hhmm.substring(0, 2)) * 60 + Integer.parseInt(hhmm.substring(3, 5));
        } catch (Exception e) {
            return -1;
        }
    }

    private static int km(String raw) {
        if (raw == null || raw.isEmpty()) return -1;
        try {
            return (int) Math.round(Double.parseDouble(raw));
        } catch (Exception e) {
            return -1;
        }
    }

    public List<TrainInfo> all() { return trains; }

    public int count() { return trains.size(); }

    public TrainInfo byName(String name) {
        return name == null ? null : byName.get(name);
    }

    /** Arabic label for a station id, falling back to the id itself. */
    public String label(String id) {
        String n = labels.get(id);
        return n == null ? id : n;
    }

    /** Trains that call at this station and continue past it, in departure order. */
    public List<TrainInfo> departing(String stationId) {
        List<TrainInfo> l = stationId == null ? null : departByStation.get(stationId);
        return l == null ? new ArrayList<TrainInfo>() : new ArrayList<>(l);
    }

    /** How many trains call at this station at all, including the ones that end their run there. */
    public int callingCount(String stationId) {
        List<TrainInfo> l = stationId == null ? null : byStation.get(stationId);
        return l == null ? 0 : l.size();
    }

    /** Trains that call at both stations, in that order. Reads only the origin's index. */
    public List<TrainInfo> between(String fromId, String toId) {
        List<TrainInfo> out = new ArrayList<>();
        if (fromId == null || toId == null) return out;
        List<TrainInfo> l = byStation.get(fromId);
        if (l == null) return out;
        for (TrainInfo t : l) {
            int i = t.pos(fromId);
            int j = t.pos(toId);
            if (i >= 0 && j > i) out.add(t);
        }
        return out;
    }

    /** Departure minute at a station, or -1. */
    public int depAt(TrainInfo t, String stationId) {
        int i = t.pos(stationId);
        return i < 0 ? -1 : t.stopDep.get(i);
    }

    /** Arrival minute at a station, or -1. */
    public int arrAt(TrainInfo t, String stationId) {
        int i = t.pos(stationId);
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

    /** Text or class filter. A query matches the train number or any station it calls at. */
    public List<TrainInfo> filter(List<TrainInfo> list, String query, String typeKey) {
        List<TrainInfo> out = new ArrayList<>();
        String q = Store.normalizeStationQuery(query);
        String qFlat = q.replace(" ", "");
        for (TrainInfo t : list) {
            if (typeKey != null && !key(t.type).equals(typeKey)) continue;
            if (!q.isEmpty() && !t.hay.contains(q)
                    && (qFlat.isEmpty() || !t.hayFlat.contains(qFlat))) continue;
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
        if (t.equals("AC 3") || t.equals("Third Good Air")) return "ثالثة مكيف"; // same class under two ENR spellings
        if (t.equals("AC3 Bahri")) return "ثالثة مكيف بحري";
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

    /** Duration in Arabic, e.g. "٢ س ٣٠ د" written with Latin digits like the rest of the app. */
    public static String dur(int minutes) {
        if (minutes <= 0) return "";
        int h = minutes / 60;
        int m = minutes % 60;
        StringBuilder sb = new StringBuilder();
        if (h > 0) sb.append(h).append(" س");
        if (m > 0) {
            if (sb.length() > 0) sb.append(" ");
            sb.append(m).append(" د");
        }
        return sb.toString();
    }
}

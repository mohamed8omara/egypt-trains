package com.instinct.egytrains;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class Model {

    public static class Cls {
        public String id;
        public String name;   // english class name, e.g. "AC 3"
        public String ar;     // arabic class name
        public int price;     // piastres
        Cls(String id, String name, String ar, int price) {
            this.id = id; this.name = name; this.ar = ar; this.price = price;
        }
    }

    public static class Train {
        public String name = "";
        public String type = "";
        public String dep = "";
        public String arr = "";
        public boolean nextDay = false;
        public int durMin = 0;
        public int km = 0;
        public List<String> stops = new ArrayList<>();
        public List<Cls> classes = new ArrayList<>();

        public int minPrice() {
            int m = Integer.MAX_VALUE;
            for (Cls c : classes) if (c.price > 0 && c.price < m) m = c.price;
            return m == Integer.MAX_VALUE ? 0 : m;
        }
    }

    // ENR coach class id -> {english, arabic}
    private static final Map<String, String[]> CLASSES = new LinkedHashMap<>();
    static {
        CLASSES.put("1210000", new String[]{"AC 1", "أولى مكيفة"});
        CLASSES.put("1210001", new String[]{"AC 2", "ثانية مكيفة"});
        CLASSES.put("1210002", new String[]{"Norm 1", "أولى عادية"});
        CLASSES.put("1210003", new String[]{"Norm 2", "ثانية عادية"});
        CLASSES.put("1210004", new String[]{"Norm 3", "تحيا مصر"});
        CLASSES.put("1210005", new String[]{"Reno 2", "ثانية مميزة"});
        CLASSES.put("1210006", new String[]{"Reno 3", "ثالثة عادية محسنة"});
        CLASSES.put("1210007", new String[]{"Dev 3", "ثالثة مطورة"});
        CLASSES.put("1210008", new String[]{"Suburb", "ضواحي"});
        CLASSES.put("1210058", new String[]{"G.A.L", "ثالثة تهوية بحري"});
        CLASSES.put("1210059", new String[]{"GA 2", "ثالثة تهوية"});
        CLASSES.put("1210060", new String[]{"Improved", "محسنة"});
        CLASSES.put("1210061", new String[]{"AC 3", "ثالثة مكيفة"});
        CLASSES.put("1210062", new String[]{"Norm 3 Tahia", "تحيا مصر"});
        CLASSES.put("1095805278246807309", new String[]{"AC 2 m", "ثانية مكيفة م"});
        CLASSES.put("928779217255072741", new String[]{"AC 3 Bahri", "ثالثة مكيفة بحري"});
        CLASSES.put("1087711519230591973", new String[]{"PRIMUM", "PRI VIP"});
        CLASSES.put("1139231738008642234", new String[]{"TOP VIP", "TOP VIP"});
    }

    public static String clsEn(String id) {
        String[] v = CLASSES.get(id);
        return v == null ? ("class " + id) : v[0];
    }

    public static String clsAr(String idOrName) {
        for (Map.Entry<String, String[]> e : CLASSES.entrySet()) {
            if (e.getValue()[0].equalsIgnoreCase(idOrName)) return e.getValue()[1];
        }
        String[] v = CLASSES.get(idOrName);
        return v == null ? idOrName : v[1];
    }

    /** piastres -> "65.00" */
    public static String money(int piastres) {
        int pounds = piastres / 100;
        int rem = Math.abs(piastres % 100);
        return pounds + "." + (rem < 10 ? "0" + rem : String.valueOf(rem));
    }

    /** minutes -> "3س 50د" */
    public static String dur(int minutes) {
        int h = minutes / 60, m = minutes % 60;
        if (h == 0) return m + "د";
        return h + "س " + (m < 10 ? "0" + m : String.valueOf(m)) + "د";
    }

    /** Parses one trip from the ENR booking API. */
    public static Train fromApi(JSONObject trip) {
        Train t = new Train();
        JSONArray steps = trip.optJSONArray("steps");
        if (steps == null || steps.length() == 0) return null;
        JSONObject step = steps.optJSONObject(0);
        if (step == null) return null;
        JSONObject train = step.optJSONObject("train");
        if (train != null) {
            t.name = train.optString("name", "");
            JSONArray fields = train.optJSONArray("fields");
            if (fields != null) {
                for (int i = 0; i < fields.length(); i++) {
                    JSONObject f = fields.optJSONObject(i);
                    if (f != null && "enr_train_description".equals(f.optString("key"))) {
                        t.type = f.optString("name", "");
                    }
                }
            }
        }
        String ts = trip.optString("timeStart", step.optString("fromDate", ""));
        String tf = trip.optString("timeFinish", step.optString("finishDate", ""));
        t.dep = hhmm(ts);
        t.arr = hhmm(tf);
        t.nextDay = !day(ts).equals(day(tf));
        t.durMin = trip.optInt("duration", step.optInt("duration", 0));
        t.km = trip.optInt("distance", step.optInt("totalDistance", 0));
        JSONObject cm = trip.optJSONObject("classesCostMap");
        if (cm != null) {
            JSONArray keys = cm.names();
            if (keys != null) {
                List<Cls> tmp = new ArrayList<>();
                for (int i = 0; i < keys.length(); i++) {
                    String id = keys.optString(i);
                    int price = cm.optInt(id, 0);
                    tmp.add(new Cls(id, clsEn(id), clsAr(id), price));
                }
                // cheapest first
                for (int i = 0; i < tmp.size(); i++)
                    for (int j = i + 1; j < tmp.size(); j++)
                        if (tmp.get(j).price < tmp.get(i).price) { Cls x = tmp.get(i); tmp.set(i, tmp.get(j)); tmp.set(j, x); }
                t.classes = tmp;
            }
        }
        JSONArray route = step.optJSONArray("route");
        if (route != null) {
            for (int i = 0; i < route.length(); i++) {
                JSONObject p = route.optJSONObject(i);
                if (p != null) t.stops.add(p.optString("id"));
            }
        }
        return t;
    }

    private static String hhmm(String iso) {
        if (iso != null && iso.length() >= 16) return iso.substring(11, 16);
        return "";
    }

    private static String day(String iso) {
        if (iso != null && iso.length() >= 10) return iso.substring(0, 10);
        return "";
    }

    /** Parses the payload array stored in SQLite and in the Firestore tr field. */
    public static List<Train> parsePayload(String json) {
        List<Train> out = new ArrayList<>();
        if (json == null || json.length() == 0) return out;
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                Train t = new Train();
                t.name = o.optString("n", "");
                t.type = o.optString("ty", "");
                t.dep = o.optString("d", "");
                t.arr = o.optString("a", "");
                t.nextDay = o.optInt("o", 0) == 1;
                t.durMin = o.optInt("dur", 0);
                t.km = o.optInt("km", 0);
                JSONObject cl = o.optJSONObject("cl");
                if (cl != null) {
                    JSONArray keys = cl.names();
                    if (keys != null) {
                        List<Cls> tmp = new ArrayList<>();
                        for (int k = 0; k < keys.length(); k++) {
                            String nm = keys.optString(k);
                            tmp.add(new Cls(nm, nm, clsAr(nm), cl.optInt(nm, 0)));
                        }
                        for (int a = 0; a < tmp.size(); a++)
                            for (int b = a + 1; b < tmp.size(); b++)
                                if (tmp.get(b).price < tmp.get(a).price) { Cls x = tmp.get(a); tmp.set(a, tmp.get(b)); tmp.set(b, x); }
                        t.classes = tmp;
                    }
                }
                JSONArray st = o.optJSONArray("st");
                if (st != null) for (int k = 0; k < st.length(); k++) t.stops.add(st.optString(k));
                out.add(t);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    /** Minutes since midnight for "HH:MM", or -1. */
    public static int mins(String hhmm) {
        if (hhmm == null || hhmm.length() < 5) return -1;
        try {
            return Integer.parseInt(hhmm.substring(0, 2)) * 60 + Integer.parseInt(hhmm.substring(3, 5));
        } catch (Exception e) {
            return -1;
        }
    }

    public static String hhmmOf(int minutes) {
        int m = ((minutes % 1440) + 1440) % 1440;
        return (m / 60 < 10 ? "0" : "") + (m / 60) + ":" + (m % 60 < 10 ? "0" : "") + (m % 60);
    }

    /**
     * Builds a train for a segment of a timetable route. points entries are
     * [stationId, arrivalHHMM, departureHHMM, cumulativeKm].
     */
    public static Train segment(String name, String type, JSONArray points, int i, int k) {
        if (points == null || i < 0 || k <= i) return null;
        try {
            Train t = new Train();
            t.name = name;
            t.type = type == null ? "" : type;
            JSONArray a = points.getJSONArray(i);
            JSONArray b = points.getJSONArray(k);
            t.dep = a.optString(2, "");
            t.arr = b.optString(1, "");
            int dep = mins(t.dep), arr = mins(t.arr);
            if (dep < 0 || arr < 0) return null;
            int dur = arr - dep;
            while (dur < 0) dur += 1440;
            t.durMin = dur;
            t.nextDay = (dep + dur) >= 1440;
            try {
                t.km = (int) Math.round(b.optDouble(3, 0) - a.optDouble(3, 0));
            } catch (Exception e) {
                t.km = 0;
            }
            for (int x = i; x <= k; x++) {
                JSONArray p = points.optJSONArray(x);
                if (p != null) t.stops.add(p.optString(0, ""));
            }
            return t;
        } catch (Exception e) {
            return null;
        }
    }

    /** Serialises trains into the stored payload shape. */
    public static String toPayload(List<Train> trains) {
        JSONArray arr = new JSONArray();
        try {
            for (Train t : trains) {
                JSONObject o = new JSONObject();
                o.put("n", t.name);
                o.put("d", t.dep);
                o.put("a", t.arr);
                o.put("o", t.nextDay ? 1 : 0);
                o.put("dur", t.durMin);
                o.put("km", t.km);
                o.put("ty", t.type);
                JSONObject cl = new JSONObject();
                for (Cls c : t.classes) cl.put(c.name, c.price);
                o.put("cl", cl);
                JSONArray st = new JSONArray();
                for (String s : t.stops) st.put(s);
                o.put("st", st);
                arr.put(o);
            }
        } catch (Exception ignored) {
        }
        return arr.toString();
    }
}

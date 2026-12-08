package com.instinct.egytrains;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;

public class Net {

    static final String API_KEY = "AIzaSyDGVWNynQE5zTLqO9MzWN6cVf71drurZ_o";
    static final String PROJECT = "egypt-trains-4f89b";
    static final String FS = "https://firestore.googleapis.com/v1/projects/" + PROJECT + "/databases/(default)/documents";
    static final String ENR = "https://obs.enr.gov.eg/api/v1/tickets/search";

    // ---------- plumbing ----------

    static class Res {
        int code;
        String body;
    }

    static Res http(String method, String url, String body, String bearer, int timeoutMs) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(timeoutMs);
        c.setReadTimeout(timeoutMs);
        c.setRequestProperty("Accept", "application/json");
        c.setRequestProperty("User-Agent", "EgyptTrains/1.0 (Android)");
        if (bearer != null) c.setRequestProperty("Authorization", "Bearer " + bearer);
        if (body != null) {
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            c.setDoOutput(true);
            OutputStream os = c.getOutputStream();
            os.write(body.getBytes("UTF-8"));
            os.close();
        }
        Res r = new Res();
        r.code = c.getResponseCode();
        InputStream is = r.code >= 400 ? c.getErrorStream() : c.getInputStream();
        if (is != null) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) bo.write(buf, 0, n);
            is.close();
            r.body = new String(bo.toByteArray(), "UTF-8");
        } else {
            r.body = "";
        }
        c.disconnect();
        return r;
    }

    static String sha16(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] d = md.digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) sb.append(String.format("%02x", d[i]));
            return sb.toString();
        } catch (Exception e) {
            return "0";
        }
    }

    // ---------- anonymous auth ----------

    static synchronized String token(Context ctx) throws Exception {
        SharedPreferences p = ctx.getSharedPreferences("auth", Context.MODE_PRIVATE);
        String tok = p.getString("tok", null);
        long exp = p.getLong("exp", 0);
        if (tok != null && System.currentTimeMillis() < exp) return tok;
        Res r = http("POST", "https://identitytoolkit.googleapis.com/v1/accounts:signUp?key=" + API_KEY,
                "{\"returnSecureToken\":true}", null, 15000);
        if (r.code != 200) throw new Exception("auth " + r.code + " " + r.body);
        JSONObject j = new JSONObject(r.body);
        tok = j.getString("idToken");
        long ttl = j.optLong("expiresIn", 3600);
        p.edit().putString("tok", tok).putLong("exp", System.currentTimeMillis() + (ttl - 120) * 1000).apply();
        return tok;
    }

    // ---------- ENR live ----------

    /** Live timetable for one pair and date. Returns null when the call failed. */
    static List<Model.Train> enrFetch(String from, String to, String date) {
        return enrFetch(from, to, date, true);
    }

    /**
     * fullPlaces=false asks ENR to leave out the place and seat detail. The trips the app shows are
     * identical either way, but the response is roughly 4.5x smaller, so the background refresh
     * uses it and only an on-screen search asks for the full payload.
     */
    static List<Model.Train> enrFetch(String from, String to, String date, boolean fullPlaces) {
        try {
            String q = "from=" + enc(from) + "&to=" + enc(to)
                    + "&transfers=false&with_reservations=true&without_reservations=true"
                    // Keep place information enabled so ENR includes the route and intermediate stations.
                    + "&skip_places_information=" + (fullPlaces ? "false" : "true")
                    + "&departureDate=" + enc(date) + "&project=enr";
            Res r = http("GET", ENR + "?" + q, null, null, 20000);
            if (r.code != 200) return null;
            JSONArray arr = new JSONArray(r.body);
            List<Model.Train> out = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject t = arr.optJSONObject(i);
                if (t == null) continue;
                Model.Train tr = Model.fromApi(t);
                if (tr != null) out.add(tr);
            }
            return out;
        } catch (Exception e) {
            return null;
        }
    }

    static String enc(String s) {
        try { return URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; }
    }

    // ---------- Firestore ----------

    /** Reads pairs/<f>_<t>. Returns the payload array as JSON text, or null when absent. */
    static String fsGetPair(Context ctx, String f, String t) {
        try {
            Res r = http("GET", FS + "/pairs/" + f + "_" + t, null, token(ctx), 15000);
            if (r.code == 404) return null;
            if (r.code != 200) return null;
            JSONObject doc = new JSONObject(r.body);
            JSONObject fields = doc.optJSONObject("fields");
            if (fields == null) return null;
            return payloadFromDoc(fields);
        } catch (Exception e) {
            return null;
        }
    }

    static String payloadFromDoc(JSONObject fields) throws Exception {
        JSONObject trWrap = fields.optJSONObject("tr");
        JSONArray tr = trWrap == null ? null
                : trWrap.optJSONObject("arrayValue") == null ? null
                : trWrap.getJSONObject("arrayValue").optJSONArray("values");
        JSONArray out = new JSONArray();
        if (tr == null) return out.toString();
        for (int i = 0; i < tr.length(); i++) {
            JSONObject m = tr.optJSONObject(i) == null ? null : tr.getJSONObject(i).optJSONObject("mapValue");
            if (m == null) continue;
            JSONObject fl = m.optJSONObject("fields");
            if (fl == null) continue;
            JSONObject o = new JSONObject();
            o.put("n", sv(fl, "n"));
            o.put("d", sv(fl, "d"));
            o.put("a", sv(fl, "a"));
            o.put("o", (int) Double.parseDouble(iv(fl, "o", "0")));
            o.put("dur", (int) Double.parseDouble(iv(fl, "dur", "0")));
            o.put("km", (int) Double.parseDouble(iv(fl, "km", "0")));
            o.put("ty", sv(fl, "ty"));
            JSONObject cl = new JSONObject();
            JSONObject clm = fl.optJSONObject("cl");
            JSONObject cf = clm == null || clm.optJSONObject("mapValue") == null ? null
                    : clm.getJSONObject("mapValue").optJSONObject("fields");
            if (cf != null) {
                JSONArray names = cf.names();
                for (int k = 0; names != null && k < names.length(); k++) {
                    String key = names.optString(k);
                    cl.put(key, (int) Double.parseDouble(cf.getJSONObject(key).optString("integerValue", "0")));
                }
            }
            o.put("cl", cl);
            JSONArray st = new JSONArray();
            JSONObject stm = fl.optJSONObject("st");
            JSONArray vals = stm == null || stm.optJSONObject("arrayValue") == null ? null
                    : stm.getJSONObject("arrayValue").optJSONArray("values");
            if (vals != null) {
                for (int k = 0; k < vals.length(); k++) {
                    JSONObject v = vals.optJSONObject(k);
                    if (v != null) st.put(v.optString("stringValue", ""));
                }
            }
            o.put("st", st);
            out.put(o);
        }
        return out.toString();
    }

    static String sv(JSONObject fields, String k) {
        JSONObject f = fields.optJSONObject(k);
        return f == null ? "" : f.optString("stringValue", "");
    }

    static String iv(JSONObject fields, String k, String dflt) {
        JSONObject f = fields.optJSONObject(k);
        if (f == null) return dflt;
        String v = f.optString("integerValue", dflt);
        return v == null || v.isEmpty() ? dflt : v;
    }

    /** Writes the pair document. Silent on failure. */
    static boolean fsPutPair(Context ctx, String f, String t, String payload, String date) {
        try {
            JSONObject fields = new JSONObject();
            fields.put("f", str(f));
            fields.put("t", str(t));
            fields.put("h", str(sha16(payload)));
            fields.put("v", num(1));
            fields.put("src", str("app"));
            fields.put("dd", str(date));
            fields.put("tr", arr(payload));
            JSONObject update = new JSONObject();
            update.put("name", "projects/" + PROJECT + "/databases/(default)/documents/pairs/" + f + "_" + t);
            update.put("fields", fields);
            JSONObject transform = new JSONObject();
            transform.put("fieldPath", "u");
            transform.put("setToServerValue", "REQUEST_TIME");
            JSONObject w = new JSONObject();
            w.put("update", update);
            w.put("updateTransforms", new JSONArray().put(transform));
            JSONObject body = new JSONObject();
            body.put("writes", new JSONArray().put(w));
            Res r = http("POST", FS + ":commit", body.toString(), token(ctx), 20000);
            return r.code == 200;
        } catch (Exception e) {
            return false;
        }
    }

    static JSONObject str(String s) throws Exception {
        JSONObject o = new JSONObject();
        o.put("stringValue", s == null ? "" : s);
        return o;
    }

    static JSONObject num(int i) throws Exception {
        JSONObject o = new JSONObject();
        o.put("integerValue", String.valueOf(i));
        return o;
    }

    static JSONObject arr(String payload) throws Exception {
        JSONArray src = new JSONArray(payload);
        JSONArray vals = new JSONArray();
        for (int i = 0; i < src.length(); i++) {
            JSONObject t = src.getJSONObject(i);
            JSONObject fl = new JSONObject();
            fl.put("n", str(t.optString("n")));
            fl.put("d", str(t.optString("d")));
            fl.put("a", str(t.optString("a")));
            fl.put("o", num(t.optInt("o")));
            fl.put("dur", num(t.optInt("dur")));
            fl.put("km", num(t.optInt("km")));
            fl.put("ty", str(t.optString("ty")));
            JSONObject clm = new JSONObject();
            JSONObject cl = t.optJSONObject("cl");
            if (cl != null) {
                JSONArray names = cl.names();
                for (int k = 0; names != null && k < names.length(); k++) {
                    String key = names.optString(k);
                    clm.put(key, num(cl.optInt(key)));
                }
            }
            JSONObject clWrap = new JSONObject();
            clWrap.put("mapValue", new JSONObject().put("fields", clm));
            fl.put("cl", clWrap);
            JSONArray stv = new JSONArray();
            JSONArray st = t.optJSONArray("st");
            for (int k = 0; st != null && k < st.length(); k++) stv.put(str(st.optString(k)));
            JSONObject stWrap = new JSONObject();
            stWrap.put("arrayValue", new JSONObject().put("values", stv));
            fl.put("st", stWrap);
            JSONObject map = new JSONObject();
            map.put("mapValue", new JSONObject().put("fields", fl));
            vals.put(map);
        }
        JSONObject o = new JSONObject();
        o.put("arrayValue", new JSONObject().put("values", vals));
        return o;
    }

    /** Whole stations collection, paginated. */
    static List<Store.Station> fsStations(Context ctx) throws Exception {
        List<Store.Station> out = new ArrayList<>();
        String pageToken = null;
        String tok = token(ctx);
        for (int page = 0; page < 40; page++) {
            String url = FS + "/stations?pageSize=300&mask.fieldPaths=en&mask.fieldPaths=ar&mask.fieldPaths=st";
            if (pageToken != null) url += "&pageToken=" + enc(pageToken);
            Res r = http("GET", url, null, tok, 30000);
            if (r.code != 200) throw new Exception("stations " + r.code);
            JSONObject j = new JSONObject(r.body);
            JSONArray docs = j.optJSONArray("documents");
            for (int i = 0; docs != null && i < docs.length(); i++) {
                JSONObject d = docs.optJSONObject(i);
                if (d == null) continue;
                String name = d.optString("name", "");
                String id = name.contains("/") ? name.substring(name.lastIndexOf('/') + 1) : name;
                JSONObject fl = d.optJSONObject("fields");
                if (fl == null) continue;
                boolean st = fl.optJSONObject("st") != null && fl.getJSONObject("st").optBoolean("booleanValue", false);
                out.add(new Store.Station(id, sv(fl, "en"), sv(fl, "ar"), st));
            }
            pageToken = j.optString("nextPageToken", null);
            if (pageToken == null || pageToken.isEmpty()) break;
        }
        return out;
    }

    /** Whole-day timetable: one entry per train with its ordered stops and times. */
    static List<String[]> fetchTimetable(String date) {
        List<String[]> out = new ArrayList<>();
        try {
            String q = "from=" + enc(date) + "&to=" + enc(date) + "&project=enr";
            Res r = http("GET", "https://obs.enr.gov.eg/api/v1/trainWorkOrders/timeTable?" + q, null, null, 60000);
            if (r.code != 200) return null;
            JSONArray arr = new JSONArray(r.body);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject it = arr.optJSONObject(i);
                if (it == null) continue;
                String name = it.optString("name", "");
                if (name.isEmpty()) continue;
                String ty = "";
                try {
                    JSONObject params = new JSONObject(it.optString("params", "{}"));
                    ty = params.optString("en", "");
                } catch (Exception ignored) {
                }
                JSONArray pts = it.optJSONArray("points");
                if (pts == null || pts.length() < 2) continue;
                String start = it.optString("startDate", "");
                int base = 0;
                if (start.length() >= 16) {
                    try {
                        base = Integer.parseInt(start.substring(11, 13)) * 60 + Integer.parseInt(start.substring(14, 16));
                    } catch (Exception ignored) {
                    }
                }
                JSONArray outPts = new JSONArray();
                int t = 0;
                double d = 0;
                for (int k = 0; k < pts.length(); k++) {
                    JSONObject p = pts.optJSONObject(k);
                    if (p == null) continue;
                    t += p.optInt("t", 0);
                    d += p.optDouble("dist", 0);
                    JSONArray e = new JSONArray();
                    e.put(p.optString("id", ""));
                    e.put(Model.hhmmOf(base + t));
                    e.put(Model.hhmmOf(base + t + p.optInt("st", 0)));
                    e.put(Math.round(d / 100.0) / 10.0);
                    outPts.put(e);
                    t += p.optInt("st", 0);
                }
                if (outPts.length() < 2) continue;
                out.add(new String[]{name, ty, outPts.toString()});
            }
        } catch (Exception e) {
            return null;
        }
        return out;
    }

    /** meta/dataset version, or null. */
    static String fsMetaVersion(Context ctx) {
        try {
            Res r = http("GET", FS + "/meta/dataset", null, token(ctx), 15000);
            if (r.code != 200) return null;
            JSONObject fl = new JSONObject(r.body).optJSONObject("fields");
            if (fl == null) return null;
            return iv(fl, "v", "0");
        } catch (Exception e) {
            return null;
        }
    }
}

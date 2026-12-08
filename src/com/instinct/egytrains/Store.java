package com.instinct.egytrains;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Store extends SQLiteOpenHelper {

    public static class Station {
        public String id, en, ar;
        public boolean starter;
        public Station(String id, String en, String ar, boolean starter) {
            this.id = id; this.en = en; this.ar = ar; this.starter = starter;
        }
        public String label() {
            if (ar == null || ar.isEmpty()) return en;
            if (en == null || en.isEmpty()) return ar;
            return ar + " · " + en;
        }
    }

    public static class Pair {
        public String payload;
        public long fetched;
        public Pair(String payload, long fetched) { this.payload = payload; this.fetched = fetched; }
    }

    private static final int VERSION = 3;

    public Store(Context c) {
        super(c, "egytrains.db", null, VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        ensureSchema(db);
    }

    /**
     * Creates any table this build needs and that an older install may not have.
     * Never drops anything: upgrading from 0.1, 0.2 or 0.3 keeps stations, pairs and history.
     */
    @Override
    public void onUpgrade(SQLiteDatabase db, int o, int n) {
        ensureSchema(db);
    }

    @Override
    public void onOpen(SQLiteDatabase db) {
        super.onOpen(db);
        try {
            ensureSchema(db);
        } catch (Throwable ignored) {
        }
    }

    private void ensureSchema(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS stations(id TEXT PRIMARY KEY, en TEXT, ar TEXT, st INTEGER NOT NULL DEFAULT 0)");
        db.execSQL("CREATE TABLE IF NOT EXISTS pairs(f TEXT NOT NULL, t TEXT NOT NULL, payload TEXT NOT NULL, src TEXT, fetched INTEGER NOT NULL, PRIMARY KEY(f,t))");
        db.execSQL("CREATE TABLE IF NOT EXISTS recent(f TEXT NOT NULL, t TEXT NOT NULL, ts INTEGER NOT NULL, PRIMARY KEY(f,t))");
        db.execSQL("CREATE TABLE IF NOT EXISTS meta(k TEXT PRIMARY KEY, v TEXT)");
        db.execSQL("CREATE TABLE IF NOT EXISTS tt(name TEXT PRIMARY KEY, ty TEXT, pts TEXT NOT NULL)");
        db.execSQL("CREATE TABLE IF NOT EXISTS viewed(name TEXT PRIMARY KEY, ts INTEGER NOT NULL)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_st_ar ON stations(ar)");
    }

    public void putStations(List<Station> list) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (Station s : list) {
                ContentValues cv = new ContentValues();
                cv.put("id", s.id);
                cv.put("en", s.en);
                cv.put("ar", s.ar);
                cv.put("st", s.starter ? 1 : 0);
                db.insertWithOnConflict("stations", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public int countStations() {
        Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM stations", null);
        try { return c.moveToFirst() ? c.getInt(0) : 0; } finally { c.close(); }
    }

    public List<Station> allStations() {
        List<Station> out = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery("SELECT id,en,ar,st FROM stations ORDER BY st DESC, ar", null);
        try {
            while (c.moveToNext()) out.add(new Station(c.getString(0), c.getString(1), c.getString(2), c.getInt(3) == 1));
        } finally { c.close(); }
        return out;
    }

    /**
     * Search every imported station, including small stops. The old LIMIT 400 silently hid
     * the remaining stations (the bundled snapshot contains 904). Normalize Arabic spelling
     * so alef/hamza, yaa/alef maqsura, ta marbuta, tatweel and diacritics do not block matches.
     */
    public List<Station> stations(String query) {
        List<Station> out = new ArrayList<>();
        String q = normalizeStationQuery(query);
        String qFlat = q.replace(" ", "");
        Cursor c = getReadableDatabase().rawQuery(
                "SELECT id,en,ar,st FROM stations ORDER BY st DESC, ar", null);
        try {
            while (c.moveToNext()) {
                Station station = new Station(c.getString(0), c.getString(1), c.getString(2), c.getInt(3) == 1);
                String ar = normalizeStationQuery(station.ar);
                String en = normalizeStationQuery(station.en);
                // Spacing is not something a person types consistently: "بورسعيد" and "بور سعيد"
                // have to find the same station.
                if (q.isEmpty() || ar.contains(q) || en.contains(q) || station.id.contains(q)
                        || (!qFlat.isEmpty() && (ar.replace(" ", "").contains(qFlat)
                            || en.replace(" ", "").contains(qFlat)))) {
                    out.add(station);
                }
            }
        } finally { c.close(); }
        return out;
    }

    public static String normalizeStationQuery(String value) {
        if (value == null) return "";
        String s = Normalizer.normalize(value.trim().toLowerCase(java.util.Locale.ROOT), Normalizer.Form.NFD);
        s = s.replaceAll("[\\u064B-\\u065F\\u0670]", ""); // Arabic diacritics
        s = s.replace("ـ", ""); // tatweel
        s = s.replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ٱ', 'ا');
        s = s.replace('ى', 'ي').replace('ئ', 'ي').replace('ؤ', 'و').replace('ة', 'ه');
        s = s.replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
        return s.replaceAll("\\s+", " ");
    }

    public Station station(String id) {
        Cursor c = getReadableDatabase().rawQuery("SELECT id,en,ar,st FROM stations WHERE id=?", new String[]{id});
        try {
            if (c.moveToNext()) return new Station(c.getString(0), c.getString(1), c.getString(2), c.getInt(3) == 1);
        } finally { c.close(); }
        return null;
    }

    /** Every station label in one query, so the timetable index can name stops without hitting the database. */
    public Map<String, String> allLabels() {
        Map<String, String> m = new HashMap<>();
        Cursor c = getReadableDatabase().rawQuery("SELECT id,ar,en FROM stations", null);
        try {
            while (c.moveToNext()) {
                String ar = c.getString(1), en = c.getString(2);
                m.put(c.getString(0), (ar == null || ar.isEmpty()) ? en : ar);
            }
        } finally { c.close(); }
        return m;
    }

    public Map<String, String> stationLabels(List<String> ids) {
        Map<String, String> m = new HashMap<>();
        if (ids == null || ids.isEmpty()) return m;
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ids.size(); i++) { if (i > 0) sb.append(","); sb.append("?"); }
        String[] args = ids.toArray(new String[0]);
        Cursor c = getReadableDatabase().rawQuery("SELECT id,ar,en FROM stations WHERE id IN (" + sb + ")", args);
        try {
            while (c.moveToNext()) {
                String ar = c.getString(1), en = c.getString(2);
                m.put(c.getString(0), (ar == null || ar.isEmpty()) ? en : ar);
            }
        } finally { c.close(); }
        return m;
    }

    public Pair getPair(String f, String t) {
        Cursor c = getReadableDatabase().rawQuery("SELECT payload,fetched FROM pairs WHERE f=? AND t=?", new String[]{f, t});
        try {
            if (c.moveToNext()) return new Pair(c.getString(0), c.getLong(1));
        } finally { c.close(); }
        return null;
    }

    public void putTimetable(List<String[]> rows) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (String[] r : rows) {
                ContentValues cv = new ContentValues();
                cv.put("name", r[0]);
                cv.put("ty", r[1]);
                cv.put("pts", r[2]);
                db.insertWithOnConflict("tt", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void clearTimetable() {
        getWritableDatabase().delete("tt", null, null);
    }

    public int countPairs() {
        Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM pairs", null);
        try { return c.moveToFirst() ? c.getInt(0) : 0; } finally { c.close(); }
    }

    public int countTimetable() {
        Cursor c = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM tt", null);
        try { return c.moveToFirst() ? c.getInt(0) : 0; } finally { c.close(); }
    }

    /** All timetable routes as {name, type, pointsJson}. */
    public List<String[]> timetable() {
        List<String[]> out = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery("SELECT name,ty,pts FROM tt", null);
        try {
            while (c.moveToNext()) out.add(new String[]{c.getString(0), c.getString(1), c.getString(2)});
        } finally { c.close(); }
        return out;
    }

    public String timetablePoints(String name) {
        Cursor c = getReadableDatabase().rawQuery("SELECT pts FROM tt WHERE name=?", new String[]{name});
        try { if (c.moveToNext()) return c.getString(0); } finally { c.close(); }
        return null;
    }

    public void putPair(String f, String t, String payload, String src) {
        ContentValues cv = new ContentValues();
        cv.put("f", f);
        cv.put("t", t);
        cv.put("payload", payload);
        cv.put("src", src);
        cv.put("fetched", System.currentTimeMillis());
        getWritableDatabase().insertWithOnConflict("pairs", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void touchRecent(String f, String t) {
        ContentValues cv = new ContentValues();
        cv.put("f", f);
        cv.put("t", t);
        cv.put("ts", System.currentTimeMillis());
        getWritableDatabase().insertWithOnConflict("recent", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public List<String[]> recent(int limit) {
        List<String[]> out = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery("SELECT f,t FROM recent ORDER BY ts DESC LIMIT " + limit, null);
        try {
            while (c.moveToNext()) out.add(new String[]{c.getString(0), c.getString(1)});
        } finally { c.close(); }
        return out;
    }

    public void touchViewed(String name) {
        try {
            ContentValues cv = new ContentValues();
            cv.put("name", name);
            cv.put("ts", System.currentTimeMillis());
            getWritableDatabase().insertWithOnConflict("viewed", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
            getWritableDatabase().execSQL("DELETE FROM viewed WHERE name NOT IN (SELECT name FROM viewed ORDER BY ts DESC LIMIT 40)");
        } catch (Throwable ignored) {
        }
    }

    public List<String[]> viewed(int limit) {
        List<String[]> out = new ArrayList<>();
        Cursor c = getReadableDatabase().rawQuery("SELECT name,ts FROM viewed ORDER BY ts DESC LIMIT " + limit, null);
        try {
            while (c.moveToNext()) out.add(new String[]{c.getString(0), String.valueOf(c.getLong(1))});
        } finally { c.close(); }
        return out;
    }

    public void clearViewed() {
        try {
            getWritableDatabase().delete("viewed", null, null);
        } catch (Throwable ignored) {
        }
    }

    public String getMeta(String k) {
        Cursor c = getReadableDatabase().rawQuery("SELECT v FROM meta WHERE k=?", new String[]{k});
        try { if (c.moveToNext()) return c.getString(0); } finally { c.close(); }
        return null;
    }

    public void setMeta(String k, String v) {
        ContentValues cv = new ContentValues();
        cv.put("k", k);
        cv.put("v", v);
        getWritableDatabase().insertWithOnConflict("meta", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }
}

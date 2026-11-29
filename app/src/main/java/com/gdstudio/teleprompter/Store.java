package com.gdstudio.teleprompter;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Saves all scripts ("My Lines") and folders in SharedPreferences as JSON. */
public class Store {

    public static class Script {
        public String id, title, folder, text;
        public long time;
        public long deleted; // when it was moved to Trash
    }

    static final long TRASH_DAYS = 7;

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(MainActivity.PREFS, Context.MODE_PRIVATE);
    }

    public static List<Script> all(Context c) {
        List<Script> list = new ArrayList<>();
        SharedPreferences p = prefs(c);
        String raw = p.getString("scripts", null);
        if (raw == null) {
            // migrate the single script from version 1/2
            String old = p.getString("script", "");
            if (!old.trim().isEmpty()) {
                Script s = new Script();
                s.id = newId();
                s.title = "Script 1";
                s.folder = "";
                s.text = old;
                s.time = System.currentTimeMillis();
                list.add(s);
                saveAll(c, list);
            }
            return list;
        }
        return parse(raw);
    }

    private static List<Script> parse(String raw) {
        List<Script> list = new ArrayList<>();
        if (raw == null) return list;
        try {
            JSONArray a = new JSONArray(raw);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Script s = new Script();
                s.id = o.optString("id");
                s.title = o.optString("title");
                s.folder = o.optString("folder");
                s.text = o.optString("text");
                s.time = o.optLong("time");
                s.deleted = o.optLong("deleted");
                list.add(s);
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    private static String json(List<Script> list, boolean withDeleted) {
        JSONArray a = new JSONArray();
        try {
            for (Script s : list) {
                JSONObject o = new JSONObject();
                o.put("id", s.id);
                o.put("title", s.title);
                o.put("folder", s.folder);
                o.put("text", s.text);
                o.put("time", s.time);
                if (withDeleted) o.put("deleted", s.deleted);
                a.put(o);
            }
        } catch (Exception ignored) {
        }
        return a.toString();
    }

    public static void saveAll(Context c, List<Script> list) {
        prefs(c).edit().putString("scripts", json(list, false)).apply();
    }

    public static Script get(Context c, String id) {
        for (Script s : all(c)) if (s.id.equals(id)) return s;
        return null;
    }

    public static void put(Context c, Script s) {
        List<Script> l = all(c);
        boolean found = false;
        for (int i = 0; i < l.size(); i++) {
            if (l.get(i).id.equals(s.id)) {
                l.set(i, s);
                found = true;
            }
        }
        if (!found) l.add(0, s);
        saveAll(c, l);
    }

    /** Moves the script to Trash (kept for 7 days). */
    public static void delete(Context c, String id) {
        List<Script> l = all(c);
        List<Script> t = trash(c);
        for (int i = l.size() - 1; i >= 0; i--)
            if (l.get(i).id.equals(id)) {
                Script s = l.remove(i);
                s.deleted = System.currentTimeMillis();
                t.add(0, s);
            }
        saveAll(c, l);
        saveTrash(c, t);
    }

    // ---------- Trash ----------

    /** Scripts in Trash, newest first; anything older than 7 days is removed for good. */
    public static List<Script> trash(Context c) {
        List<Script> t = parse(prefs(c).getString("trash", null));
        long limit = System.currentTimeMillis() - TRASH_DAYS * 24L * 3600_000L;
        boolean purged = false;
        for (int i = t.size() - 1; i >= 0; i--)
            if (t.get(i).deleted < limit) { t.remove(i); purged = true; }
        if (purged) saveTrash(c, t);
        return t;
    }

    private static void saveTrash(Context c, List<Script> t) {
        prefs(c).edit().putString("trash", json(t, true)).apply();
    }

    public static void restore(Context c, String id) {
        List<Script> t = trash(c);
        for (int i = t.size() - 1; i >= 0; i--)
            if (t.get(i).id.equals(id)) {
                Script s = t.remove(i);
                s.deleted = 0;
                put(c, s);
            }
        saveTrash(c, t);
    }

    public static void deleteForever(Context c, String id) {
        List<Script> t = trash(c);
        for (int i = t.size() - 1; i >= 0; i--) if (t.get(i).id.equals(id)) t.remove(i);
        saveTrash(c, t);
    }

    public static void emptyTrash(Context c) {
        saveTrash(c, new ArrayList<>());
    }

    public static List<String> folders(Context c) {
        List<String> f = new ArrayList<>();
        for (String x : prefs(c).getString("folders", "").split("\n"))
            if (!x.trim().isEmpty() && !f.contains(x)) f.add(x);
        for (Script s : all(c))
            if (s.folder != null && !s.folder.isEmpty() && !f.contains(s.folder)) f.add(s.folder);
        return f;
    }

    public static void addFolder(Context c, String name) {
        List<String> f = folders(c);
        if (!f.contains(name)) f.add(name);
        prefs(c).edit().putString("folders", TextUtils.join("\n", f)).apply();
    }

    public static String newId() {
        return Long.toString(System.currentTimeMillis(), 36)
                + Integer.toString((int) (Math.random() * 1000), 36);
    }
}

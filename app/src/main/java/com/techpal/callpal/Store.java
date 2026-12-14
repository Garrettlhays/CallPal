package com.techpal.callpal;

import android.content.Context;
import android.content.SharedPreferences;

import com.techpal.callpal.core.Entry;
import com.techpal.callpal.core.Numbers;
import com.techpal.callpal.core.Rules;
import com.techpal.callpal.core.Screen;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The rules and the call log, kept on the phone only. The screening service and the window
 * share one copy, so a call that is caught shows up straight away.
 */
final class Store {
    private static final int KEEP = 1000;
    private static final long KEEP_FOR = 60 * Screen.DAY;
    private static Store one;

    private final SharedPreferences prefs;
    private final File logFile;
    private Rules rules;
    private List<Entry> log;
    private Runnable changed;

    static synchronized Store get(Context c) {
        if (one == null) one = new Store(c.getApplicationContext());
        return one;
    }

    private Store(Context c) {
        prefs = c.getSharedPreferences("callpal", Context.MODE_PRIVATE);
        logFile = new File(c.getFilesDir(), "calls.json");
    }

    synchronized void onChange(Runnable r) { changed = r; }

    // ---------- rules ----------

    synchronized Rules rules() {
        if (rules == null) rules = readRules(prefs.getString("rules", "{}"));
        return rules;
    }

    synchronized JSONObject rulesJson() throws JSONException {
        Rules r = rules();
        JSONObject o = new JSONObject()
                .put("on", r.on).put("hangUp", r.hangUp).put("failed", r.failed).put("hidden", r.hidden)
                .put("neighbor", r.neighbor).put("waves", r.waves).put("abroad", r.abroad).put("unknown", r.unknown)
                .put("myNumber", r.myNumber);
        JSONArray b = new JSONArray(), a = new JSONArray();
        for (String p : r.blocked) b.put(new JSONObject().put("p", p).put("show", Numbers.show(p)));
        for (String p : r.allowed) a.put(new JSONObject().put("p", p).put("show", Numbers.show(p)));
        return o.put("blocked", b).put("allowed", a);
    }

    /** Switches and your own number. The two lists change only through add and remove. */
    synchronized void setRules(JSONObject o) {
        Rules r = rules();
        r.on = o.optBoolean("on", r.on);
        r.hangUp = o.optBoolean("hangUp", r.hangUp);
        r.failed = o.optBoolean("failed", r.failed);
        r.hidden = o.optBoolean("hidden", r.hidden);
        r.neighbor = o.optBoolean("neighbor", r.neighbor);
        r.waves = o.optBoolean("waves", r.waves);
        r.abroad = o.optBoolean("abroad", r.abroad);
        r.unknown = o.optBoolean("unknown", r.unknown);
        if (o.has("myNumber")) r.myNumber = Numbers.normalize(o.optString("myNumber"));
        saveRules();
    }

    /** Adds a number or pattern to "blocked" or "allowed". Returns what was stored, in the stored shape. */
    synchronized String add(String list, String text) {
        String p = Numbers.pattern(text);
        if (p.isEmpty()) throw new IllegalArgumentException("Type a number, or the start of one followed by *");
        Rules r = rules();
        List<String> to = "allowed".equals(list) ? r.allowed : r.blocked, other = to == r.allowed ? r.blocked : r.allowed;
        other.remove(p);
        if (!to.contains(p)) to.add(0, p);
        saveRules();
        return p;
    }

    synchronized void remove(String list, String p) {
        Rules r = rules();
        ("allowed".equals(list) ? r.allowed : r.blocked).remove(p);
        saveRules();
    }

    private void saveRules() {
        try {
            prefs.edit().putString("rules", rulesJson().toString()).apply();
        } catch (JSONException ignored) { }
    }

    private static Rules readRules(String s) {
        Rules r = new Rules();
        try {
            JSONObject o = new JSONObject(s);
            r.on = o.optBoolean("on", r.on);
            r.hangUp = o.optBoolean("hangUp", r.hangUp);
            r.failed = o.optBoolean("failed", r.failed);
            r.hidden = o.optBoolean("hidden", r.hidden);
            r.neighbor = o.optBoolean("neighbor", r.neighbor);
            r.waves = o.optBoolean("waves", r.waves);
            r.abroad = o.optBoolean("abroad", r.abroad);
            r.unknown = o.optBoolean("unknown", r.unknown);
            r.myNumber = o.optString("myNumber", "");
            JSONArray b = o.optJSONArray("blocked"), a = o.optJSONArray("allowed");
            if (b != null) for (int i = 0; i < b.length(); i++) r.blocked.add(b.getJSONObject(i).getString("p"));
            if (a != null) for (int i = 0; i < a.length(); i++) r.allowed.add(a.getJSONObject(i).getString("p"));
        } catch (JSONException ignored) { }
        return r;
    }

    // ---------- log ----------

    synchronized List<Entry> log() {
        if (log == null) log = readLog();
        return log;
    }

    void add(Entry e) {
        Runnable tell;
        synchronized (this) {
            List<Entry> l = log();
            l.add(0, e);
            long cut = e.at - KEEP_FOR;
            while (!l.isEmpty() && (l.size() > KEEP || l.get(l.size() - 1).at < cut)) l.remove(l.size() - 1);
            saveLog();
            tell = changed;
        }
        if (tell != null) tell.run();
    }

    synchronized void clearLog() {
        log().clear();
        saveLog();
    }

    synchronized void forget(String number) {
        log().removeIf(e -> e.number.equals(number));
        saveLog();
    }

    private List<Entry> readLog() {
        List<Entry> l = new ArrayList<>();
        try {
            if (!logFile.exists()) return l;
            JSONArray a = new JSONArray(new String(Files.readAllBytes(logFile.toPath()), StandardCharsets.UTF_8));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                l.add(new Entry(o.getLong("at"), o.optString("n"), Screen.Action.valueOf(o.getString("a")), o.optString("r")));
            }
        } catch (Exception ignored) {
            // A damaged log is started over rather than stopping calls from being screened.
        }
        Collections.sort(l, (x, y) -> Long.compare(y.at, x.at));
        return l;
    }

    private void saveLog() {
        try {
            JSONArray a = new JSONArray();
            for (Entry e : log)
                a.put(new JSONObject().put("at", e.at).put("n", e.number).put("a", e.action.name()).put("r", e.reason));
            File tmp = new File(logFile.getPath() + ".tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(a.toString().getBytes(StandardCharsets.UTF_8));
            }
            if (!tmp.renameTo(logFile)) Files.move(tmp.toPath(), logFile.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception ignored) { }
    }
}

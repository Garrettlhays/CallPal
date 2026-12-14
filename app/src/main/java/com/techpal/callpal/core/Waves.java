package com.techpal.callpal.core;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds new spam waves in the log: one prefix (area code and next three digits) calling from
 * several different numbers. These are shown with a button that blocks the whole prefix.
 */
public final class Waves {
    private Waves() { }

    public static final class Wave {
        public final String prefix;
        public final Set<String> numbers = new HashSet<>();
        public int calls, caught;
        public long last;

        Wave(String prefix) { this.prefix = prefix; }
    }

    /** Prefixes with at least Screen.WAVE different numbers since the given time, busiest first. */
    public static List<Wave> find(List<Entry> log, Rules r, long since) {
        Map<String, Wave> by = new LinkedHashMap<>();
        for (Entry e : log) {
            String p = Numbers.prefix(e.number);
            if (p == null || e.at < since || "allowed".equals(e.reason)) continue;
            Wave w = by.get(p);
            if (w == null) by.put(p, w = new Wave(p));
            w.numbers.add(e.number);
            w.calls++;
            if (e.action != Screen.Action.ALLOW) w.caught++;
            w.last = Math.max(w.last, e.at);
        }
        List<Wave> out = new ArrayList<>();
        for (Wave w : by.values()) {
            if (w.numbers.size() < Screen.WAVE || done(r, w.prefix)) continue;
            out.add(w);
        }
        out.sort((a, b) -> a.numbers.size() != b.numbers.size() ? b.numbers.size() - a.numbers.size() : Long.compare(b.last, a.last));
        return out;
    }

    /** Already blocked or allowed as a whole, so there is nothing to suggest. */
    private static boolean done(Rules r, String prefix) {
        for (String p : r.blocked) if (Numbers.covers(p, prefix)) return true;
        for (String p : r.allowed) if (Numbers.covers(p, prefix)) return true;
        return false;
    }
}

package com.techpal.callpal.core;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Decides what happens to one incoming call. Android only asks about calls from numbers that are
 * not in your contacts, so contacts always ring.
 */
public final class Screen {
    private Screen() { }

    public enum Action { ALLOW, SILENCE, BLOCK }

    /** Android's caller ID check results (android.telecom.Connection.VERIFICATION_STATUS_*). */
    public static final int NOT_VERIFIED = 0, PASSED = 1, FAILED = 2;

    public static final long DAY = 86_400_000L;
    /** How many different numbers from one prefix in a day make a wave. */
    public static final int WAVE = 3;

    public static final class Decision {
        public final Action action;
        /** allowed, ok, off, hidden, list, failed, neighbor, wave, abroad, unknown */
        public final String reason;

        Decision(Action action, String reason) {
            this.action = action;
            this.reason = reason;
        }
    }

    /**
     * @param number      the caller's number as Numbers.normalize gives it, "" when hidden
     * @param hidden      the caller ID is private, unknown or a payphone
     * @param verification NOT_VERIFIED, PASSED or FAILED
     * @param log         recent screened calls, any order
     */
    public static Decision decide(Rules r, String number, boolean hidden, int verification, List<Entry> log, long now) {
        if (!r.on) return new Decision(Action.ALLOW, "off");
        hidden = hidden || number == null || number.isEmpty();
        if (!hidden && r.allowedBy(number) != null) return new Decision(Action.ALLOW, "allowed");
        Action caught = r.hangUp ? Action.BLOCK : Action.SILENCE;
        if (hidden) return r.hidden ? new Decision(caught, "hidden")
                : r.unknown ? new Decision(Action.SILENCE, "unknown") : new Decision(Action.ALLOW, "ok");
        if (r.blockedBy(number) != null) return new Decision(caught, "list");
        if (r.failed && verification == FAILED) return new Decision(caught, "failed");
        String mine = Numbers.normalize(r.myNumber), pre = Numbers.prefix(number);
        if (r.neighbor && pre != null && Numbers.local(mine) && !mine.equals(number) && pre.equals(Numbers.prefix(mine)))
            return new Decision(caught, "neighbor");
        if (r.waves && pre != null && others(log, pre, number, now - DAY) >= WAVE - 1) return new Decision(caught, "wave");
        if (r.abroad && number.charAt(0) == '+') return new Decision(caught, "abroad");
        if (r.unknown) return new Decision(Action.SILENCE, "unknown");
        return new Decision(Action.ALLOW, "ok");
    }

    /** Different numbers, other than this one, that called from the prefix since the given time. */
    static int others(List<Entry> log, String prefix, String number, long since) {
        Set<String> seen = new HashSet<>();
        for (Entry e : log)
            if (e.at >= since && !e.number.equals(number) && !"allowed".equals(e.reason)
                    && prefix.equals(Numbers.prefix(e.number))) seen.add(e.number);
        return seen.size();
    }
}

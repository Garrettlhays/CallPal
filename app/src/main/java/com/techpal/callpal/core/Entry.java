package com.techpal.callpal.core;

/** One screened call in the log. */
public final class Entry {
    public final long at;
    /** As Numbers.normalize gives it; "" for a hidden number. */
    public final String number;
    public final Screen.Action action;
    public final String reason;

    public Entry(long at, String number, Screen.Action action, String reason) {
        this.at = at;
        this.number = number == null ? "" : number;
        this.action = action;
        this.reason = reason;
    }
}

package com.techpal.callpal.core;

import java.util.ArrayList;
import java.util.List;

/** The person's settings. Defaults are the safe ones: only calls that are almost surely spam are stopped. */
public final class Rules {
    public boolean on = true;
    /** Caught calls are hung up on. When false they ring silently and go to voicemail. */
    public boolean hangUp = true;
    /** The carrier says the caller ID was faked (STIR/SHAKEN check failed). */
    public boolean failed = true;
    /** Private or unknown caller ID. */
    public boolean hidden = false;
    /** Same area code and next three digits as your own number. */
    public boolean neighbor = false;
    /** Three or more different numbers from one prefix within a day. */
    public boolean waves = false;
    /** Numbers from outside the US and Canada. */
    public boolean abroad = false;
    /** Everyone not in your contacts rings silently and can leave a voicemail. */
    public boolean unknown = false;
    /** Your own number, 10 digits, used for neighbor spoofing. */
    public String myNumber = "";
    /** Patterns you block, stored as Numbers.pattern gives them. */
    public final List<String> blocked = new ArrayList<>();
    /** Numbers and patterns that always ring. */
    public final List<String> allowed = new ArrayList<>();

    public String blockedBy(String number) {
        for (String p : blocked) if (Numbers.matches(p, number)) return p;
        return null;
    }

    public String allowedBy(String number) {
        for (String p : allowed) if (Numbers.matches(p, number)) return p;
        return null;
    }
}

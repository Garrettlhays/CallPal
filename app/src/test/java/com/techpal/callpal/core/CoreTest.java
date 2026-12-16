package com.techpal.callpal.core;

import java.util.ArrayList;
import java.util.List;

/** Plain checks for the number and screening logic. Run with ./check.sh. */
public final class CoreTest {
    private static int failures;

    private static void same(Object want, Object got, String what) {
        if (want == null ? got != null : !want.equals(got)) {
            failures++;
            System.out.println("FAIL " + what + ": wanted " + want + ", got " + got);
        }
    }

    public static void main(String[] a) {
        // numbers
        same("3135550123", Numbers.normalize("+1 (313) 555-0123"), "normalize +1");
        same("3135550123", Numbers.normalize("13135550123"), "normalize leading 1");
        same("3135550123", Numbers.normalize("313.555.0123"), "normalize dots");
        same("+447700900123", Numbers.normalize("+44 7700 900123"), "normalize abroad");
        same("+447700900123", Numbers.normalize("011 44 7700 900123"), "normalize 011");
        same("", Numbers.normalize(null), "normalize null");
        same("+447700900123", Numbers.normalize("447700900123"), "abroad without a plus");
        same("3135550123", Numbers.normalize("1-313-555-0123"), "US number with 1 in front stays a US number");
        same("12345", Numbers.normalize("12345"), "short codes are left alone");
        same("313555", Numbers.prefix("3135550123"), "prefix");
        same(null, Numbers.prefix("+447700900123"), "prefix abroad");

        // patterns
        same("313555*", Numbers.pattern("313-555-*"), "pattern star");
        same("313555*", Numbers.pattern("313555"), "pattern short means starts with");
        same("8005550199", Numbers.pattern("1 (800) 555-0199"), "pattern full number");
        same("313555*", Numbers.pattern("+1 313 555*"), "pattern +1");
        same("+44*", Numbers.pattern("+44*"), "pattern abroad");
        same("", Numbers.pattern("***"), "pattern empty");
        same(true, Numbers.matches("313555*", "3135550123"), "match prefix");
        same(false, Numbers.matches("313555*", "3135560123"), "no match prefix");
        same(true, Numbers.matches("8005550199", "8005550199"), "match exact");
        same(true, Numbers.covers("313*", "313555"), "covers area code");
        same(false, Numbers.covers("3135550*", "313555"), "longer stem does not cover");
        same("313-555-0123", Numbers.show("3135550123"), "show number");
        same("313-555-*", Numbers.show("313555*"), "show prefix");
        same("313-*", Numbers.show("313*"), "show area code");

        long now = 1_800_000_000_000L;
        List<Entry> log = new ArrayList<>();
        Rules r = new Rules();

        // defaults: only faked caller ID is caught
        same("ok", Screen.decide(r, "3135550123", false, Screen.NOT_VERIFIED, log, now).reason, "default lets through");
        same("failed", Screen.decide(r, "3135550123", false, Screen.FAILED, log, now).reason, "failed check");
        same(Screen.Action.BLOCK, Screen.decide(r, "3135550123", false, Screen.FAILED, log, now).action, "hang up by default");
        same("ok", Screen.decide(r, "", true, Screen.NOT_VERIFIED, log, now).reason, "hidden allowed by default");

        // silence instead of hanging up
        r.hangUp = false;
        same(Screen.Action.SILENCE, Screen.decide(r, "3135550123", false, Screen.FAILED, log, now).action, "silence");
        r.hangUp = true;

        // the person's own list, and the allow list winning over everything
        r.blocked.add(Numbers.pattern("313-555-*"));
        same("list", Screen.decide(r, "3135550199", false, Screen.PASSED, log, now).reason, "blocked pattern");
        r.allowed.add(Numbers.pattern("313-555-0199"));
        same("allowed", Screen.decide(r, "3135550199", false, Screen.FAILED, log, now).reason, "allow list wins");
        r.blocked.clear();
        r.allowed.clear();

        // hidden numbers
        r.hidden = true;
        same("hidden", Screen.decide(r, null, false, Screen.NOT_VERIFIED, log, now).reason, "hidden blocked");
        r.hidden = false;

        // neighbor spoofing
        r.neighbor = true;
        r.myNumber = "(313) 867-5309";
        same("neighbor", Screen.decide(r, "3138671111", false, Screen.NOT_VERIFIED, log, now).reason, "neighbor");
        same("ok", Screen.decide(r, "3138675309", false, Screen.NOT_VERIFIED, log, now).reason, "own number is not a neighbor");
        same("ok", Screen.decide(r, "3134441111", false, Screen.NOT_VERIFIED, log, now).reason, "other prefix");
        r.neighbor = false;

        // waves: the third different number from one prefix in a day
        log.add(new Entry(now - 3_600_000, "2485550001", Screen.Action.ALLOW, "ok"));
        log.add(new Entry(now - 1_800_000, "2485550002", Screen.Action.ALLOW, "ok"));
        log.add(new Entry(now - 1_700_000, "2485550002", Screen.Action.ALLOW, "ok"));
        r.waves = true;
        same("wave", Screen.decide(r, "2485550003", false, Screen.NOT_VERIFIED, log, now).reason, "wave caught");
        same("ok", Screen.decide(r, "2485550002", false, Screen.NOT_VERIFIED, log, now).reason, "repeat caller is not a new number");
        same("ok", Screen.decide(r, "2485550003", false, Screen.NOT_VERIFIED, log, now + 2 * Screen.DAY).reason, "old wave forgotten");
        // a number on the allowed list doesn't count toward a wave
        List<Entry> two = new ArrayList<>();
        two.add(new Entry(now - 3_600_000, "5175550001", Screen.Action.ALLOW, "ok"));
        two.add(new Entry(now - 1_800_000, "5175550002", Screen.Action.ALLOW, "allowed"));
        same("ok", Screen.decide(r, "5175550003", false, Screen.NOT_VERIFIED, two, now).reason, "allowed numbers are not a wave");
        r.waves = false;

        // wave suggestions
        log.add(new Entry(now, "2485550003", Screen.Action.ALLOW, "ok"));
        List<Waves.Wave> w = Waves.find(log, r, now - 7 * Screen.DAY);
        same(1, w.size(), "one wave found");
        same("248555", w.get(0).prefix, "wave prefix");
        same(3, w.get(0).numbers.size(), "wave numbers");
        same(4, w.get(0).calls, "wave calls");
        r.blocked.add("248555*");
        same(0, Waves.find(log, r, now - 7 * Screen.DAY).size(), "blocked wave not suggested again");
        r.blocked.clear();

        // other countries, and unknown callers going to voicemail
        r.abroad = true;
        same("abroad", Screen.decide(r, "+447700900123", false, Screen.NOT_VERIFIED, log, now).reason, "abroad");
        same("abroad", Screen.decide(r, Numbers.normalize("447700900123"), false, Screen.NOT_VERIFIED, log, now).reason, "abroad without a plus");
        same("ok", Screen.decide(r, "3135550123", false, Screen.NOT_VERIFIED, log, now).reason, "US numbers are not abroad");
        r.abroad = false;
        r.unknown = true;
        Screen.Decision u = Screen.decide(r, "3135550123", false, Screen.PASSED, log, now);
        same("unknown", u.reason, "unknown caller");
        same(Screen.Action.SILENCE, u.action, "unknown callers are silenced, never hung up on");

        // switched off
        r.on = false;
        same(Screen.Action.ALLOW, Screen.decide(r, "3135550123", false, Screen.FAILED, log, now).action, "off");

        if (failures > 0) {
            System.out.println(failures + " failed");
            System.exit(1);
        }
        System.out.println("All checks passed");
    }
}

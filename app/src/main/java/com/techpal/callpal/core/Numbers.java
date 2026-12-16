package com.techpal.callpal.core;

/**
 * Phone numbers and number patterns, in one shape so they can be compared.
 * US and Canada numbers become 10 digits (3135550123). Numbers from other countries keep a
 * leading + (+447700900123). A pattern that ends in * matches every number that starts that way.
 */
public final class Numbers {
    private Numbers() { }

    /** A caller's number as 10 digits, or +digits for other countries. "" when there is none. */
    public static String normalize(String raw) {
        if (raw == null) return "";
        StringBuilder d = new StringBuilder();
        boolean plus = false;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c >= '0' && c <= '9') d.append(c);
            else if (c == '+' && d.length() == 0) plus = true;
        }
        String s = d.toString();
        if (s.isEmpty()) return "";
        if (plus) return s.length() == 11 && s.charAt(0) == '1' ? s.substring(1) : "+" + s;
        if (s.length() == 11 && s.charAt(0) == '1') return s.substring(1);
        if (s.startsWith("011") && s.length() > 6) return "+" + s.substring(3);
        // Longer than a US number and not 1 + 10 digits: a number from another country sent without its +.
        if (s.length() > 11 || (s.length() == 11 && s.charAt(0) != '1')) return "+" + s;
        return s;
    }

    /** True for a 10-digit US or Canada number. */
    public static boolean local(String n) {
        if (n == null || n.length() != 10) return false;
        for (int i = 0; i < 10; i++) if (n.charAt(i) < '0' || n.charAt(i) > '9') return false;
        return true;
    }

    /** Area code and the next three digits (313555 for 313-555-0123), or null. */
    public static String prefix(String n) {
        return local(n) ? n.substring(0, 6) : null;
    }

    /**
     * What a person typed as a rule, in the stored shape: "313-555-*" becomes "313555*",
     * "1 (800) 555-0199" becomes "8005550199". A short US number without a star is taken as
     * "starts with". Returns "" when there are no digits.
     */
    public static String pattern(String raw) {
        if (raw == null) return "";
        String t = raw.trim();
        boolean star = t.indexOf('*') >= 0;
        boolean plus = false;
        StringBuilder d = new StringBuilder();
        for (int i = 0; i < t.length(); i++) {
            char c = t.charAt(i);
            if (c >= '0' && c <= '9') d.append(c);
            else if (c == '+' && d.length() == 0) plus = true;
        }
        String s = d.toString();
        if (s.isEmpty()) return "";
        if (s.startsWith("011")) { s = s.substring(3); plus = true; }
        if (s.charAt(0) == '1') { s = s.substring(1); plus = false; } // the US and Canada country code
        if (s.isEmpty()) return "";
        if (plus) return "+" + s + (star ? "*" : "");
        if (star || s.length() < 10) return s + "*";
        return s.substring(0, Math.min(10, s.length())) + (s.length() > 10 ? "*" : "");
    }

    public static boolean matches(String pattern, String number) {
        if (pattern == null || pattern.isEmpty() || number == null || number.isEmpty()) return false;
        if (pattern.endsWith("*")) return number.startsWith(pattern.substring(0, pattern.length() - 1));
        return pattern.equals(number);
    }

    /** True when the pattern catches every number in this 6-digit prefix. */
    public static boolean covers(String pattern, String prefix) {
        if (pattern == null || !pattern.endsWith("*") || prefix == null) return false;
        String stem = pattern.substring(0, pattern.length() - 1);
        return stem.length() <= prefix.length() && prefix.startsWith(stem);
    }

    /** 3135550123 → 313-555-0123, 313555* → 313-555-*. Others are shown as they are. */
    public static String show(String n) {
        if (n == null || n.isEmpty()) return "Hidden number";
        if (n.charAt(0) == '+') return n;
        boolean star = n.endsWith("*");
        String d = star ? n.substring(0, n.length() - 1) : n;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < d.length(); i++) {
            if ((i == 3 || i == 6) && d.length() <= 10) b.append('-');
            b.append(d.charAt(i));
        }
        if (star) b.append(b.length() > 0 && b.charAt(b.length() - 1) != '-' && (d.length() == 3 || d.length() == 6) ? "-*" : "*");
        return b.toString();
    }
}

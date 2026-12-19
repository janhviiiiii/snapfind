package com.snapfind.common;

/** Trims typed-in text to what fits. */
public final class Text {
    private Text() {}

    public static String limit(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }

    public static String tag(String s) {
        return limit(s.strip().toLowerCase(), 40);
    }
}

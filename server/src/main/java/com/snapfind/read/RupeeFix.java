package com.snapfind.read;

import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Tesseract has never learned the rupee sign. It reads it as a pound sign, a tilde or a Hindi letter,
 * so those become a rupee sign when they sit right before a number.
 * In some fonts it looks like the Hindi digit two, and can pull the next digit into Hindi with it.
 * Nobody mixes both kinds of digit in one number.
 * The cost: a real price in pounds would be shown in rupees.
 */
final class RupeeFix {
    private static final Pattern MISREAD = Pattern.compile("(?<!\\S)(?:[~\u00a3\u00a5\u00ab]|\u0930(?:\u094d|\u0941)?[\u200c\u200d]?)\\s?(?=[0-9])");
    private static final Pattern MIXED = Pattern.compile("(?<!\\S)\u0968([\u0966-\u096f]*)(?=[0-9])");

    private RupeeFix() {}

    static String apply(String text) {
        String fixed = MISREAD.matcher(text).replaceAll("\u20b9");
        return MIXED.matcher(fixed).replaceAll(m -> "\u20b9" + m.group(1).chars().mapToObj(c -> String.valueOf(c - 0x0966)).collect(Collectors.joining()));
    }
}

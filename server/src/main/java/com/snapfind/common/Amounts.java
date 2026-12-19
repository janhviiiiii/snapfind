package com.snapfind.common;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Checks typed-in amounts. Numbers like 1e999999999 are short to send but would fill the memory. */
public final class Amounts {
    private static final BigDecimal MAX = new BigDecimal("1000000000");

    private Amounts() {}

    public static BigDecimal check(Object value) {
        if (value == null) return null;
        try {
            BigDecimal n = value instanceof BigDecimal b ? b : new BigDecimal(shortText(value));
            if (Math.abs((long) n.scale()) <= 30 && n.precision() <= 30 && n.signum() >= 0 && n.compareTo(MAX) <= 0) return n.setScale(2, RoundingMode.HALF_UP);
        } catch (NumberFormatException notANumber) {
            // falls through to the message below
        }
        throw new IllegalArgumentException("Enter an amount between 0 and 1,000,000,000");
    }

    private static String shortText(Object value) {
        String s = String.valueOf(value);
        if (s.length() > 40) throw new NumberFormatException();
        return s;
    }
}

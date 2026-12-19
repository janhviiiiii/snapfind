package com.snapfind.understand;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Puts the Hindi words that matter for receipts, amounts and dates into the English ones the other rules know,
 * so each rule is written once. Only used for working things out: the text people see and search stays as it was.
 */
final class Hindi {
    private static final String DIGITS = "[0-9\u0966-\u096f]", NUMBER = "(" + DIGITS + "[0-9\u0966-\u096f,]*(?:\\." + DIGITS + "{1,2})?)";
    private static final String START = "(?<![\\p{L}\\p{M}])", END = "(?![\\p{L}\\p{M}])";
    private static final String RUPEES = "(?:रुपय[ेाों]+|रुपए|रुपये|रू|रु)" + END + "\\.?";
    /** "रु. 500" or "500 रुपये", whichever comes first. */
    private static final Pattern MONEY = Pattern.compile(START + RUPEES + "\\s*" + NUMBER + "|(?<![0-9\u0966-\u096f,.])" + NUMBER + "\\s*" + RUPEES);

    private static final Map<Pattern, String> MONTHS = words(
            "जनवरी", "jan", "(?:फ\u093c?|\u095e)रवरी", "feb", "मार्च", "mar", "अप्रैल", "apr", "मई", "may", "जून", "jun",
            "जुलाई", "jul", "अगस्त", "aug", "सित(?:[ंँ]|म्)?बर", "sep", "अक्[टत]ूबर", "oct", "नव(?:[ंँ]|म्)?बर", "nov", "दिस(?:[ंँ]|म्)?बर", "dec");
    // A bill alone isn't proof ("pay the bill"), so it counts only as much as "payable" does
    private static final Map<Pattern, String> CLUES = words(
            "रसीद|चालान|इनवॉइस|बिल\\s+(?:संख्या|नंबर|नं|दिनांक|तिथि)", "receipt", "बिल|देय", "payable", "कुल", "total",
            "भुगतान", "paid", "राशि|रकम", "amount", "टिकट", "ticket", "सीट", "seat", "कोच", "coach");

    private static final String ASKED = NUMBER + "\\s*(?:" + RUPEES + "\\s*)?";
    private static final Pattern BETWEEN = Pattern.compile(ASKED + "(?:से|और)\\s+" + ASKED + "के\\s+बीच" + END);
    private static final Pattern ABOVE = Pattern.compile(ASKED + "से\\s+(?:ज[\u093c]?्यादा|\u095b्यादा|अधिक|ऊपर)" + END);
    private static final Pattern BELOW = Pattern.compile(ASKED + "से\\s+(?:कम|नीचे)" + END);
    private static final Pattern IN_MONTH = Pattern.compile("\\b(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)((?:\\s+20[0-9]{2})?)\\s+(?:में|के|का|की)" + END);

    private Hindi() {}

    /** For text read from a file. */
    static String toEnglish(String text) {
        if (!hasHindi(text)) return text;
        String s = MONEY.matcher(text).replaceAll(m -> " rs " + (m.group(1) != null ? m.group(1) : m.group(2)) + " ");
        return digits(swap(swap(s, MONTHS), CLUES));
    }

    /** "500 से ज्यादा" becomes "above 500". */
    static String amountsAsked(String query) {
        if (!hasHindi(query)) return query;
        String s = BETWEEN.matcher(query).replaceAll(m -> " between " + digits(m.group(1)) + " and " + digits(m.group(2)) + " ");
        s = ABOVE.matcher(s).replaceAll(m -> " above " + digits(m.group(1)) + " ");
        return BELOW.matcher(s).replaceAll(m -> " below " + digits(m.group(1)) + " ");
    }

    /** "मार्च में" becomes "in mar". */
    static String datesAsked(String query) {
        if (!hasHindi(query)) return query;
        String s = swap(query, MONTHS);
        return s.equals(query) ? query : IN_MONTH.matcher(digits(s)).replaceAll(" in $1$2 ");
    }

    private static boolean hasHindi(String s) {
        return s.chars().anyMatch(c -> c >= 0x0900 && c <= 0x097f);
    }

    private static String digits(String s) {
        StringBuilder out = new StringBuilder(s);
        for (int i = 0; i < out.length(); i++) {
            char c = out.charAt(i);
            if (c >= 0x0966 && c <= 0x096f) out.setCharAt(i, (char) (c - 0x0966 + '0'));
        }
        return out.toString();
    }

    private static String swap(String s, Map<Pattern, String> words) {
        for (var w : words.entrySet()) s = w.getKey().matcher(s).replaceAll(Matcher.quoteReplacement(w.getValue()));
        return s;
    }

    private static Map<Pattern, String> words(String... pairs) {
        Map<Pattern, String> out = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) out.put(Pattern.compile(START + "(?:" + pairs[i] + ")" + END), pairs[i + 1]);
        return out;
    }
}

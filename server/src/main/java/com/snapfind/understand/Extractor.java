package com.snapfind.understand;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Finds amounts, dates, links, phone numbers and private numbers in text. */
@Component
public class Extractor {
    private static final int I = Pattern.CASE_INSENSITIVE;
    private static final Pattern AMOUNT = Pattern.compile("(?:₹|\\brs\\.?|\\binr)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)", I);
    private static final Pattern TOTAL = Pattern.compile("\\b(grand total|total|amount paid|paid|amount|payable)\\b", I);
    private static final Pattern PLAIN_MONEY = Pattern.compile("(?<![0-9/:.-])([0-9]{1,3}(?:,[0-9]{2,3})+(?:\\.[0-9]{2})?|[0-9]+\\.[0-9]{2})(?![0-9/:-])");
    private static final Pattern LINK = Pattern.compile("https?://[^\\s<>\"']+|\\bwww\\.[^\\s<>\"']+", I);
    // Starting only where a name starts keeps a long line with no spaces from taking minutes
    private static final Pattern EMAIL = Pattern.compile("(?<![a-z0-9._%+-])[a-z0-9._%+-]+@[a-z0-9-]+(?:\\.[a-z0-9-]+)*\\.[a-z]{2,}", I);
    private static final Pattern UPI = Pattern.compile("\\b[a-z0-9._-]{2,}@[a-z]{2,}\\b(?!\\.)", I);
    private static final Pattern PHONE = Pattern.compile("(?<![0-9])(?:\\+91[ -]?)?[6-9][0-9]{4}[ -]?[0-9]{5}(?![0-9])");
    private static final Pattern LONG_NUMBER = Pattern.compile("(?<![0-9])[0-9](?:[ -]?[0-9]){11,18}(?![0-9])");
    private static final Pattern PAN = Pattern.compile("\\b[A-Z]{3}[ABCFGHLJPT][A-Z][0-9]{4}[A-Z]\\b");
    private static final Pattern PASSWORD = Pattern.compile("\\b(?:password|passcode|cvv|pin)\\s*[:=]\\s*\\S+", I);

    private static final List<String> MONTHS = List.of("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec");
    private static final String MONTH = "(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*";
    private static final Pattern DAY_MONTH = Pattern.compile("\\b([0-3]?[0-9])(?:st|nd|rd|th)?[ -]" + MONTH + "(?:[ ,-]+(20[0-9]{2}))?\\b", I);
    private static final Pattern MONTH_DAY = Pattern.compile("\\b" + MONTH + " ([0-3]?[0-9])(?:st|nd|rd|th)?,? (20[0-9]{2})\\b", I);
    private static final Pattern NUMERIC = Pattern.compile("\\b([0-3]?[0-9])[/.-]([01]?[0-9])[/.-](20[0-9]{2})\\b");
    private static final Pattern ISO = Pattern.compile("\\b(20[0-9]{2})-([01][0-9])-([0-3][0-9])\\b");

    /** @param taken when the file was made, used to guess the year of dates like "14 Jan" */
    public Found extract(String original, LocalDate taken) {
        String text = Hindi.toEnglish(original);
        List<String> emails = all(EMAIL, text);
        List<String> upi = all(UPI, text).stream().filter(u -> emails.stream().noneMatch(e -> e.startsWith(u))).toList();
        return new Found(amount(text), date(text, taken), isSensitive(text),
                new Found.Details(all(LINK, text), emails, all(PHONE, text), upi, List.of()));
    }

    private static List<String> all(Pattern p, String text) {
        Set<String> out = new LinkedHashSet<>();
        Matcher m = p.matcher(text);
        while (m.find() && out.size() < 20) out.add(m.group().replaceAll("[.,)]+$", ""));
        return List.copyOf(out);
    }

    /** The biggest figure on a "total" or "paid" line if there is one, otherwise the biggest amount anywhere. */
    private static BigDecimal amount(String text) {
        BigDecimal total = null;
        for (String line : text.split("\\R")) {
            Matcher label = TOTAL.matcher(line);
            if (!label.find()) continue;
            BigDecimal n = biggest(AMOUNT, line);
            // Without a currency sign, trust only numbers written like money: 1,250 or 1250.00
            if (n == null) n = biggest(PLAIN_MONEY, line.substring(label.end()));
            if (n != null && (total == null || n.compareTo(total) > 0)) total = n;
        }
        return total != null ? total : biggest(AMOUNT, text);
    }

    private static BigDecimal biggest(Pattern p, String text) {
        return p.matcher(text).results()
                .map(r -> r.group(1).replace(",", ""))
                .filter(s -> s.length() <= 12)
                .map(BigDecimal::new)
                .max(Comparator.naturalOrder()).orElse(null);
    }

    /** The first real date in the text. */
    private static LocalDate date(String text, LocalDate taken) {
        TreeMap<Integer, LocalDate> found = new TreeMap<>();
        Matcher dm = DAY_MONTH.matcher(text);
        while (dm.find()) {
            int month = MONTHS.indexOf(dm.group(2).toLowerCase()) + 1, day = Integer.parseInt(dm.group(1));
            if (dm.group(3) != null) put(found, dm.start(), Integer.parseInt(dm.group(3)), month, day);
            else {
                // "14 Jan" on a screenshot taken in December means next January, not last
                LocalDate best = null;
                for (int y = taken.getYear() - 1; y <= taken.getYear() + 1; y++) {
                    LocalDate d = make(y, month, day);
                    if (d != null && (best == null || gap(d, taken) < gap(best, taken))) best = d;
                }
                if (best != null) found.put(dm.start(), best);
            }
        }
        Matcher md = MONTH_DAY.matcher(text);
        while (md.find()) put(found, md.start(), Integer.parseInt(md.group(3)), MONTHS.indexOf(md.group(1).toLowerCase()) + 1, Integer.parseInt(md.group(2)));
        Matcher n = NUMERIC.matcher(text);
        while (n.find()) put(found, n.start(), Integer.parseInt(n.group(3)), Integer.parseInt(n.group(2)), Integer.parseInt(n.group(1)));
        Matcher iso = ISO.matcher(text);
        while (iso.find()) put(found, iso.start(), Integer.parseInt(iso.group(1)), Integer.parseInt(iso.group(2)), Integer.parseInt(iso.group(3)));
        return found.isEmpty() ? null : found.firstEntry().getValue();
    }

    private static long gap(LocalDate a, LocalDate b) {
        return Math.abs(a.toEpochDay() - b.toEpochDay());
    }

    private static void put(Map<Integer, LocalDate> found, int at, int y, int m, int d) {
        LocalDate date = make(y, m, d);
        if (date != null) found.put(at, date);
    }

    /** Null for dates that don't exist, like 31 Feb. */
    private static LocalDate make(int y, int m, int d) {
        try {
            return LocalDate.of(y, m, d);
        } catch (DateTimeException e) {
            return null;
        }
    }

    private static boolean isSensitive(String text) {
        if (PAN.matcher(text).find() || PASSWORD.matcher(text).find()) return true;
        Matcher m = LONG_NUMBER.matcher(text);
        while (m.find()) {
            String digits = m.group().replaceAll("[^0-9]", "");
            if (digits.length() == 12 && digits.charAt(0) > '1' && aadhaarChecksum(digits)) return true;
            if (digits.length() >= 13 && "23456".indexOf(digits.charAt(0)) >= 0 && cardChecksum(digits)) return true;
        }
        return false;
    }

    /** Luhn check, used by bank cards. */
    private static boolean cardChecksum(String digits) {
        int sum = 0;
        for (int i = 0; i < digits.length(); i++) {
            int d = digits.charAt(digits.length() - 1 - i) - '0';
            if (i % 2 == 1 && (d *= 2) > 9) d -= 9;
            sum += d;
        }
        return sum % 10 == 0;
    }

    private static final String[] MULTIPLY = {"0123456789", "1234067895", "2340178956", "3401289567", "4012395678",
            "5987604321", "6598710432", "7659821043", "8765932104", "9876543210"};
    private static final String[] PERMUTE = {"0123456789", "1576283094", "5803796142", "8916043527", "9453126870",
            "4286573901", "2793806415", "7046913258"};

    /** Verhoeff check, used by Aadhaar numbers. */
    private static boolean aadhaarChecksum(String digits) {
        int c = 0;
        for (int i = 0; i < digits.length(); i++) {
            int p = PERMUTE[i % 8].charAt(digits.charAt(digits.length() - 1 - i) - '0') - '0';
            c = MULTIPLY[c].charAt(p) - '0';
        }
        return c == 0;
    }
}

package com.snapfind.understand;

import com.snapfind.snap.Kind;
import java.text.NumberFormat;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Understands plain searches such as "payments above 500 in march" or "code from last week". */
@Component
public class QuestionParser {
    private static final String MONEY = "(?:₹|rs\\.?|inr)?\\s*([0-9][0-9,]*(?:\\.[0-9]+)?)(k?)\\b";
    private static final Pattern BETWEEN = Pattern.compile("\\bbetween\\s+" + MONEY + "\\s+(?:and|to)\\s+" + MONEY);
    private static final Pattern ABOVE = Pattern.compile("(?:\\b(?:above|over|more than|at least)|>)\\s*" + MONEY);
    private static final Pattern BELOW = Pattern.compile("(?:\\b(?:below|under|less than|at most)|<)\\s*" + MONEY);
    private static final Pattern AROUND = Pattern.compile("\\b(?:around|about)\\s+" + MONEY);
    private static final List<String> MONTHS = List.of("january", "february", "march", "april", "may", "june", "july",
            "august", "september", "october", "november", "december");
    // "may" and "march" are ordinary words too, so a month needs "in" before it or a year after it
    private static final Pattern MONTH = Pattern.compile("\\b(?:(in|from|during|of)\\s+)?([a-z]{3,9})(?:\\s+(20[0-9]{2}))?\\b");
    private static final Pattern YEAR = Pattern.compile("\\b(?:in|from|during)\\s+(20[0-9]{2})\\b");
    private static final Pattern RELATIVE = Pattern.compile("\\b(?:from\\s+|in\\s+)?(today|yesterday|this week|last week|this month|last month|this year|last year)\\b");
    private static final Pattern STARRED = Pattern.compile("\\b(starred|favou?rites?)\\b");
    private static final Map<String, Kind> KINDS = Map.ofEntries(
            Map.entry("receipt", Kind.RECEIPT), Map.entry("bill", Kind.RECEIPT), Map.entry("payment", Kind.RECEIPT), Map.entry("invoice", Kind.RECEIPT),
            Map.entry("ticket", Kind.TICKET), Map.entry("booking", Kind.TICKET),
            Map.entry("timetable", Kind.TIMETABLE), Map.entry("schedule", Kind.TIMETABLE),
            Map.entry("chat", Kind.CHAT), Map.entry("conversation", Kind.CHAT),
            Map.entry("बिल", Kind.RECEIPT), Map.entry("रसीद", Kind.RECEIPT), Map.entry("भुगतान", Kind.RECEIPT), Map.entry("टिकट", Kind.TICKET),
            Map.entry("code", Kind.CODE), Map.entry("note", Kind.NOTE));
    private static final Set<String> FILLER = Set.of("show", "me", "find", "get", "my", "all", "any", "the", "a", "an", "with", "of", "for",
            "from", "in", "on", "to", "that", "screenshot", "screenshots", "photo", "photos", "picture", "pictures", "pic", "pics", "snap", "snaps", "where", "who", "what", "when", "has", "have", "had", "did", "i", "is", "was", "and", "about", "during",
            "का", "के", "की", "में", "से", "वाला", "वाले", "वाली");

    /** The question while it is being worked out. */
    private static final class Draft {
        String rest;
        Kind kind;
        Double min, max;
        LocalDate from, to;
        Integer month;
        boolean starred;
        final List<Question.Part> parts = new ArrayList<>();

        boolean part(String type, String label) {
            parts.add(new Question.Part(type, Character.toUpperCase(label.charAt(0)) + label.substring(1)));
            return true;
        }

        void range(LocalDate from, LocalDate to) {
            this.from = from;
            this.to = to;
        }
    }

    /** @param ignore filter types the user removed; those words are searched as ordinary text */
    public Question parse(String query, LocalDate today, Set<String> ignore) {
        Draft d = new Draft();
        d.rest = query == null ? "" : query.toLowerCase(Locale.ROOT).strip();
        if (!ignore.contains("amount")) amounts(d);
        if (!ignore.contains("date")) dates(d, today);
        if (!ignore.contains("starred")) take(d, STARRED, m -> {
            d.starred = true;
            return d.part("starred", "Starred");
        });
        List<String> words = new ArrayList<>();
        for (String raw : d.rest.split("[^\\p{L}\\p{M}\\p{N}@._-]+")) {
            String w = raw.replaceAll("^[._-]+|[._-]+$", "");
            if (w.isEmpty() || FILLER.contains(w)) continue;
            Kind k = KINDS.getOrDefault(w, w.endsWith("s") ? KINDS.get(w.substring(0, w.length() - 1)) : null);
            if (k != null && d.kind == null && !ignore.contains("kind")) {
                d.kind = k;
                d.part("kind", k.label);
            } else words.add(w);
        }
        return new Question(words, d.kind, d.min, d.max, d.from, d.to, d.month, d.starred, d.parts);
    }

    private static void amounts(Draft d) {
        d.rest = Hindi.amountsAsked(d.rest);
        take(d, BETWEEN, m -> {
            d.min = money(m, 1);
            d.max = money(m, 3);
            return d.part("amount", rupees(d.min) + " to " + rupees(d.max));
        });
        take(d, ABOVE, m -> {
            d.min = money(m, 1);
            return d.part("amount", rupees(d.min) + " or more");
        });
        take(d, BELOW, m -> {
            d.max = money(m, 1);
            return d.part("amount", rupees(d.max) + " or less");
        });
        take(d, AROUND, m -> {
            double n = money(m, 1);
            d.min = n * 0.9;
            d.max = n * 1.1;
            return d.part("amount", "Around " + rupees(n));
        });
    }

    private static void dates(Draft d, LocalDate today) {
        d.rest = Hindi.datesAsked(d.rest);
        take(d, RELATIVE, m -> {
            LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            LocalDate first = today.withDayOfMonth(1);
            switch (m.group(1)) {
                case "today" -> d.range(today, today);
                case "yesterday" -> d.range(today.minusDays(1), today.minusDays(1));
                case "this week" -> d.range(monday, monday.plusDays(6));
                case "last week" -> d.range(monday.minusDays(7), monday.minusDays(1));
                case "this month" -> d.range(first, first.plusMonths(1).minusDays(1));
                case "last month" -> d.range(first.minusMonths(1), first.minusDays(1));
                case "this year" -> year(d, today.getYear());
                default -> year(d, today.getYear() - 1);
            }
            return d.part("date", m.group(1));
        });
        if (d.from != null) return;
        take(d, MONTH, m -> {
            int month = month(m.group(2));
            if (month == 0 || m.group(1) == null && m.group(3) == null) return false;
            if (m.group(3) == null) {
                d.month = month; // any year
                return d.part("date", MONTHS.get(month - 1));
            }
            LocalDate start = LocalDate.of(Integer.parseInt(m.group(3)), month, 1);
            d.range(start, start.plusMonths(1).minusDays(1));
            return d.part("date", MONTHS.get(month - 1) + " " + m.group(3));
        });
        if (d.from == null && d.month == null) take(d, YEAR, m -> {
            year(d, Integer.parseInt(m.group(1)));
            return d.part("date", m.group(1));
        });
    }

    private static void year(Draft d, int y) {
        d.range(LocalDate.of(y, 1, 1), LocalDate.of(y, 12, 31));
    }

    /** 1 to 12 for "march", "mar" or "sept", otherwise 0. */
    private static int month(String word) {
        for (int i = 0; i < 12; i++) {
            String full = MONTHS.get(i);
            if (word.equals(full) || word.equals(full.substring(0, 3)) || word.equals("sept") && i == 8) return i + 1;
        }
        return 0;
    }

    /** Offers each match to {@code use}. The first one it accepts is cut out of the text. */
    private static void take(Draft d, Pattern p, Predicate<Matcher> use) {
        Matcher m = p.matcher(d.rest);
        while (m.find()) {
            if (use.test(m)) {
                d.rest = d.rest.substring(0, m.start()) + " " + d.rest.substring(m.end());
                return;
            }
        }
    }

    private static double money(Matcher m, int group) {
        double n = Double.parseDouble(m.group(group).replace(",", ""));
        return m.group(group + 1).isEmpty() ? n : n * 1000;
    }

    private static String rupees(double n) {
        return "₹" + NumberFormat.getIntegerInstance(Locale.of("en", "IN")).format(n);
    }
}

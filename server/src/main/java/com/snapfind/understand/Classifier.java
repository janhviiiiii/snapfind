package com.snapfind.understand;

import com.snapfind.snap.Kind;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Works out what a snap shows by scoring clues in its text.
 * It's a set of readable rules, not a trained model, so every answer comes with its reasons.
 */
@Component
public class Classifier {
    public record Result(Kind kind, String reason) {}

    private record Clue(Kind kind, int points, int atLeast, String says, Pattern pattern) {}

    private static final int ENOUGH = 3;
    private static final List<Clue> CLUES = List.of(
            clue(Kind.RECEIPT, 2, 1, "has an amount of money", "(₹|\\brs\\.?|\\binr)\\s*[0-9]"),
            clue(Kind.RECEIPT, 3, 1, "mentions a receipt, invoice or bill", "\\b(receipt|invoice|bill (no|date))\\b"),
            clue(Kind.RECEIPT, 2, 1, "shows a payment or total", "\\b(paid|payable|payment|total|subtotal|gst|transaction id|utr|upi)\\b"),
            clue(Kind.TICKET, 4, 1, "mentions a ticket, booking or PNR", "\\b(pnr|boarding|e-?ticket|ticket|booking id|admit one)\\b"),
            clue(Kind.TICKET, 3, 1, "has a seat, coach, gate or platform", "\\b(seat|coach|gate|platform|berth)\\b"),
            clue(Kind.TICKET, 1, 1, "has a departure or arrival time", "\\b(departs?|departure|arrives?|arrival|showtime)\\b"),
            clue(Kind.TIMETABLE, 3, 3, "lists several weekdays", "\\b(mon|tue|wed|thu|fri|sat)(day|sday|nesday|rsday|urday)?\\b"),
            clue(Kind.TIMETABLE, 3, 1, "says timetable or schedule", "\\b(time ?table|schedule)\\b"),
            clue(Kind.TIMETABLE, 1, 1, "mentions lectures, labs or exams", "\\b(lecture|lab|period|exam)\\b"),
            clue(Kind.CODE, 3, 3, "has programming keywords", "\\b(public|private|static|void|return|import|const|function|def|class|null)\\b"),
            clue(Kind.CODE, 4, 2, "looks like a database query", "\\b(select .+|from \\w+ \\w|join \\w+|group by|order by|insert into)\\b"),
            clue(Kind.CODE, 2, 2, "has code punctuation", "[{};]\\s*$|=>|\\(\\)|==|\\+="),
            clue(Kind.CODE, 3, 1, "shows an error name", "\\b\\w{3,}(Exception|Error)\\b"),
            clue(Kind.CHAT, 3, 3, "has several message times", "\\b[0-2]?[0-9]:[0-5][0-9]\\s?(am|pm)\\b"),
            clue(Kind.CHAT, 3, 1, "shows chat words like online or typing", "\\b(online|typing|last seen|type a message|delivered)\\b"),
            clue(Kind.NOTE, 2, 3, "has a list", "^\\s*([-•*]|[0-9]+[.)])\\s+\\S"),
            clue(Kind.NOTE, 3, 1, "says notes or to-do", "\\b(notes?|to-?do|remember|unit [0-9ivx]+|chapter)\\b"));

    private static Clue clue(Kind kind, int points, int atLeast, String says, String regex) {
        return new Clue(kind, points, atLeast, says, Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.MULTILINE));
    }

    public Result classify(String original) {
        String text = Hindi.toEnglish(original);
        Map<Kind, Integer> scores = new EnumMap<>(Kind.class);
        Map<Kind, List<String>> reasons = new EnumMap<>(Kind.class);
        for (Clue c : CLUES) {
            if (c.pattern.matcher(text).results().limit(c.atLeast).count() < c.atLeast) continue;
            scores.merge(c.kind, c.points, Integer::sum);
            reasons.computeIfAbsent(c.kind, k -> new ArrayList<>()).add(c.says);
        }
        return scores.entrySet().stream()
                .filter(e -> e.getValue() >= ENOUGH)
                .max(Map.Entry.comparingByValue())
                .map(e -> new Result(e.getKey(), "It " + String.join(", and it ", reasons.get(e.getKey())) + "."))
                .orElse(new Result(Kind.OTHER, "Nothing in the text gave it away."));
    }
}

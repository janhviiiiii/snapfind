package com.snapfind.web;

import com.fasterxml.jackson.annotation.JsonRawValue;
import com.snapfind.read.Word;
import com.snapfind.search.WordMatcher;
import com.snapfind.snap.Kind;
import com.snapfind.snap.Snap;
import com.snapfind.understand.Question;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/** The shapes of data sent to the app. */
final class Views {
    private Views() {}

    /** A bit of text, and whether it matched the search. */
    record Piece(String t, boolean hit) {}

    record Card(String id, String name, Kind kind, Snap.Status status, String problem, BigDecimal amount, LocalDate day,
                LocalDate mentionedDate, Instant takenAt, boolean starred, boolean trashed, boolean sensitive,
                Set<String> tags, int width, int height, String contentType, List<Piece> snippet) {
        static Card of(Snap s, WordMatcher matcher) {
            return new Card(s.id, s.name, s.kind, s.status, s.problem, s.amount, s.day(), s.mentionedDate, s.takenAt, s.starred,
                    s.trashed, s.sensitive, s.tags, s.width, s.height, s.contentType, matcher == null ? List.of() : around(s.text, matcher));
        }

        static Card of(Snap s) {
            return of(s, null);
        }
    }

    record Full(Card card, String text, String note, String kindReason, long size, @JsonRawValue String details,
                List<Word> matches, List<Card> similar) {}

    record Results(List<Question.Part> understood, List<Card> snaps, long total, Map<Kind, Integer> kinds, long tookMs) {}

    record MonthTotal(String month, BigDecimal total, int count) {}

    /** @param budget the most you want to spend in a month, or null */
    record Money(List<MonthTotal> months, List<Card> snaps, BigDecimal budget) {}

    /** The same change for several snaps. */
    record Many(List<String> ids, Map<String, Object> changes, String addTag) {}

    /** Around fourteen words, starting just before the first match. */
    private static List<Piece> around(String text, WordMatcher matcher) {
        String[] words = text.strip().split("\\s+");
        int first = 0;
        while (first < words.length && !matcher.matches(words[first])) first++;
        if (first == words.length) return List.of();
        List<Piece> out = new ArrayList<>();
        int start = Math.max(0, first - 4);
        for (int i = start; i < Math.min(words.length, start + 14); i++) out.add(new Piece(words[i], matcher.matches(words[i])));
        return out;
    }
}

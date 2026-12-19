package com.snapfind.understand;

import com.snapfind.snap.Kind;
import java.time.LocalDate;
import java.util.List;

/** A search like "payments above 500 in march", broken into its parts. */
public record Question(List<String> words, Kind kind, Double minAmount, Double maxAmount,
                       LocalDate from, LocalDate to, Integer month, boolean starred, List<Part> parts) {
    /** One filter we understood, shown to the user as a removable chip. */
    public record Part(String type, String label) {}
}

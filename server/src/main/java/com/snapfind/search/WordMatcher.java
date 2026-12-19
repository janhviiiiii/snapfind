package com.snapfind.search;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.*;
import org.apache.lucene.analysis.TokenStream;
import org.apache.lucene.analysis.en.EnglishAnalyzer;
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute;

/** Decides which words in a snap match the search, so they can be highlighted. Mirrors the rules in SnapIndex. */
public final class WordMatcher {
    private static final EnglishAnalyzer ENGLISH = new EnglishAnalyzer();
    private final List<String> terms;
    private final Set<String> stems = new HashSet<>();

    public WordMatcher(List<String> terms) {
        this.terms = terms;
        for (String t : terms) stems.addAll(stems(t));
    }

    public boolean matches(String raw) {
        String word = raw.toLowerCase(Locale.ROOT).replaceAll("^[^\\p{L}\\p{N}]+|[^\\p{L}\\p{M}\\p{N}]+$", "");
        if (word.isEmpty() || terms.isEmpty()) return false;
        for (String t : terms) {
            if (word.equals(t) || t.length() >= 3 && word.startsWith(t)) return true;
            if (t.length() >= 5 && word.charAt(0) == t.charAt(0) && oneEditApart(word, t)) return true;
        }
        return stems(word).stream().anyMatch(stems::contains);
    }

    static List<String> stems(String text) {
        List<String> out = new ArrayList<>();
        try (TokenStream ts = ENGLISH.tokenStream("text", text)) {
            var term = ts.addAttribute(CharTermAttribute.class);
            ts.reset();
            while (ts.incrementToken()) out.add(term.toString());
            ts.end();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out;
    }

    private static boolean oneEditApart(String a, String b) {
        if (Math.abs(a.length() - b.length()) > 1) return false;
        int i = 0;
        while (i < a.length() && i < b.length() && a.charAt(i) == b.charAt(i)) i++;
        String restA = a.substring(i), restB = b.substring(i);
        if (restA.length() == restB.length()) return restA.isEmpty() || restA.substring(1).equals(restB.substring(1));
        return restA.length() > restB.length() ? restA.substring(1).equals(restB) : restB.substring(1).equals(restA);
    }
}

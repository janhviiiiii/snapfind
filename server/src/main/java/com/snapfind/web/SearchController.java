package com.snapfind.web;

import com.snapfind.common.Text;
import com.snapfind.library.Library;
import com.snapfind.search.WordMatcher;
import com.snapfind.snap.Kind;
import com.snapfind.understand.Question;
import com.snapfind.understand.QuestionParser;
import com.snapfind.web.Views.*;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
class SearchController {
    private final Library library;
    private final QuestionParser parser;

    SearchController(Library library, QuestionParser parser) {
        this.library = library;
        this.parser = parser;
    }

    @GetMapping("/search")
    Results search(@RequestParam(defaultValue = "") String q, @RequestParam(required = false) Kind kind,
                   @RequestParam(required = false) String tag, @RequestParam(defaultValue = "") Set<String> ignore,
                   @RequestParam(defaultValue = "false") boolean starred, @RequestParam(defaultValue = "false") boolean trashed,
                   @RequestParam(defaultValue = "60") int limit) throws IOException {
        long start = System.nanoTime();
        Question question = parser.parse(Text.limit(q, 300), LocalDate.now(), ignore);
        var hits = library.search(question, kind, tag, starred, trashed, Math.clamp(limit, 1, 500));
        WordMatcher matcher = question.words().isEmpty() ? null : new WordMatcher(question.words());
        List<Card> cards = library.some(hits.ids()).stream().map(s -> Card.of(s, matcher)).toList();
        return new Results(question.parts(), cards, hits.total(), hits.kinds(), (System.nanoTime() - start) / 1_000_000);
    }

    /** Snaps still being read, or that couldn't be. */
    @GetMapping("/unfinished")
    List<Card> unfinished() {
        return library.unfinished().stream().map(Card::of).toList();
    }
}

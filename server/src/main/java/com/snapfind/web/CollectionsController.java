package com.snapfind.web;

import com.snapfind.common.Amounts;
import com.snapfind.library.Library;
import com.snapfind.snap.Kind;
import com.snapfind.snap.Snap;
import com.snapfind.web.Views.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.*;

/** Pages that build themselves: tags, money, dates and lookalikes. */
@RestController
@RequestMapping("/api")
class CollectionsController {
    private final Library library;

    CollectionsController(Library library) {
        this.library = library;
    }

    @GetMapping("/tags")
    Map<String, Long> tags() {
        return library.kept().stream().flatMap(s -> s.tags.stream()).collect(Collectors.groupingBy(t -> t, TreeMap::new, Collectors.counting()));
    }

    @GetMapping("/money")
    Money money() {
        List<Snap> paid = library.kept().stream().filter(s -> s.kind == Kind.RECEIPT && s.amount != null)
                .sorted(Comparator.comparing(Snap::day).reversed()).toList();
        Map<YearMonth, List<Snap>> byMonth = paid.stream().collect(Collectors.groupingBy(s -> YearMonth.from(s.day()), TreeMap::new, Collectors.toList()));
        List<MonthTotal> months = byMonth.entrySet().stream().map(e -> new MonthTotal(e.getKey().toString(),
                e.getValue().stream().map(s -> s.amount).reduce(BigDecimal.ZERO, BigDecimal::add), e.getValue().size())).toList();
        return new Money(months, paid.stream().map(Card::of).toList(), library.budget().orElse(null));
    }

    /** Sets the monthly budget, or clears it if the amount is missing. */
    @PostMapping("/budget")
    void budget(@RequestBody Map<String, BigDecimal> body) {
        BigDecimal amount = Amounts.check(body.get("amount"));
        if (amount != null && amount.signum() == 0) throw new IllegalArgumentException("Enter a budget above zero");
        library.setBudget(amount == null ? null : amount.stripTrailingZeros());
    }

    @GetMapping("/upcoming")
    List<Card> upcoming() {
        LocalDate today = LocalDate.now();
        return library.kept().stream().filter(s -> s.mentionedDate != null && !s.mentionedDate.isBefore(today))
                .sorted(Comparator.comparing(s -> s.mentionedDate)).map(Card::of).toList();
    }

    /** Groups of pictures that look alike and say nearly the same thing. */
    @GetMapping("/lookalikes")
    List<List<Card>> lookalikes() {
        List<Snap> left = new ArrayList<>(library.kept().stream().filter(s -> s.fingerprint != null).toList());
        Map<String, Set<String>> words = left.stream().collect(Collectors.toMap(s -> s.id, s -> new HashSet<>(List.of(s.text.toLowerCase().split("\\s+")))));
        List<List<Card>> groups = new ArrayList<>();
        while (!left.isEmpty()) {
            Snap first = left.removeFirst();
            List<Snap> alike = left.stream().filter(s -> Long.bitCount(s.fingerprint ^ first.fingerprint) <= 6
                    && overlap(words.get(s.id), words.get(first.id)) >= 0.8).toList();
            if (alike.isEmpty()) continue;
            left.removeAll(alike);
            List<Card> group = new ArrayList<>(List.of(Card.of(first)));
            alike.forEach(s -> group.add(Card.of(s)));
            groups.add(group);
        }
        return groups;
    }

    private static double overlap(Set<String> a, Set<String> b) {
        long both = a.stream().filter(b::contains).count();
        return (double) both / (a.size() + b.size() - both);
    }
}

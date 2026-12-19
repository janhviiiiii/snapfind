package com.snapfind;

import static org.junit.jupiter.api.Assertions.*;

import com.snapfind.snap.Kind;
import com.snapfind.understand.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class UnderstandTest {
    private final LocalDate today = LocalDate.of(2026, 12, 18); // a Friday
    private final QuestionParser parser = new QuestionParser();
    private final Extractor extractor = new Extractor();
    private final Classifier classifier = new Classifier();

    private Question ask(String q) {
        return parser.parse(q, today, Set.of());
    }

    @Test
    void understandsKindAmountAndMonth() {
        Question q = ask("payments above ₹500 in March");
        assertEquals(Kind.RECEIPT, q.kind());
        assertEquals(500, q.minAmount());
        assertEquals(3, q.month());
        assertTrue(q.words().isEmpty());
    }

    @Test
    void understandsRangesAndThousands() {
        Question q = ask("bills between 1k and 2,500");
        assertEquals(1000, q.minAmount());
        assertEquals(2500, q.maxAmount());
    }

    @Test
    void understandsRelativeDates() {
        Question q = ask("code from last week");
        assertEquals(LocalDate.of(2026, 12, 7), q.from());
        assertEquals(LocalDate.of(2026, 12, 13), q.to());
    }

    @Test
    void leavesOrdinaryWordsAlone() {
        assertEquals(List.of("march", "past"), ask("march past").words());
        assertEquals(List.of("may", "marketing"), ask("may in marketing").words());
        assertEquals(List.of("wifi", "password"), ask("show me the wifi password").words());
    }

    @Test
    void ignoresQuestionWords() {
        assertEquals(List.of("speaker"), ask("who has the speaker").words());
    }

    @Test
    void removedFiltersBecomeWords() {
        assertEquals(List.of("fee", "receipt"), parser.parse("fee receipt", today, Set.of("kind")).words());
    }

    @Test
    void prefersTheTotalOverOtherAmounts() {
        assertEquals(new BigDecimal("1720.95"), extractor.extract("Cash given Rs. 2,000\nTotal Rs. 1,720.95", today).amount());
        assertEquals(new BigDecimal("349.00"), extractor.extract("Total 349.00", today).amount());
        assertNull(extractor.extract("Order 12345 arrives at 7:30", today).amount());
    }

    @Test
    void guessesTheYearFromWhenItWasTaken() {
        assertEquals(LocalDate.of(2027, 1, 14), extractor.extract("Departs 14 Jan", today).date());
        assertEquals(LocalDate.of(2025, 3, 2), extractor.extract("02/03/2025", today).date());
        assertNull(extractor.extract("31 Feb 2026", today).date());
    }

    @Test
    void spotsPrivateNumbers() {
        assertTrue(extractor.extract("4111 1111 1111 1111", today).sensitive()); // a well-known test card
        assertFalse(extractor.extract("4111 1111 1111 1112", today).sensitive());
        assertTrue(extractor.extract("Password: hello", today).sensitive());
        assertFalse(extractor.extract("Call 98765 43210", today).sensitive());
    }

    @Test
    void tellsKindsApart() {
        assertEquals(Kind.CODE, classifier.classify("public static void main() {\n return null;\n}").kind());
        assertEquals(Kind.RECEIPT, classifier.classify("Payment successful\n₹340 paid to Cafe").kind());
        assertEquals(Kind.TICKET, classifier.classify("PNR 12345\nCoach S4 Seat 31").kind());
        assertEquals(Kind.OTHER, classifier.classify("A lovely sunset").kind());
    }

    @Test
    void readsHindiBills() {
        String bill = "बिजली का बिल\nपिछला बकाया 2,400 रुपये\nकुल राशि 1850 रुपये\nअंतिम तिथि 25 दिसंबर 2026";
        assertEquals(Kind.RECEIPT, classifier.classify(bill).kind());
        assertEquals(new BigDecimal("1850"), extractor.extract(bill, today).amount());
        assertEquals(LocalDate.of(2026, 12, 25), extractor.extract(bill, today).date());
        String digits = "रसीद\nदिनांक ०५/०३/२०२६\nभुगतान रु. १,२५०.५०";
        assertEquals(Kind.RECEIPT, classifier.classify(digits).kind());
        assertEquals(new BigDecimal("1250.50"), extractor.extract(digits, today).amount());
        assertEquals(LocalDate.of(2026, 3, 5), extractor.extract(digits, today).date());
        assertEquals(LocalDate.of(2026, 9, 2), extractor.extract("२ सितम्बर", today).date());
        assertEquals(Kind.OTHER, classifier.classify("कल बिल भरना है").kind());
        assertNull(extractor.extract("कमरा 12, 5 किलो चावल", today).amount());
    }

    @Test
    void understandsHindiQuestions() {
        Question q = ask("मार्च में 500 रुपये से ज्यादा के बिल");
        assertEquals(Kind.RECEIPT, q.kind());
        assertEquals(500, q.minAmount());
        assertEquals(3, q.month());
        assertTrue(q.words().isEmpty(), q.words().toString());
        assertEquals(LocalDate.of(2026, 12, 1), ask("दिसंबर २०२६ की रसीद").from());
        assertEquals(1000, ask("५०० से १००० के बीच").maxAmount());
        assertEquals(List.of("बिजली"), ask("बिजली का बिल").words());
    }
}

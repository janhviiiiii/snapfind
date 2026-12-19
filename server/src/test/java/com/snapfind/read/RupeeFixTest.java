package com.snapfind.read;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class RupeeFixTest {
    @Test
    void correctsWhatTesseractSeesInsteadOfARupeeSign() {
        assertEquals("Paid \u20b912,500", RupeeFix.apply("Paid \u096812,500"));
        assertEquals("\u20b9340", RupeeFix.apply("~340"));
        assertEquals("\u20b9340", RupeeFix.apply("\u0968\u096940"));
    }

    @Test
    void leavesHindiNumbersAlone() {
        assertEquals("\u0968\u0969 \u0968 340", RupeeFix.apply("\u0968\u0969 \u0968 340"));
    }
}

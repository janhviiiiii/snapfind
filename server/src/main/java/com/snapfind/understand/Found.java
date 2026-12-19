package com.snapfind.understand;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Useful things picked out of the text. */
public record Found(BigDecimal amount, LocalDate date, boolean sensitive, Details details) {
    public record Details(List<String> links, List<String> emails, List<String> phones, List<String> upi,
                          List<String> codes) {
        public Details withCodes(List<String> codes) {
            return new Details(links, emails, phones, upi, codes);
        }
    }
}

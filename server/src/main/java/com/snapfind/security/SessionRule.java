package com.snapfind.security;

import jakarta.servlet.http.HttpSession;

/** Says whether a login still counts. Asked on every request. */
public interface SessionRule {
    boolean stillGood(String accountId, HttpSession session);
}

package com.snapfind.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Logs out sessions that are too old, or that were ended by a new password, "log out everywhere" or a deleted account. */
class SessionCheck extends OncePerRequestFilter {
    private final SessionRule rule;

    SessionCheck(SessionRule rule) {
        this.rule = rule;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        if (req.getRequestURI().startsWith("/api/")) {
            HttpSession session = req.getSession(false);
            var who = session == null ? null : SecurityContextHolder.getContext().getAuthentication();
            if (who != null && !rule.stillGood(who.getName(), session)) {
                session.invalidate();
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(req, res);
    }
}

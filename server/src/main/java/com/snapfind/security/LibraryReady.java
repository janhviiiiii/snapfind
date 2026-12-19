package com.snapfind.security;

import com.snapfind.store.Arrivals;
import com.snapfind.store.Keeper;
import com.snapfind.web.Refusal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/** Makes sure someone's library is here before it's used, and that any change to it is kept. */
class LibraryReady extends OncePerRequestFilter {
    private final Arrivals arrivals;
    private final Keeper keeper;

    LibraryReady(Arrivals arrivals, Keeper keeper) {
        this.arrivals = arrivals;
        this.keeper = keeper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        String path = req.getRequestURI();
        String owner = SecurityContextHolder.getContext().getAuthentication() instanceof UsernamePasswordAuthenticationToken t ? t.getName() : null;
        if (owner != null && path.startsWith("/api/")) {
            try {
                arrivals.bring(owner);
            } catch (Exception e) {
                LoggerFactory.getLogger(LibraryReady.class).error("A library couldn't be brought", e);
                Refusal.send(res, 503, "Your library couldn't be fetched. Nothing is lost. Try again in a minute.");
                return;
            }
        }
        try {
            chain.doFilter(req, res);
        } finally {
            if (path.startsWith("/api/") && !Set.of("GET", "HEAD", "OPTIONS").contains(req.getMethod())) {
                if (path.startsWith("/api/account/")) keeper.loginsChanged();
                else if (owner != null) keeper.changed(owner);
            }
        }
    }
}

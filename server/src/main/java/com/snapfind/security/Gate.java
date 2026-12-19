package com.snapfind.security;

import com.snapfind.config.AppSettings;
import com.snapfind.web.PlainPath;
import com.snapfind.web.Refusal;
import com.snapfind.web.ThisComputer;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import org.springframework.web.filter.OncePerRequestFilter;

/** Turns away requests that should never reach an account: unencrypted ones, ones from other websites, and oversized ones. */
class Gate extends OncePerRequestFilter {
    private static final long KB = 1024, MB = 1024 * KB;
    private static final long UPLOAD = 260 * MB;
    private final long restore;

    Gate(AppSettings settings) {
        restore = settings.restoreTotalMb() * MB;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        if (!PlainPath.is(req)) {
            Refusal.send(res, 400, "That address isn't valid");
            return;
        }
        String path = req.getRequestURI();
        if (!path.startsWith("/api/") || path.equals("/api/status")) {
            chain.doFilter(req, res);
            return;
        }
        boolean reading = Set.of("GET", "HEAD").contains(req.getMethod());
        String from = req.getHeader("Sec-Fetch-Site");
        // Passwords and screenshots must never cross a network unencrypted
        if (!req.isSecure() && !ThisComputer.sent(req)) Refusal.send(res, 403, "Open this site with https:// to use it safely");
        // Other websites can't add this header without permission, so they can't make changes behind your back
        else if (!reading && req.getHeader("X-SnapFind") == null) Refusal.send(res, 403, "Missing X-SnapFind header");
        else if (from != null && !from.equals("same-origin") && !(reading && from.equals("none"))) Refusal.send(res, 403, "Open SnapFind itself to do that");
        else if (!reading && tooBig(req, path)) Refusal.send(res, 413, "That's too big to send");
        else chain.doFilter(req, res);
    }

    private boolean tooBig(HttpServletRequest req, String path) {
        long size = req.getContentLengthLong();
        if (size < 0) return req.getHeader("Transfer-Encoding") != null; // won't say how big it is
        long most = path.startsWith("/api/account/") ? 16 * KB : path.equals("/api/snaps") ? UPLOAD : path.equals("/api/restore") ? restore : MB;
        return size > most;
    }
}

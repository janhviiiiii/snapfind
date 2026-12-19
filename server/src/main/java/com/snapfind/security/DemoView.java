package com.snapfind.security;

import com.snapfind.web.Refusal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Arrays;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Shows the demo to whoever asked for it. A cookie remembers the choice, and faking it only gets you the demo.
 * Only looking is allowed, and only at what's listed here.
 */
public class DemoView extends OncePerRequestFilter {
    private static final String COOKIE = "snapfind-demo";
    private static final Pattern LOOKING = Pattern.compile("/api/(search|money|tags|upcoming|lookalikes|unfinished|(snaps|thumbs|files)/[0-9a-f-]{36})");
    /** Ways out of the demo. They work as if it weren't there. */
    private static final Set<String> LEAVING = Set.of("/api/demo", "/api/account/sign-in", "/api/account/sign-up", "/api/account/recover");

    public static void set(HttpServletResponse res, boolean on) {
        res.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(COOKIE, on ? "1" : "").path("/api").httpOnly(true).secure(true).sameSite("Strict")
                .maxAge(on ? -1 : 0).build().toString());
    }

    private static boolean on(HttpServletRequest req) {
        Cookie[] all = req.getCookies();
        return all != null && Arrays.stream(all).anyMatch(c -> c.getName().equals(COOKIE) && "1".equals(c.getValue()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        String path = req.getRequestURI();
        if (!path.startsWith("/api/") || LEAVING.contains(path) || !on(req)) {
            chain.doFilter(req, res);
            return;
        }
        boolean reading = Set.of("GET", "HEAD").contains(req.getMethod());
        if (!reading || !path.equals("/api/status") && !LOOKING.matcher(path).matches()) {
            Refusal.send(res, 403, "This is the demo, so you can only look around. Go to your own library to do that.");
            return;
        }
        var login = SecurityContextHolder.getContext().getAuthentication();
        SecurityContext asVisitor = SecurityContextHolder.createEmptyContext(); // a fresh one, so the real login isn't touched
        asVisitor.setAuthentication(new DemoVisitor(login instanceof UsernamePasswordAuthenticationToken ? login : null));
        SecurityContextHolder.setContext(asVisitor);
        chain.doFilter(req, res);
    }
}

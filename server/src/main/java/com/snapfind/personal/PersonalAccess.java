package com.snapfind.personal;

import com.snapfind.config.AppSettings;
import com.snapfind.web.PlainPath;
import com.snapfind.web.Refusal;
import com.snapfind.web.ThisComputer;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Keeps your screenshots private.
 * This computer gets in freely. Other devices need the PIN, and get nothing at all if no PIN is set.
 */
@Component
@Profile("!accounts")
class PersonalAccess extends OncePerRequestFilter {
    private static final int MAX_TRIES = 5;
    private final AppSettings settings;
    private final byte[] secret;
    private int wrongTries;
    private long lockedUntil;

    PersonalAccess(AppSettings settings) throws IOException {
        this.settings = settings;
        Path file = Path.of(settings.dataDir(), "secret");
        if (!Files.exists(file)) {
            byte[] fresh = new byte[32];
            new SecureRandom().nextBytes(fresh);
            Files.createDirectories(file.getParent());
            Files.write(file, fresh);
        }
        secret = Files.readAllBytes(file);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        res.setHeader("X-Content-Type-Options", "nosniff");
        res.setHeader("Referrer-Policy", "no-referrer");
        res.setHeader("X-Frame-Options", "DENY");
        if (!PlainPath.is(req)) {
            Refusal.send(res, 400, "That address isn't valid");
            return;
        }
        String path = req.getRequestURI();
        if (!path.startsWith("/api/")) {
            chain.doFilter(req, res);
            return;
        }
        boolean reading = reading(req);
        // Other websites can't add this header without permission, so they can't make changes behind your back
        if (!reading && req.getHeader("X-SnapFind") == null) Refusal.send(res, 403, "Missing X-SnapFind header");
        else if (settings.demo()) {
            if (reading) chain.doFilter(req, res);
            else Refusal.send(res, 403, "This is a demo, so changes are turned off. Run SnapFind yourself to use your own files.");
        } else if (path.equals("/api/status") || path.equals("/api/login") || allowed(req)) chain.doFilter(req, res);
        else Refusal.send(res, 401, settings.hasPin() ? "Enter your PIN" : "Phone access is off. Start SnapFind with start.ps1 -Phone.");
    }

    private static boolean reading(HttpServletRequest req) {
        return Set.of("GET", "HEAD").contains(req.getMethod());
    }

    public boolean allowed(HttpServletRequest req) {
        if (settings.demo() || ThisComputer.sent(req)) return true;
        if (!settings.hasPin()) return false;
        String header = req.getHeader("Authorization");
        // <img> tags can't send headers, so pictures carry the token in their address instead
        String given = header != null && header.startsWith("Bearer ") ? header.substring(7) : reading(req) ? req.getParameter("token") : null;
        return given != null && same(given, token());
    }

    /** Returns a token for the right PIN, or null. Five wrong tries in a row lock it for a minute. */
    public synchronized String login(String pin) {
        if (!settings.hasPin()) return null;
        if (System.currentTimeMillis() < lockedUntil) throw new IllegalStateException("Too many tries. Wait a minute, then try again.");
        if (pin != null && same(pin.strip(), settings.pin())) {
            wrongTries = 0;
            return token();
        }
        if (++wrongTries >= MAX_TRIES) {
            wrongTries = 0;
            lockedUntil = System.currentTimeMillis() + 60_000;
        }
        return null;
    }

    /** Made from the PIN and a secret on disk: it survives restarts, and changing the PIN signs every device out. */
    private String token() {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(settings.pin().getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean same(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    @Configuration
    @Profile("!accounts")
    static class Cors {
        @Bean
        FilterRegistrationBean<CorsFilter> corsFilter(AppSettings settings) {
            CorsConfiguration c = new CorsConfiguration();
            c.setAllowedOrigins(settings.allowedOrigins());
            c.setAllowedMethods(List.of("GET", "POST", "PATCH", "DELETE"));
            c.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-SnapFind"));
            c.setMaxAge(3600L);
            var source = new UrlBasedCorsConfigurationSource();
            source.registerCorsConfiguration("/api/**", c);
            var bean = new FilterRegistrationBean<>(new CorsFilter(source));
            bean.setOrder(Ordered.HIGHEST_PRECEDENCE);
            return bean;
        }
    }
}

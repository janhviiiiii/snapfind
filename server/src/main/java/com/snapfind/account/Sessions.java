package com.snapfind.account;

import com.snapfind.security.SessionRule;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.time.Duration;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.stereotype.Component;

/** Who is logged in on which device. Kept in the database, so a restart doesn't log anyone out. */
@Component
@Profile("accounts")
class Sessions implements SessionRule {
    /** Which {@link Account#sessionVersion} a session was made under. */
    private static final String VERSION = "snapfind.version";
    /** Even someone who visits daily has to log in again after this long. */
    private static final Duration LONGEST = Duration.ofDays(30);
    private final AccountRepository accounts;
    private final FindByIndexNameSessionRepository<?> saved;
    private final SecurityContextRepository contexts;

    Sessions(AccountRepository accounts, FindByIndexNameSessionRepository<?> saved, SecurityContextRepository contexts) {
        this.accounts = accounts;
        this.saved = saved;
        this.contexts = contexts;
    }

    /** Always starts a new session, so one planted beforehand is worthless. */
    void start(HttpServletRequest req, HttpServletResponse res, Account a) {
        end(req);
        req.getSession(true).setAttribute(VERSION, a.sessionVersion);
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(a.id, null, List.of()));
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, req, res);
    }

    @Override
    public boolean stillGood(String accountId, HttpSession session) {
        return System.currentTimeMillis() - session.getCreationTime() < LONGEST.toMillis()
                && accounts.sessionVersion(accountId).filter(v -> v.equals(session.getAttribute(VERSION))).isPresent();
    }

    void end(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        if (session != null) session.invalidate();
        SecurityContextHolder.clearContext();
    }

    void endAll(String accountId) {
        saved.findByPrincipalName(accountId).keySet().forEach(saved::deleteById);
    }

    int count(String accountId) {
        return saved.findByPrincipalName(accountId).size();
    }
}

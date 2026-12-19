package com.snapfind.account;

import com.snapfind.add.DemoLibrary;
import com.snapfind.library.Library;
import com.snapfind.security.DemoView;
import com.snapfind.security.DemoVisitor;
import com.snapfind.snap.Snap;
import com.snapfind.web.ThisComputer;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** The account pages. Turns requests into calls to {@link Accounts} and {@link Sessions}. */
@RestController
@RequestMapping("/api")
@Profile("accounts")
class AccountController {
    record SignUp(String name, String email, String password, String invite) {}

    record SignIn(String email, String password) {}

    record Recover(String email, String code, String password) {}

    record ChangePassword(String current, String next) {}

    record Confirm(String password) {}

    record Look(boolean on) {}

    record Code(String recoveryCode) {}

    record Me(String name, String email, Instant since, long used, long space, long snaps, long maxSnaps, int devices) {}

    private final Accounts accounts;
    private final AccountSettings settings;
    private final AccountUser user;
    private final Sessions sessions;
    private final Library library;
    private final DemoLibrary demo;

    AccountController(Accounts accounts, AccountSettings settings, AccountUser user, Sessions sessions, Library library, DemoLibrary demo) {
        this.accounts = accounts;
        this.settings = settings;
        this.user = user;
        this.sessions = sessions;
        this.library = library;
        this.demo = demo;
    }

    @GetMapping("/status")
    Map<String, Object> status(HttpServletRequest req, Authentication who) {
        boolean demo = who instanceof DemoVisitor;
        Authentication login = who instanceof DemoVisitor visitor ? visitor.login() : who;
        boolean in = login instanceof UsernamePasswordAuthenticationToken;
        Map<String, Object> out = new LinkedHashMap<>(Map.of("app", "snapfind", "mode", "accounts", "demo", demo, "allowed", in || demo, "thisComputer", false,
                "safe", req.isSecure() || ThisComputer.sent(req), "signUp", !settings.signUp() ? "closed" : settings.needsInvite() ? "invite" : "open"));
        out.put("signedIn", in);
        if (in) out.put("name", accounts.get(login.getName()).name);
        if (in || demo) {
            out.put("total", library.count());
            out.put("waiting", library.waiting());
        }
        return out;
    }

    /** Switches between the demo and your own library. Anyone can look at the demo. */
    @PostMapping("/demo")
    void look(@RequestBody Look body, HttpServletResponse res) throws Exception {
        DemoView.set(res, body.on());
        if (body.on()) demo.freshen(Snap.DEMO);
    }

    @PostMapping("/account/sign-up")
    Code signUp(@RequestBody SignUp body, HttpServletRequest req, HttpServletResponse res) throws IOException {
        var made = accounts.signUp(body.name(), body.email(), body.password(), body.invite(), address(req));
        enter(req, res, made.account());
        return new Code(made.recoveryCode());
    }

    @PostMapping("/account/sign-in")
    void signIn(@RequestBody SignIn body, HttpServletRequest req, HttpServletResponse res) {
        enter(req, res, accounts.signIn(body.email(), body.password(), address(req)));
    }

    @PostMapping("/account/recover")
    Code recover(@RequestBody Recover body, HttpServletRequest req, HttpServletResponse res) {
        var back = accounts.recover(body.email(), body.code(), body.password(), address(req));
        sessions.endAll(back.account().id);
        enter(req, res, back.account());
        return new Code(back.recoveryCode());
    }

    @GetMapping("/account")
    Me me() {
        Account a = accounts.get(user.owner());
        return new Me(a.name, a.email, a.createdAt, user.used(a.id), settings.quota(), library.count(), settings.maxSnaps(), sessions.count(a.id));
    }

    @PostMapping("/account/sign-out")
    ResponseEntity<Void> signOut(HttpServletRequest req) {
        sessions.end(req);
        return goodbye();
    }

    @PostMapping("/account/sign-out-everywhere")
    ResponseEntity<Void> signOutEverywhere(HttpServletRequest req) {
        String id = user.owner();
        accounts.logOutEverywhere(id);
        sessions.end(req);
        sessions.endAll(id);
        return goodbye();
    }

    /** Logs out every other device, and gives this one a new session. */
    @PostMapping("/account/password")
    void changePassword(@RequestBody ChangePassword body, HttpServletRequest req, HttpServletResponse res) {
        Account a = accounts.changePassword(user.owner(), body.current(), body.next());
        sessions.endAll(a.id);
        sessions.start(req, res, a);
    }

    @PostMapping("/account/recovery-code")
    Code newRecoveryCode(@RequestBody Confirm body) {
        return new Code(accounts.newRecoveryCode(user.owner(), body.password()));
    }

    @PostMapping("/account/delete")
    ResponseEntity<Void> delete(@RequestBody Confirm body, HttpServletRequest req) throws IOException {
        String id = user.owner();
        accounts.delete(id, body.password());
        sessions.end(req);
        sessions.endAll(id);
        return goodbye();
    }

    /** Logging in takes you to your own library, not back to the demo. */
    private void enter(HttpServletRequest req, HttpServletResponse res, Account a) {
        sessions.start(req, res, a);
        DemoView.set(res, false);
    }

    /** Asks the browser to drop the pictures it kept. */
    private static ResponseEntity<Void> goodbye() {
        return ResponseEntity.noContent().header("Clear-Site-Data", "\"cache\"").build();
    }

    private static String address(HttpServletRequest req) {
        return Throttle.address(req.getRemoteAddr());
    }

    @RestControllerAdvice
    @Profile("accounts")
    static class Errors {
        @ExceptionHandler
        ResponseEntity<?> notIn(NotSignedIn e) {
            return ResponseEntity.status(401).body(Map.of("message", e.getMessage()));
        }
    }
}

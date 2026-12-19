package com.snapfind.account;

import com.snapfind.account.Throttle.Limit;
import com.snapfind.add.Importer;
import com.snapfind.store.Arrivals;
import com.snapfind.store.LibraryDatabases;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/** Joining, getting in, and leaving. Knows nothing about web requests or cookies. */
@Service
@Profile("accounts")
class Accounts {
    record WithCode(Account account, String recoveryCode) {}

    private static final Logger log = LoggerFactory.getLogger(Accounts.class);
    private static final Pattern EMAIL = Pattern.compile("[a-z0-9.!#$%&'*+/=?^_`{|}~-]{1,64}@[a-z0-9-]{1,63}(\\.[a-z0-9-]{1,63})+");
    private final AccountRepository accounts;
    private final AccountSettings settings;
    private final Passwords passwords;
    private final Throttle throttle;
    private final Importer importer;
    private final LibraryDatabases libraries;
    private final Arrivals arrivals;

    Accounts(AccountRepository accounts, AccountSettings settings, Passwords passwords, Throttle throttle, Importer importer, LibraryDatabases libraries, Arrivals arrivals) {
        this.accounts = accounts;
        this.settings = settings;
        this.passwords = passwords;
        this.throttle = throttle;
        this.importer = importer;
        this.libraries = libraries;
        this.arrivals = arrivals;
    }

    Account get(String id) {
        return accounts.findById(id).orElseThrow();
    }

    WithCode signUp(String name, String email, String password, String invite, String address) throws IOException {
        if (!settings.signUp()) throw new IllegalArgumentException("This SnapFind isn't taking new people");
        throttle.take(Limit.SIGN_UP_ADDRESS, address);
        if (settings.needsInvite() && !same(invite, settings.invite())) throw new IllegalArgumentException("That invite code isn't right");
        Account a = new Account();
        a.name = checkedName(name);
        a.email = plain(email);
        if (a.email.length() > 254 || !EMAIL.matcher(a.email).matches()) throw new IllegalArgumentException("Check your email address");
        passwords.check(password, a.email, a.name);
        if (accounts.existsByEmail(a.email)) throw emailTaken();
        if (accounts.count() >= settings.maxAccounts()) throw new IllegalArgumentException("This SnapFind is full");

        String code = RecoveryCodes.fresh();
        a.id = UUID.randomUUID().toString().replace("-", "");
        a.passwordHash = passwords.hash(password);
        a.recoveryHash = RecoveryCodes.hash(code);
        a.createdAt = Instant.now();
        libraries.create(a.id); // first, so nobody can be logged in without one
        try {
            a = accounts.saveAndFlush(a);
        } catch (DataIntegrityViolationException justTaken) {
            importer.deleteLibrary(a.id);
            throw emailTaken();
        }
        arrivals.made(a.id);
        log.info("Account {} was made", a.id);
        return new WithCode(a, code);
    }

    private static IllegalArgumentException emailTaken() {
        return new IllegalArgumentException("That email already has an account. Log in instead.");
    }

    Account signIn(String email, String password, String address) {
        String e = plain(email), here = address + " " + e;
        throttle.take(Limit.SIGN_IN_ADDRESS, address);
        throttle.take(Limit.SIGN_IN_HERE, here);
        throttle.take(Limit.SIGN_IN_EMAIL, e);
        Account a = accounts.findByEmail(e).orElse(null);
        if (!passwords.matches(password, a == null ? null : a.passwordHash)) {
            log.info("A login was turned away");
            throw new NotSignedIn("That email or password isn't right");
        }
        throttle.giveBack(Limit.SIGN_IN_ADDRESS, address);
        throttle.giveBack(Limit.SIGN_IN_EMAIL, e);
        throttle.forget(Limit.SIGN_IN_HERE, here);
        log.info("Account {} logged in", a.id);
        return a;
    }

    /** Swaps the recovery code for a new password, and gives a new code, since each works once. */
    WithCode recover(String email, String code, String password, String address) {
        String e = plain(email), here = address + " " + e;
        throttle.take(Limit.RECOVER_ADDRESS, address);
        throttle.take(Limit.RECOVER_HERE, here);
        Account a = accounts.findByEmail(e).orElse(null);
        // Checked either way, so the timing is the same
        boolean right = RecoveryCodes.matches(code, a == null ? RecoveryCodes.hash(RecoveryCodes.fresh()) : a.recoveryHash);
        if (a == null || !right) {
            log.info("A recovery was turned away");
            throw new NotSignedIn("That email or recovery code isn't right");
        }
        passwords.check(password, a.email, a.name);
        String next = RecoveryCodes.fresh();
        a.passwordHash = passwords.hash(password);
        a.recoveryHash = RecoveryCodes.hash(next);
        a.sessionVersion++;
        throttle.forget(Limit.RECOVER_HERE, here);
        throttle.giveBack(Limit.RECOVER_ADDRESS, address);
        log.info("Account {} was recovered", a.id);
        return new WithCode(accounts.save(a), next);
    }

    Account changePassword(String id, String current, String next) {
        Account a = confirm(id, current);
        passwords.check(next, a.email, a.name);
        if (next.equals(current)) throw new IllegalArgumentException("That's the password you already have");
        a.passwordHash = passwords.hash(next);
        a.sessionVersion++;
        log.info("Account {} changed its password", id);
        return accounts.save(a);
    }

    String newRecoveryCode(String id, String password) {
        Account a = confirm(id, password);
        String code = RecoveryCodes.fresh();
        a.recoveryHash = RecoveryCodes.hash(code);
        accounts.save(a);
        log.info("Account {} made a new recovery code", id);
        return code;
    }

    void logOutEverywhere(String id) {
        Account a = get(id);
        a.sessionVersion++;
        accounts.save(a);
        log.info("Account {} logged out everywhere", id);
    }

    /** Removes the account first, so nothing new can be added while its files are being deleted. */
    void delete(String id, String password) throws IOException {
        accounts.delete(confirm(id, password));
        accounts.flush();
        log.info("Account {} was deleted", id);
        importer.deleteLibrary(id);
    }

    /** Asks for the password again before anything that can't be taken back. */
    private Account confirm(String id, String password) {
        throttle.take(Limit.CONFIRM, id);
        Account a = get(id);
        if (!passwords.matches(password, a.passwordHash)) throw new IllegalArgumentException("That isn't your current password");
        throttle.forget(Limit.CONFIRM, id);
        return a;
    }

    private static String plain(String email) {
        String e = email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
        return e.length() > 300 ? e.substring(0, 300) : e;
    }

    private static String checkedName(String name) {
        String n = name == null ? "" : name.replaceAll("\\p{C}", "").strip();
        if (n.isEmpty() || n.length() > 60) throw new IllegalArgumentException("Enter a name, up to 60 characters");
        return n;
    }

    private static boolean same(String a, String b) {
        return a != null && MessageDigest.isEqual(a.strip().getBytes(StandardCharsets.UTF_8), b.strip().getBytes(StandardCharsets.UTF_8));
    }
}

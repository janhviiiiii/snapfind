package com.snapfind.account;

import com.snapfind.add.Allowance;
import com.snapfind.security.DemoVisitor;
import com.snapfind.snap.Snap;
import com.snapfind.store.Who;
import com.snapfind.snap.SnapRepository;
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** With accounts, the library belongs to whoever is logged in, and has a size limit. */
@Component
@Profile("accounts")
class AccountUser implements Who, Allowance {
    private final AccountRepository accounts;
    private final AccountSettings settings;
    private final SnapRepository snaps;

    AccountUser(AccountRepository accounts, AccountSettings settings, SnapRepository snaps) {
        this.accounts = accounts;
        this.settings = settings;
        this.snaps = snaps;
    }

    /** Fails rather than guess, so a missing login can never mean someone else's library. */
    @Override
    public String owner() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof DemoVisitor) return Snap.DEMO;
        if (SecurityContextHolder.getContext().getAuthentication() instanceof UsernamePasswordAuthenticationToken t && t.isAuthenticated()) return t.getName();
        throw new AuthenticationCredentialsNotFoundException("Not logged in");
    }

    @Override
    public String problem(String owner, long bytes) {
        if (owner.equals(Snap.DEMO)) return null; // only SnapFind itself adds there
        if (!accounts.existsById(owner)) return "This account was deleted";
        if (snaps.countByOwner(owner) >= settings.maxSnaps()) return "You've reached the limit of " + settings.maxSnaps() + " files";
        if (used(owner) + bytes > settings.quota()) return "That would go over your " + settings.quotaMb() + " MB of space";
        return null;
    }

    long used(String owner) {
        return snaps.sizeOf(owner);
    }
}

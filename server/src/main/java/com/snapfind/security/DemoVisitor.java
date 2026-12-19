package com.snapfind.security;

import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.Authentication;

/**
 * Someone looking at the demo, logged in or not. It stands in for their login while they look,
 * so nothing that answers the demo can reach a real library.
 */
public final class DemoVisitor extends AbstractAuthenticationToken {
    /** Their own login, or null if they haven't got one. */
    private final transient Authentication login;

    DemoVisitor(Authentication login) {
        super(List.of());
        this.login = login;
        setAuthenticated(true);
    }

    public Authentication login() {
        return login;
    }

    @Override
    public Object getCredentials() {
        return null;
    }

    @Override
    public Object getPrincipal() {
        return "demo visitor";
    }
}
